package app.pomnu.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import java.io.File
import java.time.LocalDate

data class AppState(val data: UserData, val today: Long)

/** Единое хранилище для приложения, виджета и напоминаний (всё в одном процессе). */
class Store private constructor(context: Context) {
    val deck: Deck = parseDeck(context.assets.open("cards.json").bufferedReader().use { it.readText() })

    private val raw = File(context.filesDir, "data.json")
    private val file = AtomicFile(raw)
    private val _state = MutableStateFlow(AppState(load(), today()))
    val state: StateFlow<AppState> = _state.asStateFlow()

    private fun load(): UserData = try {
        AppJson.decodeFromString<UserData>(file.readFully().decodeToString())
    } catch (e: java.io.FileNotFoundException) {
        UserData()
    } catch (e: Exception) {
        // Повреждённый файл откладываем в сторону, а не затираем молча.
        raw.copyTo(File(raw.path + ".broken"), overwrite = true)
        UserData()
    }

    @Synchronized
    fun update(change: (UserData) -> UserData) {
        val old = _state.value.data
        val new = change(old)
        if (new != old) {
            val out = file.startWrite()
            try {
                out.write(AppJson.encodeToString(new).toByteArray())
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        }
        _state.value = AppState(new, today())
    }

    /** Наступил новый день — пересчитать очередь. */
    fun refreshDay() = update { it }

    fun grade(cardId: String, remembered: Boolean) =
        update { Scheduler.grade(deck, it, cardId, remembered, today()) }

    fun undo() = update { Scheduler.undo(it, today()) }

    fun toggleFavorite(cardId: String) = update {
        it.copy(favorites = if (cardId in it.favorites) it.favorites - cardId else it.favorites + cardId)
    }

    fun queue(): Scheduler.Queue = Scheduler.queue(deck, state.value.data, today())

    companion object {
        fun today(): Long = LocalDate.now().toEpochDay()

        @Volatile
        private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }

        /** Только для тестов. */
        fun reset() {
            instance = null
        }
    }
}
