package app.pomnu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Scheduler
import app.pomnu.data.Section
import app.pomnu.data.Store

@Composable
fun BooksScreen(store: Store, state: AppState, onOpen: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val books = Scheduler.books(store.deck, state.data)
    val byBook = Scheduler.cards(store.deck, state.data).groupBy { it.book }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "stats") { StatsCard(store, state) }
        Section.entries.forEach { section ->
            val list = books.filter { it.section == section }
            if (list.isEmpty()) return@forEach
            item(key = section.name) {
                Text(
                    when (section) {
                        Section.READ -> "Прочитанные"
                        Section.NEW -> "Новое"
                        Section.OWN -> "Мои книги"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            items(list, key = { it.title }) { book ->
                val stats = Scheduler.stats(byBook[book.title].orEmpty(), state.data)
                val enabled = Scheduler.isEnabled(book, state.data)
                Card(Modifier.fillMaxWidth().clickable { onOpen(book.title) }) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(book.title, style = MaterialTheme.typography.titleMedium)
                                if (book.author.isNotBlank()) Text(book.author, color = Palette.muted)
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = enabled,
                                onCheckedChange = { on ->
                                    store.update { it.copy(bookEnabled = it.bookEnabled + (book.title to on)) }
                                    updateWidgets(context)
                                },
                                modifier = Modifier.testTag("switch:${book.title}"),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { stats.fraction },
                            modifier = Modifier.fillMaxWidth(),
                            drawStopIndicator = {},
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Начато ${stats.started} из ${stats.total} · закреплено ${stats.solid}",
                            color = Palette.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** Сводка одной строкой; по нажатию — идеи, которые забываются чаще всего. */
@Composable
private fun StatsCard(store: Store, state: AppState) {
    val data = state.data
    val cards = Scheduler.cards(store.deck, data)
    val solid = Scheduler.stats(cards, data).solid
    var open by rememberSaveable { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth().clickable { open = !open }) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Дней подряд: ${Scheduler.streak(data, state.today)} · закреплено идей: $solid",
                style = MaterialTheme.typography.titleMedium,
            )
            if (!open) return@Column
            Spacer(Modifier.height(8.dp))
            Text("Всего дней занятий: ${data.studyDays.size}", color = Palette.muted)
            Text("Идею дня получилось применить: ${data.practice.values.count { it }} раз", color = Palette.muted)
            val hard = cards.filter { (data.fails[it.id] ?: 0) > 0 }.sortedByDescending { data.fails[it.id] }.take(5)
            if (hard.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Забываются чаще всего", style = MaterialTheme.typography.titleSmall)
                hard.forEach {
                    Spacer(Modifier.height(8.dp))
                    Text("${data.fails[it.id]}× ${it.question}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
