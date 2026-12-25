package eu.clearbudget.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** Files the camera app writes photos into, each only until its photo is read; see res/xml/file_paths.xml. */
class CameraFiles(private val context: Context) {
    private val folder get() = File(context.cacheDir, "camera")

    /** A new empty file; null if there is no space for one. */
    fun create(): File? = try {
        folder.mkdirs()
        File.createTempFile("photo", ".jpg", folder)
    } catch (_: IOException) {
        null
    }

    /** The address under which another app can write into [file]. */
    fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.camera", file)

    /** Deletes files last written before [time]. */
    fun deleteOlderThan(time: Long) {
        folder.listFiles()?.forEach { if (it.lastModified() < time) it.delete() }
    }
}
