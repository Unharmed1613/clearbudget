package eu.clearbudget.app.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import eu.clearbudget.app.core.isReceiptName
import java.io.File
import java.io.IOException

/**
 * Copies of Receipts in Pictures/[folderName], where the gallery finds them; the original always stays in the
 * private storage (ADR 0004). Up to Android 9 this needs the storage permission. Not safe for several threads.
 */
open class GalleryCopies(private val context: Context, private val folderName: String) {
    private val resolver = context.contentResolver

    /** The names of the Receipts that have a copy. */
    open fun names(): Set<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) find().mapTo(mutableSetOf()) { it.first }
        else {
            checkPermission()
            val files = folder.listFiles().orEmpty()
            // Left over from a copy that was cut off.
            files.filter { it.name.endsWith(UNFINISHED) && isReceiptName(it.name.removeSuffix(UNFINISHED)) }.forEach { it.delete() }
            files.map { it.name }.filterTo(mutableSetOf(), ::isReceiptName)
        }

    /** Only for a file that has no copy yet. */
    fun add(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) insert(file) else {
            checkPermission()
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder in the gallery")
            val copy = File(folder, file.name)
            val unfinished = File(folder, file.name + UNFINISHED)
            try {
                file.copyTo(unfinished, overwrite = true)
                if (!unfinished.renameTo(copy)) throw IOException("The copy could not be stored")
            } finally {
                unfinished.delete()
            }
            MediaScannerConnection.scanFile(context, arrayOf(copy.path), null, null)
        }
    }

    /** Does nothing for a name without a copy. */
    open fun remove(names: Set<String>) {
        if (names.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for ((name, uri) in find()) if (name in names) resolver.delete(uri, null, null)
        } else {
            checkPermission()
            for (name in names.filter(::isReceiptName)) {
                val copy = File(folder, name)
                if (copy.exists() && !copy.delete()) throw IOException("A copy could not be deleted")
                @Suppress("DEPRECATION")
                resolver.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(copy.path))
            }
        }
    }

    /** Without it the folder of Android 9 and older looks empty, as if there were no copies. */
    private fun checkPermission() {
        if (!isAllowed(context)) throw IOException("No storage permission")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun insert(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            // Other apps see it once it is complete.
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(images, values) ?: throw IOException("No place in the gallery")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("No place in the gallery")).use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /** Without a permission Android only shows what this app put there. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun find(): List<Pair<String, Uri>> {
        val found = mutableListOf<Pair<String, Uri>>()
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME)
        (resolver.query(images, columns, "${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(path), null) ?: throw IOException("No gallery")).use {
            while (it.moveToNext()) {
                // Next to a file of the same name Android writes "<UUID> (1).jpg".
                val name = "${it.getString(1).take(UUID_LENGTH)}.jpg"
                if (isReceiptName(name)) found += name to ContentUris.withAppendedId(images, it.getLong(0))
            }
        }
        return found
    }

    private val path = "${Environment.DIRECTORY_PICTURES}/$folderName/"

    @get:RequiresApi(Build.VERSION_CODES.Q)
    private val images get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    @Suppress("DEPRECATION")
    private val folder get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), folderName)

    companion object {
        /** Whether the app may write there; from Android 10 on always. */
        fun isAllowed(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

        private const val UUID_LENGTH = 36
        private const val UNFINISHED = ".tmp"
    }
}
