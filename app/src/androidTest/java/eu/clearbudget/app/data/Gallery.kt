package eu.clearbudget.app.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

/** Looks at the folder the tests use in the gallery, never at the one of the app. */
class Gallery(private val context: Context) {
    private val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    /** Every copy with its address, by name. */
    fun copies(): List<Pair<String, Uri>> {
        val found = mutableListOf<Pair<String, Uri>>()
        context.contentResolver.query(
            images, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME), "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("%Pictures/clearbudget-test/%"), null,
        )!!.use { while (it.moveToNext()) found += it.getString(1) to Uri.withAppendedPath(images, it.getString(0)) }
        return found.sortedBy { it.first }
    }

    fun names() = copies().map { it.first }

    fun bytes(uri: Uri) = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    fun clear() = copies().forEach { context.contentResolver.delete(it.second, null, null) }
}
