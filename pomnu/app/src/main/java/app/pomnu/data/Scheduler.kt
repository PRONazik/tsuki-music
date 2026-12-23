package app.pomnu.data

/** Вся логика повторений — чистые функции без Android, их проверяют тесты. */
object Scheduler {
    val INTERVALS = listOf(1L, 3L, 7L, 30L, 90L)
    private const val MAX_STAGE = 5

    /** Ступень, с которой идея считается закреплённой (интервал дошёл до 30 дней). */
    const val SOLID_STAGE = 4

    fun cards(deck: Deck, data: UserData): List<Card> =
        deck.cards.filter { it.id !in data.deleted }.map { data.edits[it.id] ?: it } + data.custom

    fun books(deck: Deck, data: UserData): List<Book> {
        val known = deck.books.map { it.title }.toSet()
        val own = cards(deck, data).map { it.book }.distinct()
            .filter { it !in known }
            .map { Book(it, "", Section.OWN) }
        return deck.books + own
    }

    fun isEnabled(book: Book, data: UserData): Boolean =
        data.bookEnabled[book.title] ?: (book.section != Section.NEW)

    class Queue(val reviews: List<Card>, val fresh: List<Card>) {
        val all: List<Card> get() = reviews + fresh
        val size: Int get() = reviews.size + fresh.size
    }

    /** Сначала повторения (самые просроченные), затем новые — по очереди из каждой книги. */
    fun queue(deck: Deck, data: UserData, today: Long): Queue {
        val enabled = books(deck, data).filter { isEnabled(it, data) }.map { it.title }
        val byBook = cards(deck, data).groupBy { it.book }
        val pool = enabled.flatMap { byBook[it].orEmpty() }

        val reviews = pool
            .mapNotNull { card -> data.progress[card.id]?.let { card to it } }
            .filter { (_, p) -> p.due <= today }
            .sortedBy { (_, p) -> p.due }
            .map { it.first }

        val introducedToday = data.progress.values.count { it.introduced == today }
        val room = (data.newPerDay - introducedToday).coerceAtLeast(0)
        val unseen = enabled.map { title -> byBook[title].orEmpty().filter { it.id !in data.progress } }
        val rounds = unseen.maxOfOrNull { it.size } ?: 0
        val fresh = (0 until rounds).asSequence()
            .flatMap { i -> unseen.asSequence().mapNotNull { it.getOrNull(i) } }
            .take(room)
            .toList()
        return Queue(reviews, fresh)
    }

    /**
     * «Помню»: 1 → 3 → 7 → 30 → 90 дней. «Не помню»: завтра, и лестница начинается сначала
     * (завтрашний повтор — это её первая ступень).
     * Карточка не из сегодняшней очереди (двойное нажатие, устаревший виджет) не меняется.
     */
    fun grade(deck: Deck, data: UserData, cardId: String, remembered: Boolean, today: Long): UserData {
        if (queue(deck, data, today).all.none { it.id == cardId }) return data
        val old = data.progress[cardId]
        val stage = old?.stage ?: 0
        val next = if (remembered) {
            Progress(
                stage = (stage + 1).coerceAtMost(MAX_STAGE),
                due = today + INTERVALS[stage.coerceIn(0, INTERVALS.lastIndex)],
                introduced = old?.introduced ?: today,
            )
        } else {
            Progress(stage = 1, due = today + 1, introduced = old?.introduced ?: today)
        }
        return data.copy(progress = data.progress + (cardId to next), widgetRevealed = null)
    }

    data class BookStats(val total: Int, val started: Int, val solid: Int, val fraction: Float)

    fun stats(cards: List<Card>, data: UserData): BookStats {
        val progress = cards.mapNotNull { data.progress[it.id] }
        return BookStats(
            total = cards.size,
            started = progress.size,
            solid = progress.count { it.stage >= SOLID_STAGE },
            fraction = if (cards.isEmpty()) 0f else progress.sumOf { it.stage }.toFloat() / (MAX_STAGE * cards.size),
        )
    }
}
