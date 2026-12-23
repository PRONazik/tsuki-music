package app.pomnu.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import app.pomnu.data.AppState
import app.pomnu.data.Deck
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import app.pomnu.ui.Palette

/** Маленький виджет «Идея»: перечитывание без оценок, по нажатию следующая. */
class IdeaWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = Store.get(context)
        provideContent {
            val state by store.state.collectAsState()
            IdeaContent(store.deck, state)
        }
    }
}

class IdeaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IdeaWidget()
}

class NextIdeaAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.get(context).update { it.copy(ideaIndex = it.ideaIndex + 1) }
        refreshWidgets(context)
    }
}

@Composable
fun IdeaContent(deck: Deck, state: AppState) {
    val ideas = Scheduler.ideas(deck, state.data)
    val next = actionRunCallback<NextIdeaAction>()
    Column(GlanceModifier.fillMaxSize().background(Palette.surface).cornerRadius(24.dp).padding(14.dp).clickable(next)) {
        if (ideas.isEmpty()) {
            Text("Нет карточек", style = style(Palette.muted, 14))
            return@Column
        }
        val card = ideas[Math.floorMod(state.data.ideaIndex, ideas.size)]
        val star = if (card.id in state.data.favorites) "★ " else ""
        Text(star + card.book, maxLines = 1, style = style(Palette.accent, 12, FontWeight.Medium))
        Spacer(GlanceModifier.height(6.dp))
        LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth()) {
            item { Text(card.answer, style = style(Palette.text, 14), modifier = GlanceModifier.fillMaxWidth().clickable(next)) }
        }
    }
}
