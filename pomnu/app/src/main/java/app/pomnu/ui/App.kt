package app.pomnu.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.pomnu.data.Store
import app.pomnu.widget.refreshWidgets
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private enum class Tab(val title: String) { STUDY("Учить"), BOOKS("Книги"), CARDS("Карточки"), SETTINGS("Настройки") }

enum class Mode { FAVORITES, SITUATIONS }

const val NEW_CARD = ""

private val widgetScope = MainScope()

/** Обновить виджеты после изменения данных из приложения. */
fun updateWidgets(context: Context) {
    val app = context.applicationContext
    widgetScope.launch { refreshWidgets(app) }
}

@Composable
fun App(store: Store, shared: String? = null, onSharedUsed: () -> Unit = {}) {
    val state by store.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.STUDY) }
    var bookFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf<Mode?>(null) }
    // null — редактор закрыт, NEW_CARD — новая карточка, иначе id.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(shared) {
        if (shared != null) {
            draft = shared
            mode = null
            editing = NEW_CARD
            onSharedUsed()
        }
    }

    editing?.let { id ->
        fun close() {
            editing = null
            draft = ""
        }
        BackHandler { close() }
        EditorScreen(store, state, id, bookFilter, draft, ::close)
        return
    }
    mode?.let {
        BackHandler { mode = null }
        when (it) {
            Mode.FAVORITES -> FavoritesScreen(store, state) { mode = null }
            Mode.SITUATIONS -> SituationsScreen(store, state) { mode = null }
        }
        return
    }
    BackHandler(enabled = tab != Tab.STUDY) { tab = Tab.STUDY }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = {
                            if (item == Tab.CARDS) bookFilter = null
                            tab = item
                        },
                        icon = {
                            Icon(
                                when (item) {
                                    Tab.STUDY -> Icons.Filled.PlayArrow
                                    Tab.BOOKS -> Icons.AutoMirrored.Filled.List
                                    Tab.CARDS -> Icons.Filled.Edit
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(item.title, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                Tab.STUDY -> StudyScreen(store, state) { mode = it }
                Tab.BOOKS -> BooksScreen(store, state) { bookFilter = it; tab = Tab.CARDS }
                Tab.CARDS -> CardsScreen(store, state, bookFilter, { bookFilter = it }) { editing = it }
                Tab.SETTINGS -> SettingsScreen(store, state)
            }
        }
    }
}
