package app.pomnu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Card as PomnuCard
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import java.util.UUID

@Composable
fun CardsScreen(
    store: Store,
    state: AppState,
    book: String?,
    onBook: (String?) -> Unit,
    onEdit: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    val books = Scheduler.books(store.deck, state.data)
    val cards = Scheduler.cards(store.deck, state.data).filter {
        (book == null || it.book == book) && (!onlyFavorites || it.id in state.data.favorites) &&
            (query.isBlank() || listOf(it.question, it.answer, it.topic).any { s -> s.contains(query.trim(), true) })
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Поиск") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { FilterChip(onlyFavorites, { onlyFavorites = !onlyFavorites }, { Text("★") }) }
                item { FilterChip(book == null, { onBook(null) }, { Text("Все") }) }
                // Выбранную книгу ставим первой, чтобы её было видно.
                items(books.sortedByDescending { it.title == book }, key = { it.title }) {
                    FilterChip(book == it.title, { onBook(it.title) }, { Text(it.title) })
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { Text("Карточек: ${cards.size}", color = Palette.muted) }
                items(cards, key = { it.id }) { card ->
                    Card(Modifier.fillMaxWidth().clickable { onEdit(card.id) }) {
                        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(card.question, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${card.book} · ${card.topic}" + if (card.disputed != null) " · ⚠ спорно" else "",
                                    color = Palette.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            FavoriteStar(store, state, card.id)
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { onEdit(NEW_CARD) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Добавить карточку") }
    }
}

@Composable
fun EditorScreen(
    store: Store,
    state: AppState,
    id: String,
    defaultBook: String?,
    draft: String,
    onDone: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val original = Scheduler.cards(store.deck, state.data).firstOrNull { it.id == id }
    var question by rememberSaveable(id) { mutableStateOf(original?.question ?: "") }
    var answer by rememberSaveable(id, draft) { mutableStateOf(original?.answer ?: draft) }
    var book by rememberSaveable(id) { mutableStateOf(original?.book ?: defaultBook ?: "") }
    var topic by rememberSaveable(id) { mutableStateOf(original?.topic ?: "") }
    var disputed by rememberSaveable(id) { mutableStateOf(original?.disputed ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val books = Scheduler.books(store.deck, state.data)
    val builtin = store.deck.cards.any { it.id == id }

    fun done() {
        updateWidgets(context)
        onDone()
    }

    fun save() {
        val card = PomnuCard(
            id = original?.id ?: "own-${UUID.randomUUID()}",
            question = question.trim(),
            answer = answer.trim(),
            book = book.trim(),
            topic = topic.trim(),
            disputed = disputed.trim().ifEmpty { null },
            situation = original?.situation,
        )
        store.update { data ->
            when {
                builtin -> data.copy(edits = data.edits + (card.id to card))
                original == null -> data.copy(custom = data.custom + card)
                else -> data.copy(custom = data.custom.map { if (it.id == card.id) card else it })
            }
        }
        done()
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (original == null) "Новая карточка" else "Правка карточки",
                style = MaterialTheme.typography.headlineSmall,
            )
            val wide = Modifier.fillMaxWidth()
            OutlinedTextField(question, { question = it }, wide.testTag("question"), label = { Text("Вопрос") }, minLines = 2)
            OutlinedTextField(answer, { answer = it }, wide.testTag("answer"), label = { Text("Ответ") }, minLines = 2)
            OutlinedTextField(book, { book = it }, wide.testTag("book"), label = { Text("Книга") }, singleLine = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(books, key = { it.title }) {
                    FilterChip(book == it.title, { book = it.title }, { Text(it.title) })
                }
            }
            OutlinedTextField(topic, { topic = it }, wide, label = { Text("Тема") }, singleLine = true)
            OutlinedTextField(disputed, { disputed = it }, wide, label = { Text("Почему спорно (необязательно)") })
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = ::save,
                enabled = question.isNotBlank() && answer.isNotBlank() && book.isNotBlank(),
                modifier = wide.height(52.dp),
            ) { Text("Сохранить") }
            Row(wide, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDone) { Text("Отмена") }
                if (original != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = Palette.onForgot) }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить карточку?") },
            text = { Text("Вернуть её можно будет только импортом ранее сохранённого файла.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    store.update { data ->
                        if (builtin) {
                            data.copy(deleted = data.deleted + id, edits = data.edits - id)
                        } else {
                            data.copy(custom = data.custom.filter { it.id != id }, progress = data.progress - id)
                        }
                    }
                    done()
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
