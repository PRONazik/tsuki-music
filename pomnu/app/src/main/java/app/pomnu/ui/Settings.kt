package app.pomnu.ui

import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pomnu.Reminder
import app.pomnu.data.AppState
import app.pomnu.data.Scheduler
import app.pomnu.data.Store
import app.pomnu.data.autoBackup
import app.pomnu.data.parsePack
import app.pomnu.data.UserData
import app.pomnu.data.exportBackup
import app.pomnu.data.importBackup
import app.pomnu.widget.IdeaWidgetReceiver
import app.pomnu.widget.PomnuWidgetReceiver
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.time.LocalDate

private val scope = MainScope()

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

@Composable
fun SettingsScreen(store: Store, state: AppState) {
    val context = LocalContext.current
    val data = state.data
    var pendingImport by remember { mutableStateOf<UserData?>(null) }

    fun change(block: (UserData) -> UserData) {
        store.update(block)
        Reminder.schedule(context)
        updateWidgets(context)
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use {
                it.write(exportBackup(store.state.value.data).toByteArray())
            }
        }.isSuccess
        toast(context, if (ok) "Сохранено" else "Не удалось сохранить файл")
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            importBackup(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.onSuccess { pendingImport = it }
            .onFailure { toast(context, "Это не файл резервной копии «Помню»") }
    }

    val addPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            parsePack(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.onSuccess { pack ->
            val before = store.state.value.data.custom.size
            change { Scheduler.addPack(store.deck, it, pack) }
            toast(context, "Добавлено карточек: ${store.state.value.data.custom.size - before}")
        }.onFailure { toast(context, "Это не набор карточек") }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
        change { it.copy(backupFolder = uri.toString(), lastBackup = 0) }
        scope.launch {
            val ok = autoBackup(context.applicationContext, force = true)
            toast(context, if (ok) "Копия сохранена" else "Не удалось записать в эту папку")
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineSmall)

        Block("Занятия") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Новых в день", Modifier.weight(1f))
                OutlinedButton(onClick = { change { it.copy(newPerDay = (it.newPerDay - 1).coerceAtLeast(0)) } }) {
                    Text("−")
                }
                Text("${data.newPerDay}", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = { change { it.copy(newPerDay = (it.newPerDay + 1).coerceAtMost(100)) } }) {
                    Text("+")
                }
            }
            Toggle("Избранное чаще", "Интервалы вдвое короче, действует со следующего ответа", data.favoritesMoreOften) { on ->
                change { it.copy(favoritesMoreOften = on) }
            }
            Toggle("Идея на практику", "Одна строка на экране «Учить»", data.practiceOn) { on ->
                change { it.copy(practiceOn = on) }
            }
        }

        Block("Напоминания") {
            ReminderRow("Каждый день", data.reminderOn, data.reminderMinutes) { on, minutes ->
                change { it.copy(reminderOn = on, reminderMinutes = minutes) }
            }
            ReminderRow("Если не занимались", data.secondReminderOn, data.secondReminderMinutes) { on, minutes ->
                change { it.copy(secondReminderOn = on, secondReminderMinutes = minutes) }
            }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }) { Text("Разрешения на уведомления") }
        }

        Block("Добавить виджет") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { pinWidget(context, PomnuWidgetReceiver::class.java) }) { Text("Вопросы") }
                FilledTonalButton(onClick = { pinWidget(context, IdeaWidgetReceiver::class.java) }) { Text("Идея") }
            }
        }

        Block("Карточки и копии") {
            FilledTonalButton(onClick = { addPack.launch(arrayOf("*/*")) }) { Text("Добавить набор карточек") }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { export.launch("pomnu-${LocalDate.now()}.json") }) { Text("Экспорт") }
                FilledTonalButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Импорт") }
            }
            val auto = when {
                data.backupFolder == null -> "Выключена"
                data.lastBackup == 0L -> "Папка выбрана, копии ещё не было"
                else -> "Последняя копия: ${LocalDate.ofEpochDay(data.lastBackup)}"
            }
            Text("Автокопия раз в неделю. $auto", color = Palette.muted)
            Row {
                TextButton(onClick = { folder.launch(null) }) { Text("Выбрать папку") }
                if (data.backupFolder != null) {
                    TextButton(onClick = { change { it.copy(backupFolder = null, lastBackup = 0) } }) { Text("Выключить") }
                }
            }
        }

        Text("Приложение работает без интернета: у него нет на это разрешения.", color = Palette.muted)
    }

    pendingImport?.let { incoming ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Заменить данные?") },
            text = {
                Text(
                    "В файле: карточек с прогрессом — ${incoming.progress.size}, своих — ${incoming.custom.size}. " +
                        "Текущий прогресс, свои карточки и настройки будут заменены.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    change { incoming.copy(backupFolder = it.backupFolder, lastBackup = it.lastBackup) }
                    toast(context, "Импортировано")
                }) { Text("Заменить") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Отмена") } },
        )
    }
}

private fun pinWidget(context: Context, receiver: Class<*>) {
    val manager = context.getSystemService(AppWidgetManager::class.java)
    if (manager.isRequestPinAppWidgetSupported) {
        manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
    } else {
        toast(context, "Добавьте виджет долгим нажатием на главном экране")
    }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(hint, color = Palette.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onChange, Modifier.testTag(title))
    }
}

@Composable
private fun ReminderRow(title: String, on: Boolean, minutes: Int, onChange: (Boolean, Int) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        TextButton(onClick = {
            TimePickerDialog(
                context, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                { _, h, m -> onChange(true, h * 60 + m) }, minutes / 60, minutes % 60, true,
            ).show()
        }) { Text("%02d:%02d".format(minutes / 60, minutes % 60)) }
        Switch(on, { onChange(it, minutes) }, Modifier.testTag(title))
    }
}

@Composable
private fun Block(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
