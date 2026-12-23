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
import androidx.compose.ui.unit.dp
import app.pomnu.Reminder
import app.pomnu.data.AppState
import app.pomnu.data.Store
import app.pomnu.data.UserData
import app.pomnu.data.exportBackup
import app.pomnu.data.importBackup
import app.pomnu.widget.PomnuWidgetReceiver
import app.pomnu.widget.refreshWidgets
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
        scope.launch { refreshWidgets(context.applicationContext) }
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineSmall)

        Block("Новых карточек в день") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(onClick = { change { it.copy(newPerDay = (it.newPerDay - 1).coerceAtLeast(0)) } }) {
                    Text("−")
                }
                Text("${data.newPerDay}", style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { change { it.copy(newPerDay = (it.newPerDay + 1).coerceAtMost(100)) } }) {
                    Text("+")
                }
            }
        }

        Block("Напоминание раз в день") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val time = "%02d:%02d".format(data.reminderMinutes / 60, data.reminderMinutes % 60)
                TextButton(onClick = {
                    TimePickerDialog(
                        context, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                        { _, h, m -> change { it.copy(reminderMinutes = h * 60 + m, reminderOn = true) } },
                        data.reminderMinutes / 60, data.reminderMinutes % 60, true,
                    ).show()
                }, modifier = Modifier.weight(1f)) {
                    Text("$time — изменить")
                }
                Switch(data.reminderOn, { on -> change { it.copy(reminderOn = on) } })
            }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }) { Text("Разрешения на уведомления") }
        }

        Block("Виджет") {
            FilledTonalButton(onClick = {
                val manager = context.getSystemService(AppWidgetManager::class.java)
                if (manager.isRequestPinAppWidgetSupported) {
                    manager.requestPinAppWidget(ComponentName(context, PomnuWidgetReceiver::class.java), null, null)
                } else {
                    toast(context, "Добавьте виджет долгим нажатием на главном экране")
                }
            }) { Text("Добавить на главный экран") }
        }

        Block("Копия прогресса и своих карточек") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { export.launch("pomnu-${LocalDate.now()}.json") }) { Text("Экспорт") }
                FilledTonalButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Импорт") }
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
                    change { incoming }
                    toast(context, "Импортировано")
                }) { Text("Заменить") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Отмена") } },
        )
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
