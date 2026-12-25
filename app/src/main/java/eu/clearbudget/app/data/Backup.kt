package eu.clearbudget.app.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import eu.clearbudget.app.BuildConfig
import eu.clearbudget.app.core.BACKUP_FORMAT
import eu.clearbudget.app.core.BackupAccount
import eu.clearbudget.app.core.BackupBudget
import eu.clearbudget.app.core.BackupCategory
import eu.clearbudget.app.core.BackupData
import eu.clearbudget.app.core.BackupDue
import eu.clearbudget.app.core.BackupEntry
import eu.clearbudget.app.core.BackupRecurring
import eu.clearbudget.app.core.DecodedBackup
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.decodeBackup
import eu.clearbudget.app.core.encodeBackup
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class BackupSummary(val createdOn: LocalDate, val entries: Int, val receipts: Int)

sealed interface OpenedBackup {
    data class Ready(val summary: BackupSummary) : OpenedBackup
    data object PasswordNeeded : OpenedBackup

    /** Or the beginning of the file is damaged, which looks the same. */
    data object WrongPassword : OpenedBackup
    data object Damaged : OpenedBackup
    data object TooNew : OpenedBackup
    data object NotABackup : OpenedBackup
}

/** The tables are replaced, the settings are not: nothing may be entered until [Backup.finishRestore] worked. */
class RestoreUnfinishedException(cause: Throwable) : IOException(cause)

/** The phone could not take a photo out of the file; the file itself may be fine. */
private class NotStoredException(cause: Throwable) : IOException(cause)

fun backupExtension(encrypted: Boolean) = if (encrypted) "clearbudget" else "zip"

fun backupFileName(today: LocalDate, encrypted: Boolean): String = "clearbudget-$today.${backupExtension(encrypted)}"

/** Writes everything into one file and takes it back; the format is described in docs/adr/0006. */
class Backup(context: Context, private val db: BudgetDb, private val settings: Settings, private val receipts: ReceiptStore) {
    private val resolver: ContentResolver = context.contentResolver
    private val folder = File(ReceiptStore.testRoot ?: context.filesDir, "restore")
    private val unpackedReceipts = File(folder, "receipts")
    private val unpackedData = File(folder, DATA)

    /** Exists once the user has confirmed: from then on the restore has to be completed. */
    private val marker = File(folder, "ready")

    /** Writes the file and reads it back completely before returning. On failure deletes it and throws [IOException]. */
    suspend fun write(uri: Uri, password: String?, today: LocalDate): BackupSummary = working {
        var begun = false
        try {
            val data = snapshot(today, BuildConfig.VERSION_NAME)
            (resolver.openOutputStream(uri, "wt") ?: throw IOException("No place for the file")).use {
                begun = true
                writeTo(it, data, password)
            }
            val read = (resolver.openInputStream(uri) ?: throw IOException("The file cannot be read back")).use { input ->
                read(input, password) { _, photo -> photo.skipToEnd() }
            }
            if ((read as? Read.Ok)?.data != data) throw IOException("The file does not hold what was written")
            data.summary()
        } catch (e: Exception) {
            runCatching { if (begun) delete(uri) else deleteIfEmpty(uri) }
            throw e
        }
    }

    /** Changes whenever a new Backup would hold something else than the last one, its date aside. */
    suspend fun fingerprint(): String = working {
        val text = encodeBackup(snapshot(LocalDate.ofEpochDay(0), appVersion = ""))
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** Unpacks and checks everything into a folder of its own; the stored data stay as they are. */
    suspend fun open(uri: Uri, password: String?): OpenedBackup = working {
        folder.deleteRecursively()
        if (!unpackedReceipts.mkdirs()) throw IOException("No room to unpack")
        var ready = false
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Nothing behind the address")
            when (val read = input.use { read(it, password, ::unpack) }) {
                is Read.Problem -> read.answer
                is Read.Ok -> {
                    unpackedData.writeText(encodeBackup(read.data))
                    ready = true
                    OpenedBackup.Ready(read.data.summary())
                }
            }
        } finally {
            if (!ready) folder.deleteRecursively()
        }
    }

    /** Forgets what [open] prepared. */
    suspend fun discard() = withContext(Dispatchers.IO) { mutex.withLock { if (!marker.exists()) folder.deleteRecursively() } }

    /** Replaces everything by what [open] prepared. Throws [RestoreUnfinishedException] or, with nothing changed, [IOException]. */
    suspend fun restore() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!unpackedData.exists()) throw IOException("Nothing is open")
            marker.writeText("")
            finish()
        }
    }

    /**
     * Completes a restore that was cut off. [dropOpened] also drops what was only opened: right when the
     * process starts, wrong when just the screen is built anew and still asks whether to restore.
     */
    suspend fun finishRestore(dropOpened: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            when {
                marker.exists() -> finish()
                dropOpened -> folder.deleteRecursively()
            }
        }
    }

    /** Every step may be repeated until the marker is gone. */
    private suspend fun finish() {
        try {
            val data = (decodeBackup(unpackedData.readText()) as? DecodedBackup.Ok)?.data ?: throw IOException("Unpacked data are damaged")
            // Until the Entries are there, their photos look unused.
            ReceiptStore.undisturbed {
                for (photo in unpackedReceipts.listFiles().orEmpty()) {
                    val target = receipts.file(photo.name).apply { parentFile?.mkdirs() }
                    if (!photo.renameTo(target)) throw IOException("A photo could not be stored")
                }
                db.withTransaction { db.dao().replaceAll(data) }
            }
            try {
                settings.restore(data.settings)
            } catch (e: IOException) {
                throw RestoreUnfinishedException(e)
            }
        } catch (e: RestoreUnfinishedException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The tables are as before. Photos that were moved already belong to no Entry and are cleaned up later.
            marker.delete()
            folder.deleteRecursively()
            throw e.asIOException()
        }
        marker.delete()
        folder.deleteRecursively()
        receipts.syncGallery()
    }

    /** One at a time, and never between the two halves of a restore. */
    private suspend fun <T> working(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (marker.exists()) throw IOException("A restore is not finished yet")
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw e.asIOException()
            }
        }
    }

    private suspend fun snapshot(today: LocalDate, appVersion: String): BackupData {
        val stored = settings.forBackup()
        return db.withTransaction {
            val dao = db.dao()
            BackupData(
                formatVersion = BACKUP_FORMAT,
                createdOn = today.toString(),
                appVersion = appVersion,
                settings = stored,
                accounts = dao.accounts().map { BackupAccount(it.id, it.name) },
                categories = dao.categories().map { BackupCategory(it.id, it.kind.name, it.key, it.name, it.color, it.symbol, it.position) },
                entries = dao.entries().map {
                    BackupEntry(it.id, it.accountId, it.kind.name, it.amount, it.categoryId, it.date.toString(), it.note, it.receiptFile, it.createdAt)
                },
                recurring = dao.allRecurring().map {
                    BackupRecurring(
                        it.id, it.accountId, it.name, it.kind.name, it.amount, it.categoryId, it.interval.name,
                        it.anchor.toString(), it.generatedThrough?.toString(),
                    )
                },
                due = dao.allDue().map { BackupDue(it.id, it.recurringId, it.accountId, it.date.toString(), it.name, it.kind.name, it.amount, it.categoryId) },
                budgets = dao.budgets().map { BackupBudget(it.id, it.categoryId, it.amount, it.validFrom.toString()) },
                receipts = dao.usedReceipts().filter { receipts.file(it).isFile }.sorted(),
            )
        }
    }

    private fun writeTo(out: OutputStream, data: BackupData, password: String?) {
        ZipOutputStream(if (password == null) out.buffered() else BackupCrypto.encrypting(out, password).buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(encodeBackup(data).toByteArray())
            zip.closeEntry()
            for (name in data.receipts) {
                zip.putNextEntry(ZipEntry(RECEIPTS + name))
                receipts.file(name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private sealed interface Read {
        class Ok(val data: BackupData) : Read
        class Problem(val answer: OpenedBackup) : Read
    }

    /** Reads the whole file, because only its end shows that nothing is missing. */
    private fun read(source: InputStream, password: String?, onReceipt: (name: String, content: InputStream) -> Unit): Read {
        val input = BufferedInputStream(source)
        input.mark(START)
        val buffer = ByteArray(START)
        var count = 0
        while (count < START) {
            val more = input.read(buffer, count, START - count)
            if (more < 0) break
            count += more
        }
        input.reset()
        val start = buffer.copyOf(count)
        return try {
            when {
                BackupCrypto.isEncrypted(start) ->
                    if (password == null) Read.Problem(OpenedBackup.PasswordNeeded)
                    else readZip(BackupCrypto.decrypting(input, password), onReceipt)
                count >= 2 && start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte() -> readZip(input, onReceipt)
                else -> Read.Problem(OpenedBackup.NotABackup)
            }
        } catch (_: WrongPasswordException) {
            Read.Problem(OpenedBackup.WrongPassword)
        } catch (e: NotStoredException) {
            throw e
        } catch (_: IOException) {
            Read.Problem(OpenedBackup.Damaged)
        } catch (_: IllegalArgumentException) {
            // ZipInputStream says so about names it cannot read.
            Read.Problem(OpenedBackup.Damaged)
        }
    }

    private fun readZip(content: InputStream, onReceipt: (String, InputStream) -> Unit): Read {
        val zip = ZipInputStream(content)
        if (zip.nextEntry?.name != DATA) return Read.Problem(OpenedBackup.Damaged)
        val data = when (val decoded = decodeBackup(zip.readText())) {
            is DecodedBackup.Ok -> decoded.data
            DecodedBackup.TooNew -> return Read.Problem(OpenedBackup.TooNew)
            DecodedBackup.Damaged -> return Read.Problem(OpenedBackup.Damaged)
        }
        val missing = data.receipts.toMutableSet()
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.removePrefix(RECEIPTS)
            // Only names from data.json, which decodeBackup has checked, ever become a file.
            if (entry.name.startsWith(RECEIPTS) && missing.remove(name)) onReceipt(name, zip)
        }
        content.skipToEnd()
        return if (missing.isEmpty()) Read.Ok(data) else Read.Problem(OpenedBackup.Damaged)
    }

    private fun InputStream.readText(): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toString("UTF-8")
            out.write(buffer, 0, count)
            if (out.size() > MAX_DATA) throw IOException("The data are too long")
        }
    }

    private fun unpack(name: String, content: InputStream) {
        val out = try {
            File(unpackedReceipts, name).outputStream()
        } catch (e: IOException) {
            throw NotStoredException(e)
        }
        out.use {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = content.read(buffer)
                if (count < 0) break
                try {
                    it.write(buffer, 0, count)
                } catch (e: IOException) {
                    throw NotStoredException(e)
                }
            }
        }
    }

    private fun InputStream.skipToEnd() {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (read(buffer) >= 0) Unit
    }

    /** Removes a file that never got its content, but not an older Backup that the user chose to overwrite. */
    fun deleteIfEmpty(uri: Uri) {
        val empty = resolver.openInputStream(uri)?.use { it.read() < 0 } ?: false
        if (empty) delete(uri)
    }

    /** Removes a file that was begun. */
    private fun delete(uri: Uri) {
        if (uri.scheme == ContentResolver.SCHEME_FILE) uri.path?.let { File(it).delete() } else DocumentsContract.deleteDocument(resolver, uri)
    }

    private companion object {
        const val DATA = "data.json"
        const val RECEIPTS = "receipts/"
        const val START = 8
        const val MAX_DATA = 100 * 1024 * 1024

        /** Every Backup of the process works in the same folder. */
        val mutex = Mutex()
    }
}

private fun Exception.asIOException() = this as? IOException ?: IOException(this)

private fun BackupData.summary() = BackupSummary(LocalDate.parse(createdOn), entries.size, receipts.size)

private suspend fun BudgetDao.replaceAll(data: BackupData) {
    clearDue()
    clearRecurring()
    clearBudgets()
    clearEntries()
    clearCategories()
    clearAccounts()
    insertAccounts(data.accounts.map { AccountEntity(it.id, it.name) })
    insertCategories(data.categories.map { CategoryEntity(it.id, Kind.valueOf(it.kind), it.key, it.name, it.color, it.symbol, it.position) })
    insertEntries(
        data.entries.map {
            EntryEntity(it.id, it.accountId, Kind.valueOf(it.kind), it.amount, it.categoryId, LocalDate.parse(it.date), it.note, it.receiptFile, it.createdAt)
        },
    )
    insertAllRecurring(
        data.recurring.map {
            RecurringEntity(
                it.id, it.accountId, it.name, Kind.valueOf(it.kind), it.amount, it.categoryId, Interval.valueOf(it.interval),
                LocalDate.parse(it.anchor), it.generatedThrough?.let(LocalDate::parse),
            )
        },
    )
    insertAllDue(data.due.map { DueEntity(it.id, it.recurringId, it.accountId, LocalDate.parse(it.date), it.name, Kind.valueOf(it.kind), it.amount, it.categoryId) })
    insertBudgets(data.budgets.map { BudgetEntity(it.id, it.categoryId, it.amount, LocalDate.parse(it.validFrom)) })
}
