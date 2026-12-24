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

    /** [mixed] — повторения и новые вперемешку, в порядке показа. */
    class Queue(
        val reviews: List<Card>,
        val fresh: List<Card>,
        private val mixed: List<Card>,
        val relearn: List<Card> = emptyList(),
    ) {
        val all: List<Card> get() = mixed + relearn
        val size: Int get() = mixed.size + relearn.size
    }

    /** Случайный, но неизменный в течение дня номер: порядок не скачет после каждого ответа. */
    private fun shuffleKey(value: String, today: Long) =
        kotlin.random.Random(value.hashCode() * 1_000_003L + today).nextLong()

    private fun relearnToday(data: UserData, today: Long) =
        if (data.relearnDay == today) data.relearn else emptyList()

    /** Повторения и новые из разных книг вперемешку, затем забытые сегодня. */
    fun queue(deck: Deck, data: UserData, today: Long): Queue {
        val enabled = books(deck, data).filter { isEnabled(it, data) }.map { it.title }
        val byBook = cards(deck, data).groupBy { it.book }
        val pool = enabled.flatMap { byBook[it].orEmpty() }

        val reviews = pool.filter { card -> data.progress[card.id]?.let { it.due <= today } == true }

        val introducedToday = data.progress.values.count { it.introduced == today }
        val room = (data.newPerDay - introducedToday).coerceAtLeast(0)
        // Новая берётся из книги, где начато меньше всего: так книги идут поровну.
        val fresh = enabled
            .flatMap { title ->
                val (seen, unseen) = byBook[title].orEmpty().partition { it.id in data.progress }
                unseen.mapIndexed { i, card -> card to seen.size + i }
            }
            .sortedWith(compareBy({ it.second }, { shuffleKey(it.first.book, today) }))
            .take(room)
            .map { it.first }

        var mixed = (reviews + fresh).sortedBy { shuffleKey(it.id, today) }
        // По возможности не показываем две карточки из одной книги подряд.
        mixed.firstOrNull { it.book != data.lastBook }?.let { next -> mixed = listOf(next) + (mixed - next) }

        val byId = pool.associateBy { it.id }
        return Queue(reviews, fresh, mixed, relearnToday(data, today).mapNotNull { byId[it] })
    }

    /** Интервал для избранного вдвое короче: 1, 2, 4, 15, 45 дней. */
    fun interval(stage: Int, favorite: Boolean): Long {
        val days = INTERVALS[stage.coerceIn(0, INTERVALS.lastIndex)]
        return if (favorite) (days + 1) / 2 else days
    }

    /**
     * «Помню»: 1 → 3 → 7 → 30 → 90 дней. «Не помню»: ещё раз в конце занятия и завтра,
     * лестница начинается сначала. Повтор в конце занятия расписание не меняет.
     * Карточка не из сегодняшней очереди (двойное нажатие, устаревший виджет) не меняется.
     */
    fun grade(deck: Deck, data: UserData, cardId: String, remembered: Boolean, today: Long): UserData {
        val queue = queue(deck, data, today)
        if (queue.all.none { it.id == cardId }) return data
        val repeat = queue.relearn.any { it.id == cardId }
        val book = queue.all.first { it.id == cardId }.book
        val old = data.progress[cardId]
        val stage = old?.stage ?: 0
        val favorite = data.favoritesMoreOften && cardId in data.favorites
        val introduced = old?.introduced ?: today
        val next = when {
            repeat -> old
            remembered -> Progress((stage + 1).coerceAtMost(MAX_STAGE), today + interval(stage, favorite), introduced)
            else -> Progress(1, today + 1, introduced)
        }
        val before = relearnToday(data, today)
        val fails = data.fails[cardId] ?: 0
        return data.copy(
            progress = if (next == null) data.progress else data.progress + (cardId to next),
            relearn = if (remembered) before - cardId else before - cardId + cardId,
            relearnDay = today,
            fails = if (!remembered && !repeat) data.fails + (cardId to fails + 1) else data.fails,
            studyDays = data.studyDays + today,
            undo = UndoStep(today, cardId, old, before, fails, today !in data.studyDays, data.lastBook),
            lastBook = book,
            widgetRevealed = null,
        )
    }

    fun canUndo(data: UserData, today: Long): Boolean = data.undo?.day == today

    fun undo(data: UserData, today: Long): UserData {
        val step = data.undo?.takeIf { it.day == today } ?: return data
        return data.copy(
            progress = step.progress?.let { data.progress + (step.cardId to it) } ?: (data.progress - step.cardId),
            relearn = step.relearn,
            relearnDay = today,
            fails = if (step.fails == 0) data.fails - step.cardId else data.fails + (step.cardId to step.fails),
            studyDays = if (step.firstOfDay) data.studyDays - today else data.studyDays,
            undo = null,
            lastBook = step.lastBook,
            widgetRevealed = null,
        )
    }

    /** Дней подряд; сегодняшний день ещё не обрывает серию. */
    fun streak(data: UserData, today: Long): Int {
        var day = if (today in data.studyDays) today else today - 1
        var count = 0
        while (day in data.studyDays) {
            count++
            day--
        }
        return count
    }

    /** Идея на практику: одна на день из уже изученных, избранные в приоритете. */
    fun practiceCard(deck: Deck, data: UserData, today: Long): Card? {
        val studied = cards(deck, data).filter { (data.progress[it.id]?.introduced ?: today) < today }
        val pool = studied.filter { it.id in data.favorites }.ifEmpty { studied }
        return if (pool.isEmpty()) null else pool[Math.floorMod(today * 31, pool.size.toLong()).toInt()]
    }

    /** Что показывает маленький виджет: избранное, иначе начатое, иначе всё включённое. */
    fun ideas(deck: Deck, data: UserData): List<Card> {
        val cards = cards(deck, data)
        return cards.filter { it.id in data.favorites }
            .ifEmpty { cards.filter { it.id in data.progress } }
            .ifEmpty {
                val enabled = books(deck, data).filter { isEnabled(it, data) }.map { it.title }.toSet()
                cards.filter { it.book in enabled }
            }
    }

    /**
     * Добавляет набор карточек, не трогая прогресс. Повторная загрузка того же набора обновляет
     * тексты. Карточки, уже встроенные в приложение, пропускаются.
     */
    fun addPack(deck: Deck, data: UserData, pack: Deck): UserData {
        val builtin = deck.cards.map { it.book to it.question }.toSet()
        val incoming = pack.cards
            .filter { (it.book to it.question) !in builtin }
            .map { it.copy(id = "pack:${it.book}:${it.id}") }
            .associateBy { it.id }
        val kept = data.custom.map { incoming[it.id] ?: it }
        val known = data.custom.map { it.id }.toSet()
        return data.copy(custom = kept + incoming.values.filter { it.id !in known }, deleted = data.deleted - incoming.keys)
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
