package eu.clearbudget.app.cloud

import eu.clearbudget.app.data.mayBackUp
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthTest {
    private fun textOf(body: HttpBody) = ByteArrayOutputStream().also(body.writeTo).toString("UTF-8")

    private var now = 1_000_000L
    private var answer = HttpResponse(200, """{"access_token":"a","refresh_token":"r","expires_in":3600}""")
    private var sent = ""
    private val config = CloudConfig("kid", "ksecret", "dkey", googleRegistered = true)
    private val oauth = OAuth(config, "eu.test", { sent = "${it.url} ${textOf(it.body!!)}"; answer }, { now })

    @Test
    fun theChallengeIsTheOneOfTheStandard() {
        // RFC 7636, appendix B.
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun eachSignInHasItsOwnState() {
        val first = oauth.begin(CloudService.DROPBOX, null)
        assertNotEquals(first.state, oauth.begin(CloudService.DROPBOX, null).state)
        val page = oauth.pageFor(first)
        assertTrue(page.contains("redirect_uri=eu.test%3A%2F%2Foauth%2Fdropbox"))
        assertTrue(page.contains("state=${first.state}"))
        assertTrue(page.contains("code_challenge=${challengeOf(first.verifier)}"))
        assertFalse(page.contains(first.verifier))
    }

    @Test
    fun codesBecomeTokens() {
        val signIn = oauth.begin(CloudService.DROPBOX, null)
        val tokens = oauth.exchange(signIn, "c o+de")
        assertEquals("a", tokens.access)
        assertEquals("r", tokens.refresh)
        assertEquals(now + 3_540_000, tokens.expiresAt)
        assertTrue(sent.startsWith("https://api.dropboxapi.com/oauth2/token "))
        assertTrue(sent.contains("code=c%20o%2Bde"))
        assertTrue(sent.contains("code_verifier=${signIn.verifier}"))

        oauth.exchange(oauth.begin(CloudService.KOOFR, null), "x")
        assertTrue(sent.startsWith("https://app.koofr.net/oauth2/token "))
        assertTrue(sent.contains("client_secret=ksecret"))
        assertFalse(sent.contains("code_verifier"))
    }

    @Test
    fun aWithdrawnGrantIsToldFromAFailure() {
        answer = HttpResponse(400, """{"error":"invalid_grant"}""")
        assertThrows(SignInNeededException::class.java) { oauth.renew(CloudService.KOOFR, "r") }
        for (other in listOf(HttpResponse(400, "?"), HttpResponse(503), HttpResponse(200, "[]"))) {
            answer = other
            assertThrows(CloudException::class.java) { oauth.renew(CloudService.KOOFR, "r") }
        }
    }

    @Test
    fun aSignInWaitsTenMinutes() {
        val signIn = oauth.begin(CloudService.KOOFR, null)
        now += OAuth.SIGN_IN_MILLIS
        assertTrue(oauth.isFresh(signIn))
        now += 1
        assertFalse(oauth.isFresh(signIn))
        now = signIn.startedAt - 1
        assertFalse(oauth.isFresh(signIn))
    }

    @Test
    fun onlyRegisteredServicesAreOffered() {
        assertEquals(emptyList<CloudService>(), CloudConfig().services)
        assertEquals(CloudService.entries, config.services)
        assertEquals(listOf(CloudService.DROPBOX), CloudConfig(koofrClientId = "x", dropboxAppKey = "y").services)
    }

    @Test
    fun theTransportLeadsNowhereElse() {
        for (url in listOf(
            "https://example.org/", "http://app.koofr.net/", "https://app.koofr.net:444/",
            "https://app.koofr.net@example.org/", "https://app.koofr.net.example.org/",
        )) {
            assertThrows(url, IllegalArgumentException::class.java) { HttpsTransport.send(HttpRequest("GET", url)) }
        }
    }

    @Test
    fun backupsAreFoundByTheirNames() {
        val names = listOf(
            cloudName(LocalDate.of(2026, 12, 23), "00aa", encrypted = true),
            "clearbudget-2026-12-24-ffff.zip",
            "clearbudget-2026-12-24-00aa.zip",
            "clearbudget-2026-12-24.zip",
            "clearbudget-2026-13-40-00aa.zip",
            "clearbudget-2026-12-24-00aa.zip.bak",
            "photo.jpg",
        )
        val found = backupsIn(names.map { CloudFile(it, it) }, "00aa")
        assertEquals(listOf(names[2], names[1], names[0]), found.map { it.file.name })
        assertEquals(listOf(true, false, true), found.map { it.own })
    }

    @Test
    fun googleBackupFollowsTheSwitch() {
        assertTrue(mayBackUp(on = true, apiLevel = 26, transportFlags = 0))
        assertFalse(mayBackUp(on = false, apiLevel = 36, transportFlags = 0))
        // Encrypted on the client, which is still a copy with Google.
        assertFalse(mayBackUp(on = false, apiLevel = 36, transportFlags = 1))
        assertTrue(mayBackUp(on = false, apiLevel = 28, transportFlags = 2))
        assertFalse(mayBackUp(on = false, apiLevel = 27, transportFlags = 2))
    }

    @Test
    fun manyPhotosWaitForWifiAndTheNextDay() {
        val hour = 60 * 60_000L
        val small = CloudLink(CloudService.KOOFR, savedAt = 1_000 * hour, savedBytes = 100_000)
        assertEquals(CloudSchedule(60_000, onlyWifi = false), scheduleFor(small, 1_001 * hour))
        val big = small.copy(savedBytes = 50_000_000)
        assertEquals(CloudSchedule(23 * hour, onlyWifi = true), scheduleFor(big, 1_001 * hour))
        assertEquals(CloudSchedule(60_000, onlyWifi = true), scheduleFor(big, 1_030 * hour))
        // The clock was set back.
        assertEquals(CloudSchedule(24 * hour, onlyWifi = true), scheduleFor(big, 0))
    }
}
