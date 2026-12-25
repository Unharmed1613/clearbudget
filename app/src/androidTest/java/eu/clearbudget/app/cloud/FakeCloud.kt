package eu.clearbudget.app.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Enough of Dropbox to keep files in, without a network. */
class FakeDropbox : Transport {
    val files = sortedMapOf<String, ByteArray>()
    var offline = false
    var signedOut = false
    var uploads = 0

    /** Runs while an upload is under way. */
    var onUpload = {}

    override fun send(request: HttpRequest): HttpResponse {
        if (offline) throw IOException("No network")
        val path = Uri.parse(request.url).path
        if (signedOut) return HttpResponse(if (path == "/oauth2/token") 400 else 401, """{"error":"invalid_grant"}""")
        val body = ByteArrayOutputStream().also { out -> request.body?.writeTo?.invoke(out) }.toByteArray()
        val name = jsonOf(request.headers["Dropbox-API-Arg"] ?: body.decodeToString()).text("path").orEmpty().removePrefix("/")
        return when (path) {
            "/oauth2/token" -> HttpResponse(200, """{"access_token":"a","refresh_token":"r","expires_in":14400}""")
            "/2/files/upload" -> {
                uploads++
                onUpload()
                files[name] = body
                HttpResponse(200, "{}")
            }
            "/2/files/download" -> files[name]?.let { request.into!!.writeBytes(it); HttpResponse(200) } ?: HttpResponse(409, "{}")
            "/2/files/delete_v2" -> HttpResponse(200, "{}").also { files.remove(name) }
            "/2/files/list_folder" -> HttpResponse(
                200,
                buildJsonObject {
                    put("entries", buildJsonArray { files.keys.forEach { add(buildJsonObject { put(".tag", "file"); put("name", it) }) } })
                    put("has_more", JsonPrimitive(false))
                }.toString(),
            )
            else -> HttpResponse(404, "{}")
        }
    }
}

object NoGoogle : GoogleAccess {
    override fun available() = false
    override suspend fun authorize() = throw CloudException("None")
    override fun grantFrom(answer: Intent?): GoogleGrant? = null
    override fun forAccount(account: String) = Access { throw CloudException("None") }
}

/** A [cloud] that knows only [dropbox] and backs up the database of [BudgetDb.shared]. */
class FakeCloud(private val context: Context) : AutoCloseable {
    val dropbox = FakeDropbox()
    val folder = File(context.cacheDir, "fake-cloud-${UUID.randomUUID()}").apply { mkdirs() }
    val linkFile = File(folder, "link")
    var now: ZonedDateTime = ZonedDateTime.parse("2026-12-24T12:00:00+01:00")
    var scheduled = 0
    var metered = false
    private val config = CloudConfig(dropboxAppKey = "key")
    val cloud = CloudBackup(
        config, LinkStore(linkFile, KeystoreSealer), OAuth(config, "eu.test", dropbox) { now.toInstant().toEpochMilli() },
        NoGoogle, dropbox, { "00aa" }, { backupOf(context) }, { BudgetRepository(BudgetDb.shared(context)).hasAmounts.first() },
        folder, { now }, schedule = { scheduled++ }, cancelScheduled = { scheduled = 0 }, isMetered = { metered },
    )

    suspend fun beginSignIn(password: String? = null): String =
        URLDecoder.decode(cloud.signInPage(CloudService.DROPBOX, password).substringAfter("&state=").substringBefore("&"), "UTF-8")

    suspend fun connect(password: String? = null) =
        cloud.finishSignIn(Uri.parse("eu.test://oauth/dropbox?code=c&state=${beginSignIn(password)}"))

    override fun close() { folder.deleteRecursively() }
}
