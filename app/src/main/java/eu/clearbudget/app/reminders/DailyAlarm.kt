package eu.clearbudget.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eu.clearbudget.app.core.nextReminderAt
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The one daily alarm. Inexact on purpose: [AlarmManager.setAndAllowWhileIdle] needs no exact-alarm
 * permission and still fires in Doze, possibly a few minutes late.
 */
object DailyAlarm {
    fun schedule(context: Context, now: LocalDateTime) {
        val at = nextReminderAt(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }
}
