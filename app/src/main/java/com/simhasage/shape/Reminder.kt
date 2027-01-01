package com.simhasage.shape

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The daily line as a notification. Each alarm sets the next one. */
object Reminder {
    fun next(now: LocalDateTime, time: LocalTime, start: LocalDate): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return maxOf(next, start.atTime(time))
    }

    suspend fun schedule(app: ShapeApp) {
        val p = app.repo.prefsNow()
        val alarms = app.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            app, 2, Intent(app, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!p.reminderOn) return alarms.cancel(intent)
        val at = next(LocalDateTime.now(), p.reminderTime, p.start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = async(context) { app ->
        try {
            val today = LocalDate.now()
            if (app.repo.prefsNow().reminderOn)
                app.repo.lineFor(today)?.let { Notifications.daily(app, DayKind.of(today).title, it) }
        } finally {
            Reminder.schedule(app)
        }
    }
}

/** Alarms are lost when the phone restarts, so they are set again here. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        async(context) { app ->
            Reminder.schedule(app)
            app.timers.restore()
        }
    }

    private companion object {
        val actions = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
