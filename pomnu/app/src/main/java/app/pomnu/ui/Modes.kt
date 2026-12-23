package app.pomnu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Scheduler
import app.pomnu.data.Store

@Composable
private fun ModeFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onClose) { Text("Закрыть") }
            }
            content()
        }
    }
}

/** Перечитывание избранного: листается свайпом, расписание не меняется. */
@Composable
fun FavoritesScreen(store: Store, state: AppState, onClose: () -> Unit) {
    val cards = Scheduler.cards(store.deck, state.data).filter { it.id in state.data.favorites }
    ModeFrame("Избранное", onClose) {
        if (cards.isEmpty()) {
            Text("Пока пусто. Нажмите ☆ на карточке, чтобы добавить её сюда.", color = Palette.muted)
            return@ModeFrame
        }
        val pager = rememberPagerState { cards.size }
        Text("${pager.currentPage.coerceAtMost(cards.size - 1) + 1} из ${cards.size}", color = Palette.muted)
        HorizontalPager(pager, Modifier.weight(1f), pageSpacing = 16.dp, key = { cards[it].id }) { page ->
            val card = cards[page]
            Card(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth()) {
                    Row {
                        Text(card.book, Modifier.weight(1f), color = Palette.accent)
                        FavoriteStar(store, state, card.id)
                    }
                    Text(card.question, color = Palette.muted, style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider(Modifier.padding(vertical = 16.dp))
                    Text(card.answer, style = MaterialTheme.typography.headlineSmall)
                    state.data.notes[card.id]?.let {
                        Spacer(Modifier.height(16.dp))
                        Text("Мой пример: $it", color = Palette.muted)
                    }
                    card.disputed?.let {
                        Spacer(Modifier.height(16.dp))
                        Text("⚠ Спорно: $it", color = Palette.warning)
                    }
                }
            }
        }
    }
}

/** Тренировка без подсказки: ситуация без названия книги. На расписание не влияет. */
@Composable
fun SituationsScreen(store: Store, state: AppState, onClose: () -> Unit) {
    val enabled = Scheduler.books(store.deck, state.data)
        .filter { Scheduler.isEnabled(it, state.data) }.map { it.title }.toSet()
    val cards = Scheduler.cards(store.deck, state.data).filter { it.situation != null && it.book in enabled }
    val seed by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var index by rememberSaveable { mutableStateOf(0) }
    var revealed by rememberSaveable { mutableStateOf(false) }

    ModeFrame("Ситуации", onClose) {
        if (cards.isEmpty()) {
            Text("Во включённых книгах нет ситуаций.", color = Palette.muted)
            return@ModeFrame
        }
        val order = cards.shuffled(kotlin.random.Random(seed))
        val card = order[index % order.size]
        Card(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth()) {
                Text(card.situation!!, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                Text("Какая идея здесь поможет?", color = Palette.muted)
                if (revealed) {
                    HorizontalDivider(Modifier.padding(vertical = 20.dp))
                    Text(card.answer, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(card.book, Modifier.weight(1f), color = Palette.accent)
                        FavoriteStar(store, state, card.id)
                    }
                    card.disputed?.let { Text("⚠ Спорно: $it", color = Palette.warning) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (revealed) index++
                revealed = !revealed
            },
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) {
            Text(
                if (revealed) "Дальше" else "Показать идею",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
