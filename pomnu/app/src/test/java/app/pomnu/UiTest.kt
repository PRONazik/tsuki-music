package app.pomnu

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.glance.action.actionParametersOf
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import app.pomnu.widget.GradeAction
import app.pomnu.widget.RevealAction
import app.pomnu.widget.WidgetContent
import androidx.glance.GlanceId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Экраны, кнопки и виджет — на настоящем коде приложения, без устройства. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w448dp-h998dp-480dpi")
class UiTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store get() = Store.get(context)

    @Before
    fun clean() {
        store.update { app.pomnu.data.UserData() }
    }

    @Test
    fun studyFlow() {
        val card = store.queue().all.first()
        rule.onNodeWithText(card.question).assertIsDisplayed()
        rule.onNodeWithText(card.answer).assertDoesNotExist()
        rule.onNodeWithText("Показать ответ").performClick()
        rule.onNodeWithText(card.answer).assertIsDisplayed()
        rule.onNode(hasText("Помню") and hasClickAction()).assertIsDisplayed()
        rule.onNodeWithText("Не помню").performClick()
        rule.onNodeWithText("Повторить: 0 · Новых: 9").assertIsDisplayed()
        assertEquals(Store.today() + 1, store.state.value.data.progress.getValue(card.id).due)
    }

    @Test
    fun allTabsAndAddingACard() {
        rule.onNodeWithText("Книги").performClick()
        rule.onNodeWithText("Прочитанные").assertIsDisplayed()
        rule.onNodeWithTag("switch:Как завоёвывать друзей").performClick()
        assertEquals(false, store.state.value.data.bookEnabled["Как завоёвывать друзей"])

        rule.onNodeWithText("Карточки").performClick()
        rule.onNodeWithContentDescription("Добавить карточку").performClick()
        rule.onNodeWithTag("question").performTextInput("Мой вопрос")
        rule.onNodeWithTag("answer").performTextInput("Мой ответ")
        rule.onNodeWithTag("book").performTextInput("Моя книга")
        rule.onNodeWithText("Сохранить").performScrollTo().performClick()
        assertEquals("Мой вопрос", store.state.value.data.custom.single().question)

        rule.onNodeWithText("Настройки").performClick()
        rule.onNodeWithText("−").performClick()
        assertEquals(9, store.state.value.data.newPerDay)
        rule.onNodeWithText("Экспорт").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun widgetShowsQuestionThenAnswerAndButtons() {
        val card = store.queue().all.first()
        fun check(revealed: Boolean) = runGlanceAppWidgetUnitTest {
            setContext(context)
            provideComposable { WidgetContent(store.deck, store.state.value) }
            onNode(hasTextEqualTo(card.question)).assertExists()
            onNode(hasTextEqualTo(card.book)).assertExists()
            if (revealed) {
                onNode(hasTextEqualTo(card.answer)).assertExists()
                onNode(hasTextEqualTo("Помню")).assertExists()
                onNode(hasTextEqualTo("Не помню")).assertExists()
            } else {
                onNode(hasTextEqualTo(card.answer)).assertDoesNotExist()
                onNode(hasTextEqualTo("Показать ответ")).assertExists()
            }
        }
        check(false)

        val id = object : GlanceId {}
        val cardKey = ActionParameters.Key<String>("card")
        val rememberedKey = ActionParameters.Key<Boolean>("remembered")
        runBlocking { RevealAction().onAction(context, id, actionParametersOf(cardKey to card.id)) }
        check(true)

        runBlocking {
            GradeAction().onAction(context, id, actionParametersOf(cardKey to card.id, rememberedKey to true))
        }
        assertEquals(1, store.state.value.data.progress.getValue(card.id).stage)
        assertTrue(Scheduler.queue(store.deck, store.state.value.data, Store.today()).all.none { it.id == card.id })
    }
}
