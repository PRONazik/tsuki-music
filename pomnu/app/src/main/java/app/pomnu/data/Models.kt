package app.pomnu.data

import kotlinx.serialization.Serializable

/** [disputed] — пояснение, почему идея спорная; null, если пометки нет. */
@Serializable
data class Card(
    val id: String,
    val question: String,
    val answer: String,
    val book: String,
    val topic: String = "",
    val disputed: String? = null,
    /** Жизненная ситуация без названия книги — для режима «Ситуации». */
    val situation: String? = null,
)

data class Book(val title: String, val author: String, val section: Section)

enum class Section { READ, NEW, OWN }

class Deck(val books: List<Book>, val cards: List<Card>)

/** Дни считаются как LocalDate.toEpochDay(). */
@Serializable
data class Progress(
    val stage: Int,
    val due: Long,
    val introduced: Long,
)

@Serializable
data class UserData(
    val progress: Map<String, Progress> = emptyMap(),
    val custom: List<Card> = emptyList(),
    val edits: Map<String, Card> = emptyMap(),
    val deleted: Set<String> = emptySet(),
    val bookEnabled: Map<String, Boolean> = emptyMap(),
    val newPerDay: Int = 10,
    val reminderOn: Boolean = true,
    val reminderMinutes: Int = 20 * 60,
    val widgetRevealed: String? = null,
    val favorites: Set<String> = emptySet(),
    val favoritesMoreOften: Boolean = true,
    val notes: Map<String, String> = emptyMap(),
    /** Забытое сегодня: показываем ещё раз в конце занятия. Действует только в [relearnDay]. */
    val relearn: List<String> = emptyList(),
    val relearnDay: Long = 0,
    val fails: Map<String, Int> = emptyMap(),
    val studyDays: Set<Long> = emptySet(),
    val undo: UndoStep? = null,
    val practiceOn: Boolean = true,
    /** День → получилось ли применить идею дня. */
    val practice: Map<Long, Boolean> = emptyMap(),
    val secondReminderOn: Boolean = false,
    val secondReminderMinutes: Int = 22 * 60,
    val ideaIndex: Int = 0,
    /** Книга последней отвеченной карточки, чтобы следующая была из другой. */
    val lastBook: String? = null,
    // Настройки этого телефона, в экспорт не входят.
    val backupFolder: String? = null,
    val lastBackup: Long = 0,
)

/** Всё, что нужно, чтобы откатить последний ответ. */
@Serializable
data class UndoStep(
    val day: Long,
    val cardId: String,
    val progress: Progress?,
    val relearn: List<String>,
    val fails: Int,
    val firstOfDay: Boolean,
    val lastBook: String? = null,
)
