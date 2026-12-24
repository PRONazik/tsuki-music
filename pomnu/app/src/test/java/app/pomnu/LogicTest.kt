package app.pomnu

import app.pomnu.data.Card
import app.pomnu.data.Deck
import app.pomnu.data.Scheduler
import app.pomnu.data.Section
import app.pomnu.data.UserData
import app.pomnu.data.exportBackup
import app.pomnu.data.importBackup
import app.pomnu.data.parseDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

class LogicTest {
    private val deck = parseDeck(File("src/main/assets/cards.json").readText())
    private val day = 20_000L

    private fun first(data: UserData, today: Long) = Scheduler.queue(deck, data, today).all.first()

    @Test
    fun cardsFileIsConsistent() {
        assertEquals(deck.cards.size, deck.cards.map { it.id }.toSet().size)
        assertEquals(deck.cards.size, deck.cards.map { it.question }.toSet().size)
        assertTrue(deck.cards.size >= 250)
        assertTrue(deck.cards.all { it.question.isNotBlank() && it.answer.isNotBlank() && it.topic.isNotBlank() })
        assertEquals(3, deck.books.count { it.section == Section.NEW })
    }

    @Test
    fun intervalsGrowAndResetOnForget() {
        var data = UserData(newPerDay = 1)
        val id = first(data, day).id
        var today = day
        for (expected in listOf(1L, 3L, 7L, 30L, 90L, 90L)) {
            data = Scheduler.grade(deck, data, id, true, today)
            assertEquals(expected, data.progress.getValue(id).due - today)
            today = data.progress.getValue(id).due
            data = data.copy(newPerDay = 0)
        }
        data = Scheduler.grade(deck, data, id, false, today)
        assertEquals(1, data.progress.getValue(id).due - today)
        today += 1
        data = Scheduler.grade(deck, data, id, true, today)
        assertEquals(3, data.progress.getValue(id).due - today)
    }

    @Test
    fun atMostTenNewCardsPerDay() {
        var data = UserData()
        repeat(10) { data = Scheduler.grade(deck, data, first(data, day).id, true, day) }
        assertEquals(0, Scheduler.queue(deck, data, day).size)
        val tomorrow = Scheduler.queue(deck, data, day + 1)
        assertEquals(10, tomorrow.reviews.size)
        assertEquals(10, tomorrow.fresh.size)
    }

    /** Отвечаем по одной, как в приложении: очередь пересчитывается после каждого ответа. */
    private fun study(start: UserData, today: Long): Pair<UserData, List<String>> {
        var data = start
        val books = mutableListOf<String>()
        while (true) {
            val card = Scheduler.queue(deck, data, today).all.firstOrNull() ?: return data to books
            books += card.book
            data = Scheduler.grade(deck, data, card.id, true, today)
        }
    }

    @Test
    fun booksAreMixedWhileStudying() {
        val (data, firstDay) = study(UserData(), day)
        assertEquals(10, firstDay.size)
        // Семь включённых книг: уже среди первых семи ответов их большинство.
        assertTrue(firstDay.take(7).toSet().size >= 5)
        assertEquals(7, firstDay.toSet().size)
        assertTrue(firstDay.zipWithNext().all { (a, b) -> a != b })
        val (_, secondDay) = study(data, day + 1)
        assertEquals(20, secondDay.size)
        assertTrue(secondDay.zipWithNext().count { (a, b) -> a == b } <= 1)
    }

    @Test
    fun oneBookHistoryIsBalancedByOtherBooks() {
        val carnegie = deck.cards.filter { it.book == "Как завоёвывать друзей" }.take(10)
        val data = UserData(progress = carnegie.associate { it.id to app.pomnu.data.Progress(1, day + 5, day - 1) })
        assertTrue(Scheduler.queue(deck, data, day).fresh.none { it.book == carnegie[0].book })
    }

    @Test
    fun doubleTapDoesNotGradeTwice() {
        val id = first(UserData(), day).id
        val once = Scheduler.grade(deck, UserData(), id, true, day)
        assertEquals(once, Scheduler.grade(deck, once, id, true, day))
    }

    @Test
    fun newSectionIsOffByDefaultAndCanBeEnabled() {
        val newTitles = deck.books.filter { it.section == Section.NEW }.map { it.title }.toSet()
        val all = UserData(newPerDay = 1000)
        assertTrue(Scheduler.queue(deck, all, day).all.none { it.book in newTitles })
        val on = all.copy(bookEnabled = newTitles.associateWith { true })
        assertEquals(deck.cards.size, Scheduler.queue(deck, on, day).size)
    }

    @Test
    fun customEditsAndDeletesAreApplied() {
        val a = deck.cards[0]
        val b = deck.cards[1]
        val data = UserData(
            custom = listOf(Card("own-1", "q", "a", "Своя книга")),
            edits = mapOf(a.id to a.copy(question = "изменено")),
            deleted = setOf(b.id),
        )
        val cards = Scheduler.cards(deck, data)
        assertEquals("изменено", cards.first { it.id == a.id }.question)
        assertTrue(cards.none { it.id == b.id })
        assertEquals(Section.OWN, Scheduler.books(deck, data).last().section)
        assertEquals(data, importBackup(exportBackup(data)))
    }

    @Test
    fun foreignJsonIsRejected() {
        assertThrows(Exception::class.java) { importBackup("{}") }
        assertThrows(Exception::class.java) { importBackup("""{"app":"other","version":1,"data":{}}""") }
    }

    @Test
    fun reminderTimeIsAlwaysInFuture() {
        val now = ZonedDateTime.of(2026, 12, 22, 20, 0, 0, 0, ZoneId.of("Europe/Moscow"))
        assertEquals(23, nextTrigger(now, 20 * 60).dayOfMonth)
        assertEquals(22, nextTrigger(now, 21 * 60).dayOfMonth)
    }
}
