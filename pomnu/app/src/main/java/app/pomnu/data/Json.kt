package app.pomnu.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val AppJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
}

@Serializable
private data class CardsFile(val books: List<BookEntry>)

@Serializable
private data class BookEntry(
    val title: String,
    val author: String = "",
    val section: String = "read",
    val cards: List<CardEntry>,
)

@Serializable
private data class CardEntry(
    val id: String,
    val topic: String = "",
    val question: String,
    val answer: String,
    val disputed: String? = null,
    val situation: String? = null,
)

fun parseDeck(text: String): Deck {
    val file = AppJson.decodeFromString<CardsFile>(text)
    return Deck(
        books = file.books.map { Book(it.title, it.author, if (it.section == "new") Section.NEW else Section.READ) },
        cards = file.books.flatMap { b ->
            b.cards.map { Card(it.id, it.question, it.answer, b.title, it.topic, it.disputed, it.situation) }
        },
    )
}

/** Набор карточек в формате cards.json. Бросает исключение, если файл не такой или пустой. */
fun parsePack(text: String): Deck = parseDeck(text).also { deck ->
    require(deck.cards.isNotEmpty())
    require(deck.books.all { it.title.isNotBlank() })
    require(deck.cards.all { it.id.isNotBlank() && it.question.isNotBlank() && it.answer.isNotBlank() })
}

/** Файл экспорта. Поля app и data обязательны, чтобы случайный JSON не стёр прогресс. */
@Serializable
private data class Backup(val app: String, val version: Int, val data: UserData)

fun exportBackup(data: UserData): String = AppJson.encodeToString(Backup("pomnu", 1, data.copy(widgetRevealed = null, undo = null, backupFolder = null, lastBackup = 0)))

/** Бросает исключение, если это не резервная копия «Помню». */
fun importBackup(text: String): UserData {
    val backup = AppJson.decodeFromString<Backup>(text)
    require(backup.app == "pomnu" && backup.version == 1)
    val data = backup.data
    return data.copy(
        newPerDay = data.newPerDay.coerceIn(0, 100),
        reminderMinutes = data.reminderMinutes.coerceIn(0, 24 * 60 - 1),
        secondReminderMinutes = data.secondReminderMinutes.coerceIn(0, 24 * 60 - 1),
        widgetRevealed = null,
        undo = null,
        backupFolder = null,
        lastBackup = 0,
    )
}
