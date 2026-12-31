package eu.clearbudget.app.cloud

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import eu.clearbudget.app.data.Backup
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.data.backupExtension
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A Backup at the service. [own] tells those of this installation from those of other devices. */
data class SavedBackup(val file: CloudFile, val day: LocalDate, val own: Boolean)

/** [LATER]: it is too big for mobile data and waits for Wi-Fi. */
enum class SaveResult { SAVED, UNCHANGED, EMPTY, LATER, NOT_LINKED, SIGN_IN_AGAIN, FAILED }

/** When the next automatic Backup may run. */
data class CloudSchedule(val waitMillis: Long, val onlyWifi: Boolean)

/** Above this, a Backup is a big one. */
private const val BIG = 5L * 1024 * 1024

/** A small Backup follows each change; a big one, with its photos, goes out once a day and never on mobile data. */
internal fun scheduleFor(link: CloudLink, now: Long): CloudSchedule {
    val soon = 60_000L
    if (link.savedBytes <= BIG) return CloudSchedule(soon, onlyWifi = false)
    val nextDay = (link.savedAt ?: 0) + 24 * 60 * 60_000L
    return CloudSchedule((nextDay - now).coerceIn(soon, 24 * 60 * 60_000L), onlyWifi = true)
}

/** Keeps one Backup per day at the service the user has connected, the last [KEPT] of them (docs/adr/0007). */
class CloudBackup(
    val config: CloudConfig,
    private val store: LinkStore,
    private val oauth: OAuth,
    val google: GoogleAccess,
    private val transport: Transport,
    private val installId: () -> String,
    private val backup: () -> Backup,
    private val hasAmounts: suspend () -> Boolean,
    /** For files on their way. */
    private val folder: File,
    private val clock: () -> ZonedDateTime,
    private val schedule: (CloudSchedule) -> Unit,
    private val cancelScheduled: () -> Unit,
    /** True on mobile data. */
    private val isMetered: () -> Boolean,
) {
    private val saving = Mutex()

    /** Something may have changed while a Backup was on its way. */
    private val changedMeanwhile = AtomicBoolean(false)

    val link: StateFlow<CloudLink?> = store.link

    /** The app was left, so something may have changed; [save] finds out. */
    fun changed() {
        // Scheduling now would stop the job that is saving, and a big Backup would never get through.
        changedMeanwhile.set(true)
        if (saving.isLocked) return
        changedMeanwhile.set(false)
        val link = link.value ?: return
        if (link.problem != CloudProblem.SIGN_IN_AGAIN) schedule(scheduleFor(link, now()))
    }

    /** The page to sign in on. The answer comes to [finishSignIn]. [password] encrypts the Backups. */
    suspend fun signInPage(service: CloudService, password: String?): String = withContext(Dispatchers.IO) {
        oauth.begin(service, password).also(store::begin).let(oauth::pageFor)
    }

    /** Takes the address the browser came back with: true if connected, null if nobody waits for such an answer. */
    suspend fun finishSignIn(answer: Uri): Boolean? = withContext(Dispatchers.IO) {
        // Anyone can open such an address, so one with a wrong state is not worth a word.
        val signIn = answer.getQueryParameter("state")?.let { takeSignIn(it) } ?: return@withContext null
        val code = answer.getQueryParameter("code")
        if (code.isNullOrBlank() || !oauth.isFresh(signIn) || answer.path != oauth.redirect(signIn.service).toUri().path) {
            return@withContext false
        }
        connect {
            val tokens = oauth.exchange(signIn, code)
            CloudLink(
                signIn.service, accessToken = tokens.access, refreshToken = tokens.refresh.orEmpty(),
                expiresAt = tokens.expiresAt, password = signIn.password,
            )
        }
    }

    private fun takeSignIn(state: String): SignIn? = try {
        store.takeSignIn(state)
    } catch (_: IOException) {
        null
    }

    /** [token] is what Play services gave after the user agreed. */
    suspend fun finishGoogle(token: String, password: String?): Boolean = withContext(Dispatchers.IO) {
        connect {
            val account = google.accountOf(token, transport)
            // Several accounts may be on the phone, so it has to work for this one without a question.
            google.forAccount(account).token(null)
            CloudLink(CloudService.GOOGLE_DRIVE, account = account, password = password)
        }
    }

    private suspend fun connect(newLink: suspend () -> CloudLink): Boolean {
        try {
            store.connect(newLink())
        } catch (_: IOException) {
            return false
        }
        changed()
        return true
    }

    /** Forgets the service. The Backups there stay. */
    suspend fun disconnect() = withContext(Dispatchers.IO) {
        cancelScheduled()
        store.disconnect()
    }

    /** Saves when something has changed since the last time, or [always], and then also on mobile data. */
    suspend fun save(always: Boolean = false): SaveResult {
        val result = saving.withLock {
            changedMeanwhile.set(false)
            saveNow(always)
        }
        if (changedMeanwhile.get() || result == SaveResult.LATER) changed()
        return result
    }

    private suspend fun saveNow(always: Boolean): SaveResult {
        val link = link.value ?: return SaveResult.NOT_LINKED
        return withContext(Dispatchers.IO) {
            val file = File(folder.apply { mkdirs() }, "upload")
            try {
                // An app without amounts is most likely a new phone that is yet to be restored.
                if (!hasAmounts()) return@withContext SaveResult.EMPTY
                val backup = backup()
                val print = backup.fingerprint()
                if (!always && print == link.savedPrint && link.problem == null) return@withContext SaveResult.UNCHANGED
                val today = clock().toLocalDate()
                backup.write(Uri.fromFile(file), link.password, today)
                val size = file.length()
                if (!always && size > BIG && isMetered()) {
                    store.update(link.id) { it.copy(savedBytes = size) }
                    return@withContext SaveResult.LATER
                }
                val files = filesOf(link)
                // Android may stop the job meanwhile. What arrives all the same has to be remembered, or it is sent again.
                withContext(NonCancellable) {
                    files.write(cloudName(today, installId(), link.password != null), file)
                    store.update(link.id) { it.copy(savedAt = now(), savedPrint = print, savedBytes = size, problem = null) }
                }
                tidyUp(files)
                SaveResult.SAVED
            } catch (_: SignInNeededException) {
                note(link, CloudProblem.SIGN_IN_AGAIN)
                SaveResult.SIGN_IN_AGAIN
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not only IOException: a full or locked phone also fails in the database and the keystore.
                Log.e("Backup", "Not saved in the cloud", e)
                note(link, CloudProblem.NO_ANSWER)
                SaveResult.FAILED
            } finally {
                file.delete()
            }
        }
    }

    /** Only Backups of this installation. When it fails, the next one does it. */
    private suspend fun tidyUp(files: CloudFiles) = try {
        backupsIn(files.list(), installId()).filter { it.own }.drop(KEPT).forEach { files.delete(it.file) }
    } catch (_: IOException) {
        // The Backup itself is safe.
    }

    /** Newest first; null when the service does not answer. */
    suspend fun backups(): List<SavedBackup>? = asking { backupsIn(it.list(), installId()) }

    /** Fetches it into a file, which the caller deletes. Null when the service does not answer. */
    suspend fun fetch(saved: SavedBackup): File? = asking { files ->
        val file = File(folder.apply { mkdirs() }, "download")
        try {
            files.read(saved.file, file)
            file
        } catch (e: IOException) {
            file.delete()
            throw e
        }
    }

    private suspend fun <T> asking(question: suspend (CloudFiles) -> T): T? = withContext(Dispatchers.IO) {
        val link = link.value ?: return@withContext null
        try {
            question(filesOf(link))
        } catch (_: SignInNeededException) {
            note(link, CloudProblem.SIGN_IN_AGAIN)
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun note(link: CloudLink, problem: CloudProblem) {
        try {
            store.update(link.id) { it.copy(problem = problem) }
        } catch (_: IOException) {
            // No room even for that; the next attempt finds out again.
        }
    }

    private fun filesOf(link: CloudLink): CloudFiles {
        val access = when (link.service) {
            CloudService.GOOGLE_DRIVE -> google.forAccount(link.account.orEmpty())
            else -> OAuthAccess(link, store, oauth, ::now)
        }
        return cloudFiles(link.service, access, transport)
    }

    private fun now() = clock().toInstant().toEpochMilli()

    companion object {
        const val KEPT = 3

        /** Tests put one without a network here. */
        @VisibleForTesting
        @Volatile internal var instance: CloudBackup? = null

        /** The one of the process, so that every screen and the job see the same connection. */
        fun shared(context: Context): CloudBackup =
            instance ?: synchronized(this) { instance ?: create(context.applicationContext).also { instance = it } }

        @SuppressLint("MissingPermission") // Needed only while connected, and a service is offered only with the permission (InternetTest).
        private fun create(app: Context) = CloudBackup(
            config = CloudConfig.REGISTERED,
            store = LinkStore(linkFile(app), KeystoreSealer),
            oauth = OAuth(CloudConfig.REGISTERED, app.packageName, HttpsTransport, System::currentTimeMillis),
            google = PlayGoogleAccess(app),
            transport = HttpsTransport,
            installId = { installId(app) },
            backup = { backupOf(app) },
            hasAmounts = { BudgetRepository(BudgetDb.shared(app)).hasAmounts.first() },
            folder = File(app.cacheDir, "cloud"),
            clock = { ZonedDateTime.now() },
            schedule = { CloudBackupJob.schedule(app, it) },
            cancelScheduled = { CloudBackupJob.cancel(app) },
            isMetered = { app.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered },
        )
    }
}

/** The [Backup] of the stored data. */
fun backupOf(context: Context): Backup {
    val db = BudgetDb.shared(context)
    return Backup(context, db, Settings(context), ReceiptStore(context, BudgetRepository(db)))
}

private val BACKUP_NAME = Regex("""clearbudget-(\d{4}-\d{2}-\d{2})-([0-9a-f]{4})\.(clearbudget|zip)""")

internal fun cloudName(day: LocalDate, installId: String, encrypted: Boolean) = "clearbudget-$day-$installId.${backupExtension(encrypted)}"

/** Newest first; files of another kind are left out, so they are never deleted either. */
internal fun backupsIn(files: List<CloudFile>, installId: String): List<SavedBackup> = files.mapNotNull { file ->
    val (day, id) = BACKUP_NAME.matchEntire(file.name)?.destructured ?: return@mapNotNull null
    try {
        SavedBackup(file, LocalDate.parse(day), own = id == installId)
    } catch (_: DateTimeParseException) {
        null
    }
}.sortedWith(compareByDescending<SavedBackup> { it.day }.thenByDescending { it.own }.thenBy { it.file.name })
