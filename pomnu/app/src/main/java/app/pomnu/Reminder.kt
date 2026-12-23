package app.pomnu

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import app.pomnu.data.Store
import app.pomnu.data.autoBackup
import app.pomnu.widget.refreshWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private const val CHANNEL = "daily"

/** Ближайшее будущее наступление времени [minutes] (минуты от полуночи). */
fun nextTrigger(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    fun at(date: java.time.LocalDate) = date.atTime(minutes / 60, minutes % 60).atZone(now.zone)
    val today = at(now.toLocalDate())
    return if (today.isAfter(now)) today else at(now.toLocalDate().plusDays(1))
}

private const val EXTRA_SECOND = "second"

object Reminder {
    private fun intent(context: Context, second: Boolean) = PendingIntent.getBroadcast(
        context, if (second) 1 else 0,
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_SECOND, second),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val data = Store.get(context).state.value.data
        set(context, data.reminderOn, data.reminderMinutes, intent(context, false))
        set(context, data.secondReminderOn, data.secondReminderMinutes, intent(context, true))
    }

    private fun set(context: Context, on: Boolean, minutes: Int, intent: PendingIntent) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(intent)
        if (!on) return
        val at = nextTrigger(ZonedDateTime.now(), minutes).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    fun show(context: Context, second: Boolean) {
        val store = Store.get(context)
        val count = store.queue().size
        if (count == 0) return
        // Второе напоминание — только если сегодня ещё не занимались.
        if (second && Store.today() in store.state.value.data.studyDays) return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ежедневное напоминание", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (second) "Сегодня ещё не занимались. Карточек: $count" else
            "Пора вспомнить идеи из книг. Карточек на сегодня: $count"
        manager.notify(
            1,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("Помню")
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

/** Срабатывание будильника, а также перезагрузка, обновление приложения и смена времени. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.get(context).refreshDay()
        // Системные события только переносят будильник, уведомление шлёт лишь сам будильник.
        if (intent.action == null) Reminder.show(context, intent.getBooleanExtra(EXTRA_SECOND, false))
        Reminder.schedule(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                autoBackup(context.applicationContext)
                refreshWidgets(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
