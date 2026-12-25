package eu.clearbudget.app.cloud

import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** [key] is what the service finds the file by. */
data class CloudFile(val key: String, val name: String)

/** The folder of the app at one service. Everything throws [java.io.IOException] when it fails. */
interface CloudFiles {
    suspend fun list(): List<CloudFile>

    /** Writes the content into [target]. */
    suspend fun read(file: CloudFile, target: File)

    /** Replaces the file of this name, or leaves it as it was when that fails. */
    suspend fun write(name: String, content: File)

    /** A file that is gone already is fine. */
    suspend fun delete(file: CloudFile)
}

fun cloudFiles(service: CloudService, access: Access, transport: Transport): CloudFiles {
    val calls = Calls(access, transport)
    return when (service) {
        CloudService.KOOFR -> KoofrFiles(calls)
        CloudService.GOOGLE_DRIVE -> DriveFiles(calls)
        CloudService.DROPBOX -> DropboxFiles(calls)
    }
}

class Calls(private val access: Access, private val transport: Transport) {
    /** Any answer but "not signed in"; a refused token is renewed once. */
    suspend fun ask(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: HttpBody? = null,
        into: File? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val token = access.token(null)
        val first = send(token, method, url, headers, body, into)
        if (first.status != 401) return@withContext first
        val second = send(access.token(token), method, url, headers, body, into)
        if (second.status == 401) throw SignInNeededException()
        second
    }

    private fun send(token: String, method: String, url: String, headers: Map<String, String>, body: HttpBody?, into: File?) =
        transport.send(HttpRequest(method, url, headers + ("Authorization" to "Bearer $token"), body, into))
}

private fun HttpResponse.orFail(): HttpResponse =
    if (ok) this else throw CloudException("Status $status")

private val JSON = mapOf("Content-Type" to "application/json")

private fun JsonElement?.items(name: String): List<JsonObject> =
    ((this as? JsonObject)?.get(name) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

/** In a visible folder at the top, as Koofr has none for apps. */
private class KoofrFiles(private val calls: Calls) : CloudFiles {
    private var mount: String? = null

    /** The person's own storage, not a connected one. */
    private suspend fun mount(): String = mount ?: run {
        val places = jsonOf(calls.ask("GET", "$API/places").orFail().text).items("places")
        val id = places.firstOrNull { (it["isPrimary"] as? JsonPrimitive)?.booleanOrNull == true }.text("id")
        encoded(id ?: throw CloudException("No storage")).also { mount = it }
    }

    private suspend fun files(operation: String) = "$API/mounts/${mount()}/files/$operation"

    private suspend fun content(operation: String) = "$CONTENT/mounts/${mount()}/files/$operation"

    override suspend fun list(): List<CloudFile> {
        val answer = calls.ask("GET", files("list") + "?" + formOf("path" to FOLDER))
        if (answer.status == 404) return emptyList()
        return jsonOf(answer.orFail().text).items("files")
            .filter { it.text("type") != "dir" }
            .mapNotNull { it.text("name") }
            .map { CloudFile("$FOLDER/$it", it) }
    }

    override suspend fun read(file: CloudFile, target: File) {
        calls.ask("GET", content("get/${encoded(file.name)}") + "?" + formOf("path" to file.key), into = target).orFail()
    }

    override suspend fun write(name: String, content: File) {
        val url = content("put") + "?" +
            formOf("path" to FOLDER, "filename" to name, "autorename" to "false", "overwrite" to "true")
        val boundary = "clearbudget-${UUID.randomUUID()}"
        val headers = mapOf("Content-Type" to "multipart/form-data; boundary=$boundary")
        val body = HttpBody(content).between(
            "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n",
            "\r\n--$boundary--\r\n",
        )
        val answer = calls.ask("POST", url, headers, body)
        if (answer.status != 404) {
            answer.orFail()
            return
        }
        // The first file: the folder is missing.
        val folder = HttpBody(buildJsonObject { put("name", FOLDER.removePrefix("/")) }.toString())
        val made = calls.ask("POST", files("folder") + "?" + formOf("path" to "/"), JSON, folder)
        if (made.status != 409) made.orFail()
        calls.ask("POST", url, headers, body).orFail()
    }

    override suspend fun delete(file: CloudFile) {
        val answer = calls.ask("DELETE", files("remove") + "?" + formOf("path" to file.key))
        if (answer.status != 404) answer.orFail()
    }

    private companion object {
        const val API = "https://app.koofr.net/api/v2.1"
        const val CONTENT = "https://app.koofr.net/content/api/v2.1"
        const val FOLDER = "/clearbudget"
    }
}

/** In the folder Dropbox gives the app, Apps/clearbudget; the app sees nothing else. */
private class DropboxFiles(private val calls: Calls) : CloudFiles {
    override suspend fun list(): List<CloudFile> {
        val found = mutableListOf<CloudFile>()
        var answer = jsonOf(calls.ask("POST", "$API/files/list_folder", JSON, HttpBody("""{"path":""}""")).orFail().text)
        while (true) {
            answer.items("entries").filter { it.text(".tag") == "file" }.mapNotNullTo(found) { entry ->
                entry.text("name")?.let { CloudFile("/$it", it) }
            }
            if ((answer?.get("has_more") as? JsonPrimitive)?.booleanOrNull != true) return found
            val cursor = HttpBody(buildJsonObject { put("cursor", answer.text("cursor")) }.toString())
            answer = jsonOf(calls.ask("POST", "$API/files/list_folder/continue", JSON, cursor).orFail().text)
        }
    }

    override suspend fun read(file: CloudFile, target: File) {
        val argument = buildJsonObject { put("path", file.key) }.toString()
        // Without a type Android calls it a form, which Dropbox refuses.
        val headers = mapOf("Dropbox-API-Arg" to argument, "Content-Type" to "application/octet-stream")
        calls.ask("POST", "$CONTENT/files/download", headers, into = target).orFail()
    }

    override suspend fun write(name: String, content: File) {
        val place = buildJsonObject {
            put("path", "/$name")
            put("mode", "overwrite")
            put("mute", true)
        }
        val size = content.length()
        if (size <= CHUNK) {
            upload("upload", place, HttpBody(content))
            return
        }
        // One request may only carry 150 MB. The file appears with the last one.
        val session = jsonOf(upload("upload_session/start", buildJsonObject { }, HttpBody(content, 0, CHUNK)).text)
            .text("session_id") ?: throw CloudException("No session")
        var sent = CHUNK
        fun cursor() = buildJsonObject { put("session_id", session); put("offset", sent) }
        while (size - sent > CHUNK) {
            upload("upload_session/append_v2", buildJsonObject { put("cursor", cursor()) }, HttpBody(content, sent, CHUNK))
            sent += CHUNK
        }
        val last = buildJsonObject { put("cursor", cursor()); put("commit", place) }
        upload("upload_session/finish", last, HttpBody(content, sent, size - sent))
    }

    private suspend fun upload(operation: String, argument: JsonObject, body: HttpBody): HttpResponse {
        val headers = mapOf("Dropbox-API-Arg" to argument.toString(), "Content-Type" to "application/octet-stream")
        return calls.ask("POST", "$CONTENT/files/$operation", headers, body).orFail()
    }

    override suspend fun delete(file: CloudFile) {
        val argument = HttpBody(buildJsonObject { put("path", file.key) }.toString())
        val answer = calls.ask("POST", "$API/files/delete_v2", JSON, argument)
        val gone = answer.status == 409 &&
            jsonOf(answer.text).text("error_summary").orEmpty().startsWith("path_lookup/not_found")
        if (!gone) answer.orFail()
    }

    private companion object {
        const val API = "https://api.dropboxapi.com/2"
        const val CONTENT = "https://content.dropboxapi.com/2"
        const val CHUNK = 100L * 1024 * 1024
    }
}

/** In the hidden folder of the app; it sees no other file in the person's Drive. */
private class DriveFiles(private val calls: Calls) : CloudFiles {
    override suspend fun list(): List<CloudFile> {
        val found = mutableListOf<CloudFile>()
        var page: String? = null
        do {
            val query = formOf(
                "spaces" to "appDataFolder",
                "pageSize" to "1000",
                "fields" to "nextPageToken,files(id,name)",
            ) + page?.let { "&" + formOf("pageToken" to it) }.orEmpty()
            val answer = jsonOf(calls.ask("GET", "$API/files?$query").orFail().text)
            answer.items("files").mapNotNullTo(found) { file ->
                file.text("id")?.let { id -> file.text("name")?.let { CloudFile(id, it) } }
            }
            page = answer.text("nextPageToken")
        } while (page != null)
        return found
    }

    override suspend fun read(file: CloudFile, target: File) {
        calls.ask("GET", "$API/files/${encoded(file.key)}?alt=media", into = target).orFail()
    }

    override suspend fun write(name: String, content: File) {
        // Drive allows many files of one name, so an existing one has to be found first.
        val existing = list().firstOrNull { it.name == name }
        val about = buildJsonObject {
            put("name", name)
            if (existing == null) put("parents", buildJsonArray { add(JsonPrimitive("appDataFolder")) })
        }
        // "Resumable" is the only way for more than 5 MB: first an address, then the content.
        val opened = calls.ask(
            if (existing == null) "POST" else "PATCH",
            UPLOAD + existing?.let { "/${encoded(it.key)}" }.orEmpty() + "?uploadType=resumable",
            JSON, HttpBody(about.toString()),
        ).orFail()
        val address = opened.location ?: throw CloudException("No address to upload to")
        calls.ask("PUT", address, mapOf("Content-Type" to "application/octet-stream"), HttpBody(content)).orFail()
    }

    override suspend fun delete(file: CloudFile) {
        val answer = calls.ask("DELETE", "$API/files/${encoded(file.key)}")
        if (answer.status != 404) answer.orFail()
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    }
}
