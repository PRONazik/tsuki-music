package app.pomnu

import app.pomnu.data.Scheduler
import app.pomnu.data.UserData
import app.pomnu.data.exportBackup
import app.pomnu.data.importBackup
import app.pomnu.data.parseDeck
import app.pomnu.data.parsePack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeaturesTest {
    private val deck = parseDeck(File("src/main/assets/cards.json").readText())
    private val day = 20_000L
    private val one = UserData(newPerDay = 1)
    private val id = Scheduler.queue(deck, one, day).all.single().id

    @Test
    fun forgottenCardComesBackSameDayWithoutChangingSchedule() {
        var data = Scheduler.grade(deck, one, id, false, day)
        assertEquals(listOf(id), Scheduler.queue(deck, data, day).relearn.map { it.id })
        data = Scheduler.grade(deck, data, id, false, day)
        assertEquals(1, data.fails[id])
        data = Scheduler.grade(deck, data, id, true, day)
        assertEquals(0, Scheduler.queue(deck, data, day).size)
        assertEquals(day + 1, data.progress.getValue(id).due)
        assertEquals(1, data.progress.getValue(id).stage)
    }

    @Test
    fun undoRestoresPreviousState() {
        val graded = Scheduler.grade(deck, one, id, false, day)
        val back = Scheduler.undo(graded, day)
        assertNull(back.progress[id])
        assertTrue(back.relearn.isEmpty() && back.fails.isEmpty() && back.studyDays.isEmpty())
        assertEquals(id, Scheduler.queue(deck, back, day).all.single().id)
        assertEquals(graded, Scheduler.undo(graded, day + 1))
    }

    @Test
    fun favoritesRepeatTwiceAsOftenOnlyWhenEnabled() {
        assertEquals(listOf(1L, 2L, 4L, 15L, 45L), (0..4).map { Scheduler.interval(it, true) })
        for ((on, expected) in listOf(true to 2L, false to 3L)) {
            var data = one.copy(favorites = setOf(id), favoritesMoreOften = on)
            data = Scheduler.grade(deck, data, id, true, day)
            val next = data.progress.getValue(id).due
            data = Scheduler.grade(deck, data, id, true, next)
            assertEquals(expected, data.progress.getValue(id).due - next)
        }
    }

    @Test
    fun streakSurvivesUntilTheDayEnds() {
        val data = UserData(studyDays = setOf(day - 3, day - 2, day - 1))
        assertEquals(3, Scheduler.streak(data, day))
        assertEquals(0, Scheduler.streak(data, day + 1))
    }

    @Test
    fun packAddsCardsAndKeepsProgress() {
        val pack = parsePack("""{"books":[{"title":"Новая","cards":[{"id":"1","question":"q","answer":"a"}]}]}""")
        val studied = Scheduler.grade(deck, one, id, true, day)
        var data = Scheduler.addPack(deck, studied, pack)
        data = Scheduler.addPack(deck, data, pack)
        assertEquals(1, data.custom.size)
        assertEquals(studied.progress, data.progress)
        // Встроенный файл как набор ничего не дублирует.
        assertTrue(Scheduler.addPack(deck, studied, deck).custom.isEmpty())
        assertThrows(Exception::class.java) { parsePack("""{"books":[]}""") }
        assertThrows(Exception::class.java) { parsePack(exportBackup(data)) }
    }

    @Test
    fun oldBackupStillImportsAndFolderStaysLocal() {
        val old = """{"app":"pomnu","version":1,"data":{"progress":{"$id":{"stage":2,"due":5,"introduced":4}},"newPerDay":7}}"""
        assertEquals(7, importBackup(old).newPerDay)
        assertNull(importBackup(exportBackup(UserData(backupFolder = "content://x"))).backupFolder)
    }
}
