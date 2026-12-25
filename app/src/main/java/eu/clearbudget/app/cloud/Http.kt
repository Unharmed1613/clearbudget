package eu.clearbudget.app.cloud

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** What goes out, written as a stream: a Backup with photos is too big for the memory. */
class HttpBody(val length: Long, val writeTo: (OutputStream) -> Unit) {
    constructor(bytes: ByteArray) : this(bytes.size.toLong(), { it.write(bytes) })
    constructor(text: String) : this(text.toByteArray())

    /** [length] bytes of [file] from [offset] on. Fails if the file is shorter. */
    constructor(file: File, offset: Long = 0, length: Long = file.length()) : this(length, { out ->
        file.inputStream().use { input ->
            input.channel.position(offset)
            val buffer = ByteArray(64 * 1024)
            var left = length
            while (left > 0) {
                val count = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (count < 0) throw IOException("The file became shorter")
                out.write(buffer, 0, count)
                left -= count
            }
        }
    })

    fun between(before: String, after: String): HttpBody {
        val first = before.toByteArray()
        val last = after.toByteArray()
        return HttpBody(first.size + length + last.size) { out ->
            out.write(first)
            writeTo(out)
            out.write(last)
        }
    }
}

class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: HttpBody? = null,
    /** Takes the content of a good answer instead of [HttpResponse.text]. */
    val into: File? = null,
)

class HttpResponse(val status: Int, val text: String = "", val location: String? = null) {
    val ok get() = status in 200..299
}

/** Blocks until the answer is there; throws [IOException] when there is none. */
fun interface Transport {
    fun send(request: HttpRequest): HttpResponse
}

/** The only way of this app to the internet. It leads to the three cloud services and nowhere else. */
object HttpsTransport : Transport {
    private val HOSTS = setOf("app.koofr.net", "api.dropboxapi.com", "content.dropboxapi.com", "www.googleapis.com")
    private const val MAX_TEXT = 8 * 1024 * 1024

    override fun send(request: HttpRequest): HttpResponse {
        val url = URL(request.url)
        require(url.protocol == "https" && url.host in HOSTS && url.port == -1 && url.userInfo == null) {
            "Not a cloud service: ${url.host}"
        }
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.useCaches = false
            connection.requestMethod = request.method
            request.headers.forEach(connection::setRequestProperty)
            request.body?.let { body ->
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.length)
                connection.outputStream.use(body.writeTo)
            }
            val status = connection.responseCode
            val location = connection.getHeaderField("Location")
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            if (status in 200..299 && request.into != null) {
                val expected = connection.contentLengthLong
                val size = request.into.outputStream().use { out -> stream.use { it.copyTo(out) } }
                if (expected >= 0 && size != expected) throw IOException("The answer was cut")
                return HttpResponse(status, location = location)
            }
            val text = ByteArrayOutputStream()
            stream?.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    text.write(buffer, 0, count)
                    if (text.size() > MAX_TEXT) throw IOException("The answer is too long")
                }
            }
            return HttpResponse(status, text.toString("UTF-8"), location)
        } finally {
            connection.disconnect()
        }
    }
}

internal fun formOf(vararg fields: Pair<String, String>): String =
    fields.joinToString("&") { (name, value) -> "${encoded(name)}=${encoded(value)}" }

/** Also right within a path, where a plus would stay a plus. */
internal fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
