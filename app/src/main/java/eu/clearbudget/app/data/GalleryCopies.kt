package eu.clearbudget.app.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import eu.clearbudget.app.core.isReceiptName
import java.io.File
import java.io.IOException

/**
 * Copies of Receipts in Pictures/[folderName], where the gallery finds them; the original always stays in the
 * private storage (ADR 0004). Not safe for several threads.
 */
open class GalleryCopies(context: Context, private val folderName: String) {
    private val resolver = context.contentResolver

    /** The names of the Receipts that have a copy. */
    open fun names(): Set<String> = find().mapTo(mutableSetOf()) { it.first }

    /** Does nothing for a name without a copy. */
    open fun remove(names: Set<String>) {
        if (names.isEmpty()) return
        for ((name, uri) in find()) if (name in names) resolver.delete(uri, null, null)
    }

    /** Only for a file that has no copy yet. */
    fun add(file: File) {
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

    private val images get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private companion object {
        const val UUID_LENGTH = 36
    }
}
