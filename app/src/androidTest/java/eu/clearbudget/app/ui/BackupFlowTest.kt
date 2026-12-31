package eu.clearbudget.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.data.GoogleBackup
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupFlowTest : AppTest() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file get() = File(cloud.folder, "by-hand")
    private var dialogs = 0

    @Before
    fun start() = start(firstKey = "1")

    private fun start(firstKey: String) = show(
        firstKey = firstKey,
        override = germanPhone,
        results = FakeResults { contract, _ ->
            dialogs++
            check(contract is ActivityResultContracts.CreateDocument || contract is ActivityResultContracts.OpenDocument)
            Uri.fromFile(file)
        },
    )

    private fun entries() = runBlocking { repository.entries.first() }

    private fun openSettings() = openMenu("Einstellungen")

    private fun enterPasswords(first: String, second: String) {
        waitFor("Passwort wiederholen")
        listOf(first, second).forEachIndexed { i, text -> rule.onAllNodes(hasSetTextAction())[i].performTextInput(text) }
        rule.waitForIdle()
    }

    @Test
    fun backUpDeleteRestore() {
        add("12,50", "Lebensmittel")
        openSettings()
        tap("Sichern")
        enterPasswords("test-passwort", "test-passwort")
        tap("Weiter")
        waitFor("Sicherung gespeichert und geprüft: 1 Buchung, 0 Fotos")
        assertEquals("CLRBUDG1", file.readBytes().copyOf(8).decodeToString())
        runBlocking { repository.delete(entries().single().id) }
        tap("Wiederherstellen")
        waitFor("Passwort")
        enterText("falsches-passwort")
        tap("Weiter")
        waitFor("Passwort falsch oder Datei beschädigt")
        enterText("test-passwort")
        tap("Weiter")
        waitFor("Alles ersetzen?")
        assertTrue(entries().isEmpty())
        tapLast("Wiederherstellen")
        waitFor("1 Buchung und 0 Fotos wiederhergestellt")
        assertEquals(1_250L, entries().single().amount)
    }

    @Test
    fun shortAndDifferentPasswordsAreRefused() {
        openSettings()
        tap("Sichern")
        enterPasswords("kurz", "kurz")
        tap("Weiter")
        waitFor("Mindestens 8 Zeichen")
        // TalkBack would only say "invalid input" otherwise.
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Mindestens 8 Zeichen")).assertExists()
        enterPasswords("lang-genug", "anders-genug")
        tap("Weiter")
        waitFor("Die Passwörter sind verschieden")
        assertEquals(0, dialogs)
    }

    @Test
    fun withoutAPasswordAndCancelled() {
        add("12,50", "Lebensmittel")
        openSettings()
        tap("Sichern")
        tap("Mit Passwort verschlüsseln")
        waitFor("Wer die Datei hat, kann deine Buchungen lesen.")
        tap("Weiter")
        waitFor("Sicherung gespeichert und geprüft: 1 Buchung, 0 Fotos")
        assertEquals("PK", file.readBytes().copyOf(2).decodeToString())
        runBlocking { repository.delete(entries().single().id) }
        tap("Wiederherstellen")
        waitFor("Alles ersetzen?")
        tap("Abbrechen")
        waitGone("Alles ersetzen?")
        assertTrue(entries().isEmpty())
    }

    @Test
    fun turningThePhoneAtTheQuestionLosesNothing() {
        add("12,50", "Lebensmittel")
        openSettings()
        tap("Sichern")
        tap("Mit Passwort verschlüsseln")
        tap("Weiter")
        waitFor("Sicherung gespeichert und geprüft: 1 Buchung, 0 Fotos")
        runBlocking { repository.delete(entries().single().id) }
        tap("Wiederherstellen")
        waitFor("Alles ersetzen?")
        rule.activityRule.scenario.recreate()
        // The settings are still open, and so is the question.
        start(firstKey = "Alles ersetzen?")
        tapLast("Wiederherstellen")
        waitFor("1 Buchung und 0 Fotos wiederhergestellt")
        assertEquals(1_250L, entries().single().amount)
    }

    @Test
    fun anotherFileSaysSo() {
        file.writeText("Einkaufszettel")
        openSettings()
        tap("Wiederherstellen")
        waitFor("Das ist keine Sicherung von clearbudget.")
        tap("OK")
        waitGone("Das ist keine Sicherung von clearbudget.")
    }

    @Test
    fun googleBackupIsOffUntilSwitchedOn() {
        openSettings()
        waitFor("Google-Backup")
        assertFalse(GoogleBackup(context).on)
        tap("Google-Backup")
        assertTrue(GoogleBackup(context).on)
    }

    @Test
    fun aCloudBackupComesBack() {
        add("12,50", "Lebensmittel")
        openSettings()
        waitFor("Mit Dropbox verbinden")
        runBlocking { cloud.connect("test-passwort") }
        waitFor("Jetzt sichern")
        tap("Jetzt sichern")
        waitFor("Sicherung gespeichert.", LONG)
        assertEquals(1, cloud.dropbox.files.size)
        runBlocking { repository.delete(entries().single().id) }
        tap("Aus der Cloud wiederherstellen")
        tap("Dieses Gerät")
        // The password of the connection is known.
        waitFor("Alles ersetzen?", LONG)
        tapLast("Wiederherstellen")
        waitFor("1 Buchung und 0 Fotos wiederhergestellt")
        assertEquals(1_250L, entries().single().amount)
        assertFalse(File(cloud.folder, "download").exists())
        tap("Verbindung trennen")
        waitFor("Mit Dropbox verbinden")
    }

    @Test
    fun cloudOffline() {
        openSettings()
        runBlocking { cloud.connect() }
        waitFor("Jetzt sichern")
        tap("Jetzt sichern")
        waitFor("Es gibt noch nichts zu sichern.")
        cloud.dropbox.offline = true
        tap("Aus der Cloud wiederherstellen")
        waitFor("Die Sicherungen konnten nicht geladen werden. Prüfe die Internetverbindung.")
    }
}
