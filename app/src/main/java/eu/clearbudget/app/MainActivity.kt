package eu.clearbudget.app

import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.ClearBudgetApp
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.theme.ClearBudgetTheme

class MainActivity : ComponentActivity() {
    /** The notification was tapped and the list of Due entries is not open yet. */
    private var openDue by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Not again after turning the phone, nor when the app is opened from the recent apps later on.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openDue = intent.getBooleanExtra(EXTRA_OPEN_DUE, false)
        val settings = Settings(this)
        setContent {
            // Null for the first milliseconds: the window shows the page colour until then.
            val chosen by settings.appearance.collectAsStateWithLifecycle(initialValue = null)
            val appearance = chosen ?: return@setContent
            val dark = when (appearance) {
                Appearance.SYSTEM -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            LaunchedEffect(appearance) { rememberForNextStart(appearance) }
            LaunchedEffect(dark) {
                // Status bar icons follow the app, not the phone.
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            ClearBudgetTheme(dark) { ClearBudgetApp(openDue = openDue, onDueOpened = { openDue = false }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_DUE, false)) openDue = true
    }

    /** Tells Android 12 and newer, so that even the first frame of the next start has the right colour. */
    private fun rememberForNextStart(appearance: Appearance) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (appearance) {
                Appearance.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
                Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed for good, not just turned: an old "Undo" must not come back with the next start.
        if (isFinishing) Messages.clear()
    }

    companion object {
        /** True: show the Due entries. */
        const val EXTRA_OPEN_DUE = "open_due"
    }
}
