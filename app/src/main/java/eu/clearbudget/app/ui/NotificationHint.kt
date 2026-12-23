package eu.clearbudget.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import eu.clearbudget.app.R
import eu.clearbudget.app.reminders.NotificationPermission
import eu.clearbudget.app.ui.theme.clearColors

/** Says that Android blocks the notifications and opens the place to allow them; nothing if they work. */
@Composable
fun NotificationHint(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = clearColors
    var blocked by remember { mutableStateOf(!NotificationPermission.canPost(context)) }
    // Read again on the way back from the system settings.
    LifecycleResumeEffect(Unit) {
        blocked = !NotificationPermission.canPost(context)
        onPauseOrDispose { }
    }
    if (!blocked) return
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.soft)
            .clickable(role = Role.Button) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = c.heading)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.notifications_blocked), style = MaterialTheme.typography.bodyMedium, color = c.heading)
    }
}
