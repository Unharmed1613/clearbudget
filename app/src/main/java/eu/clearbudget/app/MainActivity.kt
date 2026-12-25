package eu.clearbudget.app

import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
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
import androidx.lifecycle.lifecycleScope
import eu.clearbudget.app.cloud.CloudBackup
import eu.clearbudget.app.cloud.backupOf
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.RestoreUnfinishedException
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.ClearBudgetApp
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.backup.CloudViewModel
import eu.clearbudget.app.ui.backup.UnfinishedScreen
import eu.clearbudget.app.ui.backup.restoreUnfinished
import eu.clearbudget.app.ui.theme.ClearBudgetTheme
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** The notification was tapped and the list of Due entries is not open yet. */
    private var openDue by mutableStateOf(false)

    /** A restore that was cut off is completed. Without one this takes a single look at the disk. */
    private var prepared by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Not again after turning the phone, nor when the app is opened from the recent apps later on.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openDue = intent.getBooleanExtra(EXTRA_OPEN_DUE, false)
        if (savedInstanceState == null) takeSignIn(intent)
        prepare()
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
            val unfinished by restoreUnfinished.collectAsStateWithLifecycle()
            if (!prepared) return@setContent
            ClearBudgetTheme(dark) { if (unfinished) UnfinishedScreen(::prepare) else ClearBudgetApp(openDue = openDue, onDueOpened = { openDue = false }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_DUE, false)) openDue = true
        takeSignIn(intent)
    }

    override fun onStop() {
        super.onStop()
        val app = applicationContext
        background.launch { CloudBackup.shared(app).changed() }
    }

    /** The browser came back from a cloud service. */
    private fun takeSignIn(intent: Intent) {
        val answer = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW } ?: return
        val app = applicationContext
        background.launch { CloudBackup.shared(app).finishSignIn(answer)?.let(CloudViewModel::tellConnected) }
    }

    private fun prepare() {
        lifecycleScope.launch {
            restoreUnfinished.value = try {
                backupOf(this@MainActivity).finishRestore(dropOpened = started.compareAndSet(false, true))
                false
            } catch (_: RestoreUnfinishedException) {
                true
            } catch (e: IOException) {
                // Nothing was changed.
                Log.e("Backup", "The restore could not be completed", e)
                false
            }
            prepared = true
            // Not earlier: photos of a restore that is being completed belong to no Entry yet.
            if (!restoreUnfinished.value) cleanUpOnce()
        }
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

    /** Once per process and not in the way of the start; a failure only leaves files for the next time. */
    private fun cleanUpOnce() {
        if (!cleanedUp.compareAndSet(false, true)) return
        val app = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ReceiptStore(app, BudgetRepository(BudgetDb.shared(app))).cleanUp(System.currentTimeMillis()) }
                .onFailure { Log.e("Receipts", "Clean-up failed", it) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed for good, not just turned: an old "Undo" must not come back with the next start.
        if (isFinishing) Messages.clear()
    }

    companion object {
        private val started = AtomicBoolean(false)
        private val cleanedUp = AtomicBoolean(false)

        /** For work that goes on when the activity is gone; a failure costs one automatic backup, not the app. */
        private val background = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.e("Backup", "Cloud", e) },
        )

        /** True: show the Due entries. */
        const val EXTRA_OPEN_DUE = "open_due"
    }
}
