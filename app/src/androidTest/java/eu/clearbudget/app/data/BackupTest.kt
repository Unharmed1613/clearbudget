package eu.clearbudget.app.data

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.BackupSettings
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "backup-test")
    private val file = File(root, "backup")
    private val uri = Uri.fromFile(file)
    private val settings = Settings(context)
    private val today = LocalDate.of(2026, 12, 24)
    private val photo = "${UUID.randomUUID()}.jpg"
    private val photoBytes = Random(1).nextBytes(200_000)
    private lateinit var before: BackupSettings
    private var inGallery = false
    private lateinit var db: BudgetDb
    private val stores = mutableListOf<BudgetDb>()

    @Before
    fun setUp() = runBlocking {
        root.deleteRecursively()
        root.mkdirs()
        before = settings.forBackup()
        inGallery = settings.receiptsInGallery.first()
        settings.setReceiptsInGallery(false)
        db = newDb()
        fill()
    }

    @After
    fun tearDown() = runBlocking {
        settings.restore(before)
        settings.setReceiptsInGallery(inGallery)
        Gallery(context).clear()
        stores.forEach { it.close() }
        root.deleteRecursively()
        ReceiptStore.testRoot = null
    }

    /** Each phone has a database and photos of its own. */
    private fun newDb(): BudgetDb {
        ReceiptStore.testRoot = File(root, "phone${stores.size}").apply { mkdirs() }
        return Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build().also { stores += it }
    }

    private fun backup(settings: Settings = this.settings) = Backup(context, db, settings, ReceiptStore(context, BudgetRepository(db)))

    private val folder get() = File(ReceiptStore.testRoot, "restore")

    private suspend fun fill() {
        val repository = BudgetRepository(db)
        val categories = repository.categories.first()
        val eating = categories.first { it.key == "eating_out" }
        repository.saveCategory(eating.copy(name = "Kantine"))
        val own = repository.saveCategory(Category(0, Kind.EXPENSE, null, "Garten 🌱", "green", "home", 0))
        val receipts = File(ReceiptStore.testRoot, "receipts").apply { mkdirs() }
        File(receipts, photo).writeBytes(photoBytes)
        repository.add(Entry(0, Kind.EXPENSE, 1_250, own, today, "Äpfel\nund \"mehr\"", photo, 1))
        repository.add(Entry(0, Kind.EXPENSE, 300, eating.id, today.minusDays(1), null, null, 2))
        repository.add(Entry(0, Kind.INCOME, 200_000, categories.first { it.key == "salary" }.id, today, null, null, 3))
        repository.setBudget(null, 100_000, budgetMonthOf(today, 1))
        repository.setBudget(own, 5_000, budgetMonthOf(today, 1))
        repository.saveRecurring(0, RecurringDraft("Miete", Kind.EXPENSE, 80_000, own, Interval.MONTHLY, today.minusMonths(2)), today)
        repository.skipDue(repository.due.first().first().id)
        settings.setCurrency("JPY")
        settings.setSaveWithButton(true)
    }

    private suspend fun tables(db: BudgetDb) = db.dao().run { listOf(accounts(), categories(), entries(), allRecurring(), allDue(), budgets()) }

    private suspend fun moveToNewPhone() {
        db = newDb()
        settings.setCurrency("EUR")
        settings.setSaveWithButton(false)
        val repository = BudgetRepository(db)
        repository.add(Entry(0, Kind.EXPENSE, 999, repository.categories.first().first().id, today, "eigene", null, 9))
    }

    private fun everythingComesBack(password: String?) = runBlocking {
        val wanted = tables(db)
        assertTrue(wanted.all { it.isNotEmpty() })
        assertEquals(BackupSummary(today, 3, 1), backup().write(uri, password, today))
        moveToNewPhone()
        assertEquals(OpenedBackup.Ready(BackupSummary(today, 3, 1)), backup().open(uri, password))
        backup().restore()
        assertRestored(wanted)
        // What was skipped stays skipped.
        BudgetRepository(db).generateDue(today)
        assertEquals(wanted[4], db.dao().allDue())
    }

    private suspend fun assertRestored(wanted: List<List<Any>>) {
        assertEquals(wanted, tables(db))
        assertEquals("JPY", settings.chosenCurrency.first())
        assertTrue(settings.saveWithButton.first())
        assertArrayEquals(photoBytes, File(ReceiptStore.testRoot, "receipts/$photo").readBytes())
        assertFalse(folder.exists())
    }

    /** The gallery follows the restored Entries, while the switch itself stays as it is on this phone. */
    @Test
    fun theGalleryShowsWhatWasRestored() = runBlocking {
        val gallery = Gallery(context)
        gallery.clear()
        backup().write(uri, null, today)
        moveToNewPhone()
        val repository = BudgetRepository(db)
        val own = "${UUID.randomUUID()}.jpg"
        val store = ReceiptStore(context, repository)
        store.file(own).apply { parentFile!!.mkdirs(); writeBytes(photoBytes) }
        repository.add(Entry(0, Kind.EXPENSE, 5, repository.categories.first().first().id, today, null, own, 10))
        store.showInGallery(true)
        assertEquals(listOf(own), gallery.names())
        backup().open(uri, null)
        backup().restore()
        val end = System.currentTimeMillis() + 10_000
        while (gallery.names() != listOf(photo) && System.currentTimeMillis() < end) delay(50)
        assertEquals(listOf(photo), gallery.names())
        assertTrue(settings.receiptsInGallery.first())
    }

    /** Otherwise a photo released at that moment could be deleted right after it was restored. */
    @Test
    fun aRestoreWaitsUntilNoPhotoIsBeingDeleted() = runBlocking {
        backup().write(uri, null, today)
        moveToNewPhone()
        backup().open(uri, null)
        val restored = File(ReceiptStore.testRoot, "receipts/$photo")
        val restoring = ReceiptStore.undisturbed {
            launch(Dispatchers.IO) { backup().restore() }.also {
                delay(500)
                assertFalse(restored.exists())
                assertEquals(1, db.dao().entries().size)
            }
        }
        restoring.join()
        assertArrayEquals(photoBytes, restored.readBytes())
        assertEquals(3, db.dao().entries().size)
    }

    @Test fun everythingComesBackWithoutAPassword() = everythingComesBack(null)

    @Test fun everythingComesBackWithAPassword() = everythingComesBack("test-passwort")

    @Test
    fun openingChangesNothing() = runBlocking {
        backup().write(uri, null, today)
        moveToNewPhone()
        val wanted = tables(db)
        backup().open(uri, null)
        assertTrue(folder.exists())
        backup().discard()
        assertFalse(folder.exists())
        assertEquals(wanted, tables(db))
        assertEquals("EUR", settings.chosenCurrency.first())
        assertThrows(IOException::class.java) { runBlocking { backup().restore() } }
        Unit
    }

    @Test
    fun cutFilesAreRefused() = runBlocking {
        for (password in listOf(null, "test-passwort")) {
            backup().write(uri, password, today)
            val whole = file.readBytes()
            for (percent in listOf(1, 10, 50, 90)) {
                file.writeBytes(whole.copyOf(whole.size * percent / 100))
                val opened = backup().open(uri, password)
                assertFalse("$percent % with $password: $opened", opened is OpenedBackup.Ready)
                assertFalse(folder.exists())
            }
        }
    }

    @Test
    fun eachProblemHasItsOwnAnswer() = runBlocking {
        backup().write(uri, "test-passwort", today)
        assertEquals(OpenedBackup.PasswordNeeded, backup().open(uri, null))
        assertEquals(OpenedBackup.WrongPassword, backup().open(uri, "falsches-passwort"))
        file.writeText("Einkaufszettel")
        assertEquals(OpenedBackup.NotABackup, backup().open(uri, null))
        file.writeText("")
        assertEquals(OpenedBackup.NotABackup, backup().open(uri, null))
        zip("other.txt" to "x")
        assertEquals(OpenedBackup.Damaged, backup().open(uri, null))
        zip("data.json" to """{"formatVersion":2,"new":[]}""")
        assertEquals(OpenedBackup.TooNew, backup().open(uri, null))
        // The list names a photo that is not in the file.
        backup().write(uri, null, today)
        val data = ZipFile(file).use { zip -> zip.getInputStream(zip.getEntry("data.json")).readBytes().decodeToString() }
        zip("data.json" to data)
        assertEquals(OpenedBackup.Damaged, backup().open(uri, null))
    }

    private fun zip(vararg entries: Pair<String, String>) = ZipOutputStream(file.outputStream()).use { zip ->
        for ((name, text) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray())
        }
    }

    @Test
    fun missingPhotosDoNotStopABackup() = runBlocking {
        File(ReceiptStore.testRoot, "receipts/$photo").delete()
        assertEquals(BackupSummary(today, 3, 0), backup().write(uri, null, today))
        moveToNewPhone()
        backup().open(uri, null)
        backup().restore()
        assertEquals(1, db.dao().entries().count { it.receiptFile == photo })
    }

    @Test
    fun aRestoreCutOffIsFinishedAtTheNextStart() = runBlocking {
        val wanted = tables(db)
        backup().write(uri, null, today)
        moveToNewPhone()
        backup().open(uri, null)
        File(folder, "ready").writeText("")
        // The first half had been done.
        val receipts = File(ReceiptStore.testRoot, "receipts").apply { mkdirs() }
        assertTrue(File(folder, "receipts/$photo").renameTo(File(receipts, photo)))
        // Nothing is backed up in this state.
        assertThrows(IOException::class.java) { runBlocking { backup().fingerprint() } }
        backup().finishRestore(dropOpened = true)
        assertRestored(wanted)
    }

    @Test
    fun openedButNotConfirmedIsDroppedAtTheNextStart() = runBlocking {
        backup().write(uri, null, today)
        moveToNewPhone()
        val wanted = tables(db)
        backup().open(uri, null)
        backup().finishRestore(dropOpened = true)
        assertFalse(folder.exists())
        assertEquals(wanted, tables(db))
    }

    @Test
    fun turningThePhoneKeepsWhatIsOpened() = runBlocking {
        val wanted = tables(db)
        backup().write(uri, null, today)
        moveToNewPhone()
        backup().open(uri, null)
        backup().finishRestore(dropOpened = false)
        backup().restore()
        assertRestored(wanted)
    }

    @Test
    fun onlyAnEmptyFileIsDeletedWithoutAsking() {
        val old = File(root, "old").apply { writeText("precious") }
        val empty = File(root, "empty").apply { writeText("") }
        backup().deleteIfEmpty(Uri.fromFile(old))
        backup().deleteIfEmpty(Uri.fromFile(empty))
        assertEquals("precious", old.readText())
        assertFalse(empty.exists())
    }

    @Test
    fun failingSettingsKeepTheRestoreOpen() = runBlocking {
        val wanted = tables(db)
        backup().write(uri, null, today)
        moveToNewPhone()
        backup().open(uri, null)
        val broken = Settings(object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("Full")
        })
        assertThrows(RestoreUnfinishedException::class.java) { runBlocking { backup(broken).restore() } }
        assertTrue(File(folder, "ready").exists())
        backup().finishRestore(dropOpened = true)
        assertRestored(wanted)
    }

    @Test
    fun aFailedWriteIsNotReportedAsDone() {
        val nowhere = Uri.fromFile(File(root, "missing/backup"))
        assertThrows(IOException::class.java) { runBlocking { backup().write(nowhere, null, today) } }
    }

    @Test
    fun theFingerprintChangesWithTheContentOnly() = runBlocking {
        val first = backup().fingerprint()
        assertEquals(first, backup().fingerprint())
        BudgetRepository(db).delete(db.dao().entries().first().id)
        assertNotEquals(first, backup().fingerprint())
    }
}
