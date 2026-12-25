package eu.clearbudget.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Kind
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Works in a folder of its own, never on the photos of the app. */
@RunWith(AndroidJUnit4::class)
class ReceiptStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "receipt-test")
    private lateinit var db: BudgetDb
    private lateinit var repository: BudgetRepository
    private lateinit var store: ReceiptStore

    @Before fun open() {
        root.deleteRecursively()
        root.mkdirs()
        ReceiptStore.testRoot = root
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        repository = BudgetRepository(db)
        store = ReceiptStore(context, repository)
    }

    @After fun close() {
        db.close()
        ReceiptStore.testRoot = null
        root.deleteRecursively()
    }

    private fun source(name: String) = File(root, name)

    private fun jpeg(width: Int, height: Int, exif: Map<String, String> = emptyMap()): File = source("in.jpg").also { file ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = Color.RED }
        Canvas(bitmap).apply { drawColor(Color.BLUE); drawRect(0f, 0f, width / 2f, height.toFloat(), paint) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply { exif.forEach { (tag, value) -> setAttribute(tag, value) }; saveAttributes() }
    }

    private fun stored() = File(root, "receipts").list().orEmpty().toSet()

    private suspend fun addEntry(receipt: String) = repository.add(
        Entry(
            kind = Kind.EXPENSE, amount = 100, categoryId = repository.categories.first().first().id,
            date = LocalDate.of(2026, 12, 24), receiptFile = receipt, createdAt = 1,
        ),
    )

    private fun put(ageHours: Long, now: Long): String = "${UUID.randomUUID()}.jpg".also {
        store.file(it).apply { parentFile!!.mkdirs(); writeText("x"); setLastModified(now - ageHours * 3_600_000) }
    }

    @Test fun aPhotoIsShrunkAndTurnedUpright() = runBlocking {
        val file = jpeg(4000, 2000, mapOf(ExifInterface.TAG_ORIENTATION to ExifInterface.ORIENTATION_ROTATE_90.toString()))
        val name = store.import(Uri.fromFile(file))
        val result = BitmapFactory.decodeFile(store.file(name).path)
        assertEquals(800 to 1600, result.width to result.height)
        val top = result.getPixel(400, 100)
        val bottom = result.getPixel(400, 1500)
        assertTrue("Top is red", Color.red(top) > 200 && Color.blue(top) < 60)
        assertTrue("Bottom is blue", Color.blue(bottom) > 200 && Color.red(bottom) < 60)
        assertEquals(setOf(name), stored())
    }

    @Test fun placeAndCameraAreRemoved() = runBlocking {
        val tags = mapOf(
            ExifInterface.TAG_GPS_LATITUDE to "52/1,31/1,0/1", ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "13/1,24/1,0/1", ExifInterface.TAG_GPS_LONGITUDE_REF to "E",
            ExifInterface.TAG_MODEL to "Phone",
        )
        val file = jpeg(400, 200, tags)
        assertEquals("Phone", ExifInterface(file.path).getAttribute(ExifInterface.TAG_MODEL))
        val exif = ExifInterface(store.file(store.import(Uri.fromFile(file))).path)
        for (tag in tags.keys) assertNull(tag, exif.getAttribute(tag))
    }

    @Test fun transparentPicturesGetAWhitePage() = runBlocking {
        val file = source("in.png")
        file.outputStream().use { Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pixel = BitmapFactory.decodeFile(store.file(store.import(Uri.fromFile(file))).path).getPixel(25, 25)
        for (part in listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))) assertTrue("$part", abs(part - 255) <= 5)
    }

    @Test fun whatIsNoPictureIsRefused() = runBlocking {
        val file = source("in.txt").apply { writeText("no picture") }
        val error = runCatching { store.import(Uri.fromFile(file)) }.exceptionOrNull()
        assertTrue("$error", error is IOException)
        val gone = runCatching { store.import(Uri.fromFile(source("missing.jpg"))) }.exceptionOrNull()
        assertTrue("$gone", gone is IOException)
        assertEquals(emptySet<String>(), stored())
    }

    @Test fun releaseKeepsWhatAnEntryUses() = runBlocking {
        val name = store.import(Uri.fromFile(jpeg(100, 100)))
        val id = addEntry(name)
        store.release(name)
        assertEquals(setOf(name), stored())
        repository.delete(id)
        store.release(name)
        assertEquals(emptySet<String>(), stored())
        store.release(name)
        store.release(null)
    }

    @Test fun cleanUpKeepsUsedAndFreshPhotos() = runBlocking {
        val now = System.currentTimeMillis()
        val used = put(72, now)
        addEntry(used)
        val fresh = put(1, now)
        put(72, now)
        store.cleanUp(now)
        assertEquals(setOf(used, fresh), stored())
        assertFalse(repository.isReceiptUsed(fresh))
        assertEquals(setOf(used), repository.usedReceipts())
    }
}
