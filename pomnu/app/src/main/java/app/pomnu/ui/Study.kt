package app.pomnu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Card as PomnuCard
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SHORT_SESSION = 5

@Composable
fun StudyScreen(store: Store, state: AppState, onMode: (Mode) -> Unit) {
    val context = LocalContext.current
    val data = state.data
    val queue = Scheduler.queue(store.deck, data, state.today)
    val card = queue.all.firstOrNull()
    var menu by remember { mutableStateOf(false) }
    // Сколько ответов дано в коротком занятии; -1 — обычное занятие.
    var short by rememberSaveable { mutableStateOf(-1) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Помню",
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (Scheduler.canUndo(data, state.today)) {
                TextButton(onClick = {
                    store.undo()
                    if (short > 0) short--
                    updateWidgets(context)
                }) { Text("↶ Отменить") }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Ещё") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (short < 0) "Короткое занятие (5)" else "Обычное занятие") },
                        onClick = { menu = false; short = if (short < 0) 0 else -1 },
                    )
                    DropdownMenuItem(text = { Text("Ситуации") }, onClick = { menu = false; onMode(Mode.SITUATIONS) })
                    DropdownMenuItem(text = { Text("★ Избранное") }, onClick = { menu = false; onMode(Mode.FAVORITES) })
                }
            }
        }

        val shortDone = short >= SHORT_SESSION
        if (card == null || shortDone) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PracticeBanner(store, state)
                Spacer(Modifier.height(24.dp))
                Text(
                    if (card == null) "На сегодня всё ✓" else "Короткое занятие пройдено ✓",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(12.dp))
                if (card == null) {
                    Text(
                        "Возвращайтесь завтра. Книги для повторения выбираются на вкладке «Книги».",
                        color = Palette.muted,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Button(onClick = { short = -1 }) { Text("Продолжить") }
                }
            }
            return@Column
        }

        Text(
            when {
                short >= 0 -> "Короткое занятие: ${short + 1} из $SHORT_SESSION"
                else -> "Повторить: ${queue.reviews.size} · Новых: ${queue.fresh.size}" +
                    if (queue.relearn.isEmpty()) "" else " · Ещё раз: ${queue.relearn.size}"
            },
            color = Palette.muted,
        )
        Spacer(Modifier.height(8.dp))
        PracticeBanner(store, state)
        Spacer(Modifier.height(8.dp))
        // Число ответов в ключе, чтобы повтор той же карточки снова начинался со скрытого ответа.
        var answered by rememberSaveable { mutableStateOf(0) }
        key(card.id, answered) {
            Question(store, state, card, Modifier.weight(1f)) { remembered ->
                store.grade(card.id, remembered)
                answered++
                if (short >= 0) short++
                updateWidgets(context)
            }
        }
    }
}

@Composable
private fun Question(
    store: Store,
    state: AppState,
    card: PomnuCard,
    modifier: Modifier,
    onGrade: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var revealed by rememberSaveable { mutableStateOf(false) }
    var editNote by rememberSaveable { mutableStateOf(false) }
    val note = state.data.notes[card.id]
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1) }
    val scope = rememberCoroutineScope()
    // Свайп засчитывается, если карточку увели на четверть ширины.
    val pulled = offset.value / (width / 4f)

    Column(modifier) {
        Card(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { width = it.width.coerceAtLeast(1) }
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .testTag("card")
                .pointerInput(revealed) {
                    if (!revealed) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(offset.value) > width / 4f) {
                                onGrade(offset.value > 0)
                            } else {
                                scope.launch { offset.animateTo(0f) }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, amount ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + amount) }
                    }
                },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth()) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(card.book, color = Palette.accent, style = MaterialTheme.typography.titleMedium)
                        if (card.topic.isNotBlank()) {
                            Text(card.topic, color = Palette.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    FavoriteStar(store, state, card.id)
                }
                if (abs(pulled) > 0.25f) {
                    Text(
                        if (pulled > 0) "Помню →" else "← Не помню",
                        color = if (pulled > 0) Palette.accent else Palette.onForgot,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(card.question, style = MaterialTheme.typography.headlineSmall)
                if (revealed) {
                    HorizontalDivider(Modifier.padding(vertical = 20.dp))
                    Text(card.answer, style = MaterialTheme.typography.titleLarge)
                    card.disputed?.let {
                        Spacer(Modifier.height(16.dp))
                        Text("⚠ Спорно: $it", color = Palette.warning)
                    }
                    Spacer(Modifier.height(16.dp))
                    if (note == null) {
                        TextButton(onClick = { editNote = true }) { Text("+ Мой пример") }
                    } else {
                        Text("Мой пример: $note", Modifier.clickable { editNote = true }, color = Palette.muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val big = Modifier.height(60.dp)
        if (revealed) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onGrade(false) },
                    modifier = big.weight(1f),
                    colors = ButtonDefaults.buttonColors(Palette.forgot, Palette.onForgot),
                ) { Text("Не помню", style = MaterialTheme.typography.titleMedium) }
                Button(onClick = { onGrade(true) }, modifier = big.weight(1f)) {
                    Text("Помню", style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            Button(onClick = { revealed = true }, modifier = big.fillMaxWidth()) {
                Text("Показать ответ", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (editNote) {
        var text by rememberSaveable { mutableStateOf(note ?: "") }
        AlertDialog(
            onDismissRequest = { editNote = false },
            title = { Text("Мой пример") },
            text = {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().testTag("note"),
                    placeholder = { Text("Случай из моей жизни") }, minLines = 3,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    editNote = false
                    store.update {
                        it.copy(notes = if (text.isBlank()) it.notes - card.id else it.notes + (card.id to text.trim()))
                    }
                    updateWidgets(context)
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editNote = false }) { Text("Отмена") } },
        )
    }
}

@Composable
fun FavoriteStar(store: Store, state: AppState, cardId: String) {
    val context = LocalContext.current
    val favorite = cardId in state.data.favorites
    IconButton(
        onClick = {
            store.toggleFavorite(cardId)
            updateWidgets(context)
        },
        modifier = Modifier.testTag("star"),
    ) {
        Text(
            if (favorite) "★" else "☆",
            color = if (favorite) Palette.accent else Palette.muted,
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

/** Одна строка «на практику сегодня»; после ответа исчезает до завтра. */
@Composable
private fun PracticeBanner(store: Store, state: AppState) {
    if (!state.data.practiceOn || state.today in state.data.practice) return
    val card = Scheduler.practiceCard(store.deck, state.data, state.today) ?: return
    var open by rememberSaveable { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth().clickable { open = true }) {
        Text(
            "Сегодня на практику: ${card.answer}",
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (open) {
        fun mark(done: Boolean) {
            open = false
            store.update { it.copy(practice = it.practice + (state.today to done)) }
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Идея на сегодня") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(card.answer)
                    Spacer(Modifier.height(8.dp))
                    Text(card.book, color = Palette.muted)
                    Spacer(Modifier.height(12.dp))
                    Text("Получилось применить? Можно отметить вечером.", color = Palette.muted)
                }
            },
            confirmButton = { TextButton(onClick = { mark(true) }) { Text("Получилось") } },
            dismissButton = { TextButton(onClick = { mark(false) }) { Text("Не вышло") } },
        )
    }
}
