package eu.clearbudget.app.reminders

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import eu.clearbudget.app.MainActivity
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Due
import eu.clearbudget.app.data.defaultCurrencyCode
import eu.clearbudget.app.ui.MoneyFormat

/** The one notification about everything that is due; a new one replaces the old one. */
object Notifier {
    const val CHANNEL_ID = "due"
    private const val DUE = 1

    /** Creates the channel, or renames it after a language change. */
    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    @SuppressLint("MissingPermission") // The caller asks NotificationPermission.canPost first.
    fun show(context: Context, due: List<Due>, currencyCode: String?) {
        val resources = context.resources
        val single = due.singleOrNull()
        val title = if (single != null) resources.getString(R.string.reminder_one, single.name)
        else resources.getQuantityString(R.plurals.reminder_many, due.size, due.size)
        val text = if (single != null) {
            val amount = MoneyFormat(currencyCode ?: defaultCurrencyCode(), resources.configuration.locales[0]).format(single.amount)
            if (single.kind == Kind.INCOME) "+$amount" else amount
        } else {
            due.map { it.name }.distinct().joinToString()
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openDue(context))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(DUE, notification)
    }

    /** Takes the notification away: it was seen, or its number is no longer right. */
    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(DUE)

    private fun openDue(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_DUE, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
