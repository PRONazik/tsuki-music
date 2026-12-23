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
)
