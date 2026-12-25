package eu.clearbudget.app.ui.backup

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.R
import eu.clearbudget.app.cloud.backupOf
import eu.clearbudget.app.data.BackupSummary
import eu.clearbudget.app.data.OpenedBackup
import eu.clearbudget.app.data.RestoreUnfinishedException
import eu.clearbudget.app.reminders.Reminders
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupStep {
    data object Idle : BackupStep

    /** Before the file dialog. */
    data object AskNewPassword : BackupStep
    data object Working : BackupStep

    /** To open a file. */
    data class AskPassword(val wrong: Boolean) : BackupStep
    data class Confirm(val summary: BackupSummary) : BackupStep

    /** [reason] is a string resource. */
    data class Failed(val reason: Int) : BackupStep
}

/** True while a restore stopped half way: nothing may be entered then, the next attempt would replace it. */
val restoreUnfinished = MutableStateFlow(false)

class BackupViewModel(private val app: Application) : AndroidViewModel(app) {
    /** What the file dialog was opened for. In memory only, as passwords are never written down. */
    private class NewFile(val password: String?)

    /** A file to restore from; [temporary] is deleted afterwards. */
    private class Source(val uri: Uri, val temporary: File?)

    private val backup get() = backupOf(app)
    private var newFile: NewFile? = null
    private var source: Source? = null

    private val _step = MutableStateFlow<BackupStep>(BackupStep.Idle)
    val step: StateFlow<BackupStep> = _step.asStateFlow()

    fun askNewPassword() { _step.value = BackupStep.AskNewPassword }

    /** The file dialog comes next and answers with [fileCreated]. */
    fun begin(password: String?) {
        newFile = NewFile(password)
        _step.value = BackupStep.Idle
    }

    fun noFileDialog() {
        newFile = null
        fail(R.string.no_file_dialog)
    }

    fun fileCreated(uri: Uri?) {
        val wanted = newFile
        newFile = null
        if (uri == null) return
        if (wanted == null) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { backup.deleteIfEmpty(uri) } }
            fail(R.string.backup_lost_password)
            return
        }
        work(R.string.backup_failed) {
            val summary = backup.write(uri, wanted.password, LocalDate.now())
            Messages.show(Message({ stringResourceOf(R.string.backup_written, summary) }))
            BackupStep.Idle
        }
    }

    /** [known] is tried first; only if it does not fit, the user is asked. */
    fun open(uri: Uri, temporary: File? = null, known: String? = null) {
        forgetSource()
        source = Source(uri, temporary)
        read(known, typed = false)
    }

    fun passwordEntered(password: String) = read(password, typed = true)

    private fun read(password: String?, typed: Boolean) {
        val from = source ?: return cancel()
        work(R.string.restore_failed) {
            when (val opened = backup.open(from.uri, password)) {
                is OpenedBackup.Ready -> BackupStep.Confirm(opened.summary)
                OpenedBackup.PasswordNeeded -> BackupStep.AskPassword(wrong = false)
                OpenedBackup.WrongPassword -> BackupStep.AskPassword(wrong = typed)
                OpenedBackup.Damaged -> BackupStep.Failed(R.string.backup_damaged)
                OpenedBackup.TooNew -> BackupStep.Failed(R.string.backup_too_new)
                OpenedBackup.NotABackup -> BackupStep.Failed(R.string.backup_unknown)
            }
        }
    }

    fun confirm() {
        val summary = (_step.value as? BackupStep.Confirm)?.summary ?: return
        // An "Undo" from before would bring something back into the restored data.
        Messages.clear()
        work(R.string.restore_failed) {
            try {
                backup.restore()
            } catch (e: RestoreUnfinishedException) {
                restoreUnfinished.value = true
                throw e
            }
            forgetSource()
            Reminders.onAppOpened(app)
            Messages.show(Message({ stringResourceOf(R.string.backup_restored, summary) }))
            BackupStep.Idle
        }
    }

    /** Closes whatever is open. */
    fun cancel() {
        _step.value = BackupStep.Idle
        forgetSource()
        viewModelScope.launch(NonCancellable) { runCatching { backup.discard() } }
    }

    private fun fail(reason: Int) { _step.value = BackupStep.Failed(reason) }

    private fun forgetSource() {
        source?.temporary?.delete()
        source = null
    }

    /** Runs to its end even if the screen is left; a second tap meanwhile does nothing. */
    private fun work(failure: Int, block: suspend () -> BackupStep) {
        if (_step.value == BackupStep.Working) return
        _step.value = BackupStep.Working
        viewModelScope.launch {
            withContext(NonCancellable) {
                _step.value = try {
                    block()
                } catch (e: IOException) {
                    Log.e("Backup", "Failed", e)
                    BackupStep.Failed(failure)
                }
            }
        }
    }

    override fun onCleared() = forgetSource()
}
