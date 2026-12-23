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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Scheduler
import app.pomnu.data.Section
import app.pomnu.data.Store
import app.pomnu.widget.refreshWidgets
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private val scope = MainScope()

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
                                    scope.launch { refreshWidgets(context) }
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
