package eu.clearbudget.app.ui.backup

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.R
import eu.clearbudget.app.cloud.CloudBackup
import eu.clearbudget.app.cloud.CloudLink
import eu.clearbudget.app.cloud.CloudService
import eu.clearbudget.app.cloud.GoogleGrant
import eu.clearbudget.app.cloud.SaveResult
import eu.clearbudget.app.cloud.SavedBackup
import eu.clearbudget.app.data.GoogleBackup
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Where the user has to go to sign in. */
sealed interface SignInStep {
    data class Page(val url: String) : SignInStep
    class Window(val window: PendingIntent) : SignInStep
}

class CloudViewModel(application: Application) : AndroidViewModel(application) {
    /** The password goes along, so that a connection never becomes an unencrypted one by accident. */
    private class GoogleSignIn(val password: String?)

    private val cloud = CloudBackup.shared(application)
    private val googleBackup = GoogleBackup(application)
    private var googleSignIn: GoogleSignIn? = null

    val services: List<CloudService> = cloud.config.services
    val link: StateFlow<CloudLink?> = cloud.link

    var googleBackupOn by mutableStateOf(googleBackup.on)
        private set

    /** Something is under way that a second tap must not start again. */
    var busy by mutableStateOf(false)
        private set

    var step by mutableStateOf<SignInStep?>(null)
        private set

    /** To choose from; null while no choice is open. */
    var backups by mutableStateOf<List<SavedBackup>?>(null)
        private set

    fun switchGoogleBackup(on: Boolean) {
        googleBackup.on = on
        googleBackupOn = on
    }

    fun connect(service: CloudService, password: String?) = work {
        try {
            when {
                service != CloudService.GOOGLE_DRIVE -> step = SignInStep.Page(cloud.signInPage(service, password))
                !cloud.google.available() -> tell(R.string.cloud_no_play_services)
                else -> {
                    googleSignIn = GoogleSignIn(password)
                    take(cloud.google.authorize())
                }
            }
        } catch (_: IOException) {
            tell(R.string.cloud_not_connected)
        }
    }

    fun googleAnswered(answer: Intent?) = work { take(cloud.google.grantFrom(answer)) }

    private suspend fun take(grant: GoogleGrant?) {
        val signIn = googleSignIn
        when {
            grant is GoogleGrant.Ask -> step = SignInStep.Window(grant.window)
            grant is GoogleGrant.Granted && signIn != null -> tellConnected(cloud.finishGoogle(grant.token, signIn.password))
            else -> tell(R.string.cloud_not_connected)
        }
        if (grant !is GoogleGrant.Ask) googleSignIn = null
    }

    /** The page or window is open, or could not be opened. */
    fun stepTaken(opened: Boolean) {
        step = null
        if (!opened) tell(R.string.cloud_not_connected)
    }

    fun disconnect() = work {
        try {
            cloud.disconnect()
        } catch (_: IOException) {
            Messages.showSaveFailed()
        }
    }

    fun saveNow() = work {
        when (cloud.save(always = true)) {
            SaveResult.SAVED, SaveResult.UNCHANGED -> tell(R.string.cloud_saved)
            SaveResult.EMPTY -> tell(R.string.cloud_nothing_to_save)
            SaveResult.FAILED, SaveResult.SIGN_IN_AGAIN -> tell(R.string.cloud_not_saved)
            SaveResult.NOT_LINKED, SaveResult.LATER -> Unit
        }
    }

    fun chooseBackup() = work {
        val found = cloud.backups()
        when {
            found == null -> tell(R.string.cloud_not_read)
            found.isEmpty() -> tell(R.string.cloud_no_backups)
            else -> backups = found
        }
    }

    fun closeChoice() { backups = null }

    /** Hands the file and the password of the connection to [onFile], which asks before anything is replaced. */
    fun fetch(saved: SavedBackup, onFile: (File, String?) -> Unit) {
        backups = null
        work {
            val file = cloud.fetch(saved)
            if (file == null) tell(R.string.cloud_not_read) else onFile(file, link.value?.password)
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    companion object {
        fun tell(@StringRes text: Int) = Messages.show(Message({ stringResource(text) }))

        fun tellConnected(connected: Boolean) = tell(if (connected) R.string.cloud_now_connected else R.string.cloud_not_connected)
    }
}
