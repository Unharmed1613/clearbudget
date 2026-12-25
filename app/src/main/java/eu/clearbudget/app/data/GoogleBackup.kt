package eu.clearbudget.app.data

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit

/**
 * Whether Android may back up the app with Google; off until the user switches it on (ADR 0004). In preferences of
 * its own, because the agent has to know at once. They are part of the backup, so it stays on on the next phone.
 */
class GoogleBackup(context: Context) {
    private val preferences = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    var on: Boolean
        get() = preferences.getBoolean("on", false)
        // At once: the next backup may run in another process.
        set(value) = preferences.edit(commit = true) { putBoolean("on", value) }

    companion object {
        /** Named in backup_rules.xml and data_extraction_rules.xml. Tests use a file of their own. */
        @VisibleForTesting
        @Volatile internal var fileName = "google_backup"
    }
}

/** Moving to a new phone directly involves no server, so it always works. */
internal fun mayBackUp(on: Boolean, transportFlags: Int): Boolean =
    on || transportFlags and BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER != 0

/** Hands nothing to Android while [GoogleBackup] is off. */
class OptInBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        if (mayBackUp(GoogleBackup(this).on, data.transportFlags)) super.onFullBackup(data)
    }

    // Only for key-value backups, which the manifest rules out.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
