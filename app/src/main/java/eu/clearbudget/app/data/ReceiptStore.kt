package eu.clearbudget.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import androidx.annotation.VisibleForTesting
import eu.clearbudget.app.core.PixelSize
import eu.clearbudget.app.core.receiptSize
import eu.clearbudget.app.core.sampleSize
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The photos of Entries, in the private storage of the app (ADR 0004). An Entry only knows the file name.
 * A photo is stored as soon as it is chosen, so one that ends up in no Entry has to be [release]d or is
 * found by [cleanUp].
 */
class ReceiptStore(private val context: Context, private val repository: BudgetRepository) {
    private val folder get() = File(testRoot ?: context.filesDir, "receipts")

    fun file(name: String) = File(folder, name)

    /**
     * Shrinks the picture behind [uri] into a new file and returns its name. Place, camera and all other
     * metadata are left behind. Throws [IOException] if it is no readable picture.
     */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val copy = File.createTempFile("import", ".tmp", context.cacheDir)
        val name = "${UUID.randomUUID()}.jpg"
        val unfinished = file("$name.tmp")
        try {
            // Copied first: a picture from a cloud is then fetched only once.
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing behind the address")
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
            val picture = read(copy)
            unfinished.outputStream().use {
                if (!picture.compress(Bitmap.CompressFormat.JPEG, 80, it)) throw IOException("The photo could not be written")
            }
            picture.recycle()
            if (!unfinished.renameTo(file(name))) throw IOException("The photo could not be stored")
            name
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: OutOfMemoryError) {
            throw IOException(e)
        } finally {
            copy.delete()
            unfinished.delete()
        }
    }

    /** The picture upright, on white and in the size to store. */
    private fun read(source: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a picture")
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(PixelSize(bounds.outWidth, bounds.outHeight)) }
        val raw = BitmapFactory.decodeFile(source.path, options) ?: throw IOException("Not a readable picture")
        val size = receiptSize(PixelSize(bounds.outWidth, bounds.outHeight))
        val orientation = runCatching {
            ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val turn = Matrix().apply {
            setRectToRect(
                RectF(0f, 0f, raw.width.toFloat(), raw.height.toFloat()),
                RectF(0f, 0f, size.width.toFloat(), size.height.toFloat()), Matrix.ScaleToFit.FILL,
            )
            postConcat(upright(orientation))
        }
        // Turning moves the picture out of the origin; this moves it back.
        val area = RectF(0f, 0f, raw.width.toFloat(), raw.height.toFloat()).also { turn.mapRect(it) }
        turn.postTranslate(-area.left, -area.top)
        val sideways = orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270
        val result = Bitmap.createBitmap(if (sideways) size.height else size.width, if (sideways) size.width else size.height, Bitmap.Config.ARGB_8888)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(raw, turn, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        raw.recycle()
        return result
    }

    private fun upright(orientation: Int) = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }

    /** Deletes the photo unless an Entry uses it. Null and a missing file are fine. */
    suspend fun release(name: String?) {
        if (name == null || repository.isReceiptUsed(name)) return
        withContext(Dispatchers.IO) { file(name).delete() }
    }

    /**
     * Deletes photos no Entry uses and forgotten files of the camera, both only if older than a day at [now]:
     * a form that Android brings back after a while still finds its photo.
     */
    suspend fun cleanUp(now: Long) = withContext(Dispatchers.IO) {
        val limit = now - 24 * 60 * 60 * 1000L
        CameraFiles(context).deleteOlderThan(limit)
        for (file in folder.listFiles().orEmpty()) if (file.lastModified() < limit) {
            // An interrupted import leaves a .tmp file, which no Entry uses either.
            if (!repository.isReceiptUsed(file.name)) file.delete()
        }
    }

    companion object {
        /** Tests put a folder of their own here, so they never touch the stored photos. */
        @VisibleForTesting
        @Volatile internal var testRoot: File? = null
    }
}
