package app.pomnu.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.pomnu.MainActivity
import app.pomnu.data.AppState
import app.pomnu.data.Deck
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import app.pomnu.ui.Palette

suspend fun refreshWidgets(context: Context) {
    PomnuWidget().updateAll(context)
    IdeaWidget().updateAll(context)
}

class PomnuWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = Store.get(context)
        store.refreshDay()
        provideContent {
            val state by store.state.collectAsState()
            WidgetContent(store.deck, state)
        }
    }
}

class PomnuWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PomnuWidget()

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        Store.get(context).refreshDay()
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }
}

internal val cardIdKey = ActionParameters.Key<String>("card")
private val rememberedKey = ActionParameters.Key<Boolean>("remembered")

class RevealAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[cardIdKey] ?: return
        Store.get(context).update { it.copy(widgetRevealed = id) }
        refreshWidgets(context)
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[cardIdKey] ?: return
        Store.get(context).toggleFavorite(id)
        refreshWidgets(context)
    }
}

class GradeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[cardIdKey] ?: return
        val remembered = parameters[rememberedKey] ?: return
        Store.get(context).grade(id, remembered)
        refreshWidgets(context)
    }
}

internal fun style(color: Color, size: Int, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Start) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight, textAlign = align)

@Composable
fun WidgetContent(deck: Deck, state: AppState) {
    val queue = Scheduler.queue(deck, state.data, state.today)
    val card = queue.all.firstOrNull()
    Column(
        GlanceModifier.fillMaxSize().background(Palette.surface).cornerRadius(24.dp).padding(16.dp),
    ) {
        if (card == null) {
            Box(
                GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.Center,
            ) {
                Text("На сегодня всё ✓", style = style(Palette.text, 18, align = TextAlign.Center))
            }
            return@Column
        }
        val revealed = state.data.widgetRevealed == card.id
        val reveal = actionRunCallback<RevealAction>(actionParametersOf(cardIdKey to card.id))
        Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
            Text(card.book, maxLines = 1, style = style(Palette.accent, 12, FontWeight.Medium), modifier = GlanceModifier.defaultWeight())
            Text("${queue.size}", style = style(Palette.muted, 12))
            Spacer(GlanceModifier.width(10.dp))
            Text(
                if (card.id in state.data.favorites) "★" else "☆",
                style = style(Palette.accent, 18),
                modifier = GlanceModifier.padding(start = 4.dp, end = 4.dp)
                    .clickable(actionRunCallback<FavoriteAction>(actionParametersOf(cardIdKey to card.id))),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth()) {
            item {
                Text(
                    card.question,
                    style = style(if (revealed) Palette.muted else Palette.text, if (revealed) 13 else 16),
                    modifier = GlanceModifier.fillMaxWidth().clickable(reveal),
                )
            }
            if (revealed) {
                item {
                    Text(
                        card.answer,
                        style = style(Palette.text, 15),
                        modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                card.disputed?.let { note ->
                    item {
                        Text(
                            "⚠ Спорно: $note",
                            style = style(Palette.warning, 12),
                            modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (revealed) {
            Row(GlanceModifier.fillMaxWidth()) {
                WidgetButton("Не помню", Palette.forgot, Palette.onForgot, GlanceModifier.defaultWeight()
                    .clickable(actionRunCallback<GradeAction>(actionParametersOf(cardIdKey to card.id, rememberedKey to false))))
                Spacer(GlanceModifier.width(8.dp))
                WidgetButton("Помню", Palette.accent, Palette.onAccent, GlanceModifier.defaultWeight()
                    .clickable(actionRunCallback<GradeAction>(actionParametersOf(cardIdKey to card.id, rememberedKey to true))))
            }
        } else {
            WidgetButton("Показать ответ", Palette.accent, Palette.onAccent, GlanceModifier.fillMaxWidth().clickable(reveal))
        }
    }
}

@Composable
private fun WidgetButton(label: String, background: Color, color: Color, modifier: GlanceModifier) {
    Box(modifier.height(44.dp).background(background).cornerRadius(22.dp), contentAlignment = Alignment.Center) {
        Text(label, maxLines = 1, style = style(color, 14, FontWeight.Medium))
    }
}
