package eu.clearbudget.app.data

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.ui.writeTillSlip
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Works in Pictures/clearbudget-test and leaves nothing there. */
@RunWith(AndroidJUnit4::class)
class GalleryCopiesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "gallery-test")
    private val gallery = Gallery(context)
    private val settings = Settings(context)
    private var before = false
    private lateinit var db: BudgetDb
    private lateinit var repository: BudgetRepository
    private lateinit var store: ReceiptStore

    @Before fun open() = runBlocking {
        root.deleteRecursively()
        root.mkdirs()
        ReceiptStore.testRoot = root
        gallery.clear()
        before = settings.receiptsInGallery.first()
        settings.setReceiptsInGallery(false)
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        repository = BudgetRepository(db)
        store = ReceiptStore(context, repository)
    }

    @After fun close() = runBlocking {
        settings.setReceiptsInGallery(before)
        gallery.clear()
        db.close()
        ReceiptStore.testRoot = null
        root.deleteRecursively()
        Unit
    }

    private suspend fun photo(): String {
        val source = File(root, "in.jpg").apply { outputStream().use(::writeTillSlip) }
        return store.import(Uri.fromFile(source))
    }

    private suspend fun addEntry(receipt: String) = repository.add(
        Entry(
            kind = Kind.EXPENSE, amount = 100, categoryId = repository.categories.first().first().id,
            date = LocalDate.of(2026, 12, 25), receiptFile = receipt, createdAt = 1,
        ),
    )

    @Test fun switchingOnCopiesWhatEntriesUse() = runBlocking {
        val used = listOf(photo(), photo()).sorted().onEach { addEntry(it) }
        val unused = photo()
        val originals = (used + unused).associateWith { store.file(it).readBytes() }
        store.showInGallery(true)
        assertTrue(settings.receiptsInGallery.first())
        assertEquals(used, gallery.names())
        for ((name, uri) in gallery.copies()) assertArrayEquals(originals[name], gallery.bytes(uri))
        for ((name, bytes) in originals) assertArrayEquals(bytes, store.file(name).readBytes())
    }

    @Test fun switchingOnAgainCopiesNothingTwice() = runBlocking {
        val name = photo().also { addEntry(it) }
        store.showInGallery(true)
        store.showInGallery(true)
        assertEquals(listOf(name), gallery.names())
    }

    @Test fun switchingOffRemovesTheCopies() = runBlocking {
        val name = photo().also { addEntry(it) }
        store.showInGallery(true)
        assertEquals(1, gallery.copies().size)
        store.showInGallery(false)
        assertFalse(settings.receiptsInGallery.first())
        assertEquals(emptyList<String>(), gallery.names())
        assertTrue(store.file(name).exists())
    }

    @Test fun aNewPhotoIsCopiedOnce() = runBlocking {
        store.showInGallery(true)
        val name = photo().also { addEntry(it) }
        store.stored(name).join()
        store.stored(name).join()
        store.stored(null).join()
        assertEquals(listOf(name), gallery.names())
    }

    @Test fun nothingIsCopiedWhileItIsOff() = runBlocking {
        store.showInGallery(true)
        store.showInGallery(false)
        val name = photo().also { addEntry(it) }
        store.stored(name).join()
        assertEquals(emptyList<String>(), gallery.names())
    }

    /** "Undo" can be faster than the copy. */
    @Test fun aPhotoWithoutItsEntryIsNotCopied() = runBlocking {
        store.showInGallery(true)
        val used = photo().also { addEntry(it) }
        store.stored(photo()).join()
        store.stored(used).join()
        assertEquals(listOf(used), gallery.names())
    }

    @Test fun releaseTakesTheCopyAlong() = runBlocking {
        val name = photo()
        val id = addEntry(name)
        store.showInGallery(true)
        assertEquals(listOf(name), gallery.names())
        store.release(name)
        assertEquals(listOf(name), gallery.names())
        repository.delete(id)
        store.release(name)
        assertEquals(emptyList<String>(), gallery.names())
    }

    /** The app ended before "Undo" of a deleted Entry ran out. */
    @Test fun cleanUpTakesTheCopyAlong() = runBlocking {
        val name = photo()
        val id = addEntry(name)
        store.showInGallery(true)
        assertEquals(listOf(name), gallery.names())
        repository.delete(id)
        store.cleanUp(System.currentTimeMillis() + 48 * 3_600_000L)
        assertEquals(emptyList<String>(), gallery.names())
        assertFalse(store.file(name).exists())
    }

    @Test fun aCopyDeletedByHandDoesNotMatter() = runBlocking {
        val name = photo()
        val id = addEntry(name)
        store.showInGallery(true)
        assertEquals(1, gallery.copies().size)
        gallery.clear()
        repository.delete(id)
        store.release(name)
        assertFalse(store.file(name).exists())
    }

    /** After the restore of a Google backup Entries name photos that are not on the phone. */
    @Test fun aMissingPhotoDoesNotStopTheOthers() = runBlocking {
        addEntry("00000000-0000-0000-0000-000000000000.jpg")
        val name = photo().also { addEntry(it) }
        store.showInGallery(true)
        assertEquals(listOf(name), gallery.names())
    }

    /** The gallery does not answer, for example because the storage is not mounted. */
    private inner class ClosedGallery : GalleryCopies(context, "clearbudget-test") {
        override fun names(): Set<String> = throw IOException("closed")
        override fun remove(names: Set<String>): Unit = throw IOException("closed")
    }

    @Test fun aPhotoStaysForTheNextCleanUpWhileItsCopyCannotGo() = runBlocking {
        val name = photo()
        val id = addEntry(name)
        store.showInGallery(true)
        repository.delete(id)
        ReceiptStore(context, repository, ClosedGallery()).release(name)
        assertTrue(store.file(name).exists())
        assertEquals(listOf(name), gallery.names())
        store.cleanUp(System.currentTimeMillis() + 48 * 3_600_000L)
        assertFalse(store.file(name).exists())
        assertEquals(emptyList<String>(), gallery.names())
    }

    @Test fun withTheSwitchOffPhotosGoWithoutTheGallery() = runBlocking {
        val name = photo()
        ReceiptStore(context, repository, ClosedGallery()).release(name)
        assertFalse(store.file(name).exists())
    }

    @Test fun switchingOffThatFailsLeavesTheSwitchOn() = runBlocking {
        val name = photo().also { addEntry(it) }
        store.showInGallery(true)
        val error = runCatching { ReceiptStore(context, repository, ClosedGallery()).showInGallery(false) }.exceptionOrNull()
        assertTrue("$error", error is IOException)
        assertTrue(settings.receiptsInGallery.first())
        assertFalse(ReceiptStore.copying.value)
        assertEquals(listOf(name), gallery.names())
    }

    @Test fun undoTakesOnlyTheCopy() = runBlocking {
        val name = photo()
        val id = addEntry(name)
        store.showInGallery(true)
        store.undone(name).join()
        assertEquals(listOf(name), gallery.names())
        repository.delete(id)
        store.undone(name).join()
        assertEquals(emptyList<String>(), gallery.names())
        assertTrue(store.file(name).exists())
    }

    /** Neither Google's backup nor moving to a new phone switches it on there. */
    @Test fun theSwitchStaysOnThisPhone() = runBlocking {
        settings.setReceiptsInGallery(true)
        assertTrue(File(context.noBackupFilesDir, "phone.preferences_pb").exists())
    }

    @Test fun otherPicturesInTheFolderStay() = runBlocking {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "holiday.jpg")
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/clearbudget-test/")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use(::writeTillSlip)
        val name = photo().also { addEntry(it) }
        store.showInGallery(true)
        assertEquals(listOf(name, "holiday.jpg").sorted(), gallery.names())
        store.showInGallery(false)
        assertEquals(listOf("holiday.jpg"), gallery.names())
    }
}
