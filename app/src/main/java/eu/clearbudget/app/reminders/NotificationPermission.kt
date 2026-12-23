package eu.clearbudget.app.reminders

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** The notification permission (Android 13 and newer), asked for after the first Recurring entry was added. */
object NotificationPermission {
    /** The permission to request, or null on older versions, where none is needed. */
    val name: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null

    fun isGranted(context: Context): Boolean =
        name == null || ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED

    /** True if a notification would really show: allowed, and neither the app nor the channel switched off. */
    fun canPost(context: Context): Boolean {
        val manager = NotificationManagerCompat.from(context)
        return isGranted(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(Notifier.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }
}
