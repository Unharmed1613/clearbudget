package eu.clearbudget.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires once a day at the reminder time. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.checkAsync(context, goAsync())
}
