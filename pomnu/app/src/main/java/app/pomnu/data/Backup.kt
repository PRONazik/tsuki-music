package app.pomnu.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NAME = "pomnu-auto.json"

/** Раз в неделю перезаписывает копию в выбранной папке. Неудача повторится при следующем запуске. */
suspend fun autoBackup(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
    val store = Store.get(context)
    val data = store.state.value.data
    val folder = data.backupFolder ?: return@withContext false
    if (!force && Store.today() - data.lastBackup < 7) return@withContext false
    val ok = runCatching {
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(folder))!!
        val file = dir.findFile(NAME) ?: dir.createFile("application/json", NAME)!!
        context.contentResolver.openOutputStream(file.uri, "wt")!!.use {
            it.write(exportBackup(data).toByteArray())
        }
    }.isSuccess
    if (ok) store.update { it.copy(lastBackup = Store.today()) }
    ok
}
