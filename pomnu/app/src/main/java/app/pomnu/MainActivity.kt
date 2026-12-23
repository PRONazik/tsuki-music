package app.pomnu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.pomnu.data.Store
import app.pomnu.data.autoBackup
import app.pomnu.ui.App
import app.pomnu.ui.PomnuTheme
import kotlinx.coroutines.launch

/** Текст, присланный через «Поделиться» или меню выделения. */
fun sharedText(intent: Intent?): String? = when (intent?.action) {
    Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
    Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
    else -> null
}?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var shared by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val store = Store.get(this)
        if (savedInstanceState == null) shared = sharedText(intent)
        setContent { PomnuTheme { App(store, shared) { shared = null } } }

        if (savedInstanceState == null && shared == null && Build.VERSION.SDK_INT >= 33 &&
            store.state.value.data.reminderOn &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shared = sharedText(intent) ?: shared
    }

    override fun onResume() {
        super.onResume()
        Store.get(this).refreshDay()
        Reminder.schedule(this)
        lifecycleScope.launch { autoBackup(applicationContext) }
    }
}
