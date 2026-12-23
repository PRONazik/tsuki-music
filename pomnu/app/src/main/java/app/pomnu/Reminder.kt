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

object Reminder {
    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val data = Store.get(context).state.value.data
        alarms.cancel(intent(context))
        if (!data.reminderOn) return
        val at = nextTrigger(ZonedDateTime.now(), data.reminderMinutes).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        }
    }

    fun show(context: Context) {
        val count = Store.get(context).queue().size
        if (count == 0) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ежедневное напоминание", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            1,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("Помню")
                .setContentText("Пора вспомнить идеи из книг. Карточек на сегодня: $count")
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
        if (intent.action == null) Reminder.show(context)
        Reminder.schedule(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                refreshWidgets(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
