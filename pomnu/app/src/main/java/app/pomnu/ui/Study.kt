package app.pomnu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pomnu.data.AppState
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import app.pomnu.widget.refreshWidgets
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private val widgetScope = MainScope()

@Composable
fun StudyScreen(store: Store, state: AppState) {
    val context = LocalContext.current.applicationContext
    val queue = Scheduler.queue(store.deck, state.data, state.today)
    val card = queue.all.firstOrNull()

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Помню", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        if (card == null) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("На сегодня всё ✓", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Возвращайтесь завтра. Книги для повторения выбираются на вкладке «Книги».",
                    color = Palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
            return@Column
        }

        Text("Повторить: ${queue.reviews.size} · Новых: ${queue.fresh.size}", color = Palette.muted)
        Spacer(Modifier.height(16.dp))
        key(card.id) {
            var revealed by rememberSaveable(card.id) { mutableStateOf(false) }
            Card(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth()) {
                    Text(card.book, color = Palette.accent, style = MaterialTheme.typography.titleMedium)
                    if (card.topic.isNotBlank()) {
                        Text(card.topic, color = Palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(card.question, style = MaterialTheme.typography.headlineSmall)
                    if (revealed) {
                        HorizontalDivider(Modifier.padding(vertical = 20.dp))
                        Text(card.answer, style = MaterialTheme.typography.titleLarge)
                        card.disputed?.let {
                            Spacer(Modifier.height(16.dp))
                            Text("⚠ Спорно: $it", color = Palette.warning)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            val big = Modifier.height(60.dp)
            if (revealed) {
                fun grade(remembered: Boolean) {
                    store.grade(card.id, remembered)
                    widgetScope.launch { refreshWidgets(context) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { grade(false) },
                        modifier = big.weight(1f),
                        colors = ButtonDefaults.buttonColors(Palette.forgot, Palette.onForgot),
                    ) { Text("Не помню", style = MaterialTheme.typography.titleMedium) }
                    Button(onClick = { grade(true) }, modifier = big.weight(1f)) {
                        Text("Помню", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                Button(onClick = { revealed = true }, modifier = big.fillMaxWidth()) {
                    Text("Показать ответ", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
