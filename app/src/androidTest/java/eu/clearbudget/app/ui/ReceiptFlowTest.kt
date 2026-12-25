package eu.clearbudget.app.ui

import android.app.Application
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.PadKey
import eu.clearbudget.app.data.Gallery
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.RecurringDraft
import eu.clearbudget.app.ui.entries.EditEntryViewModel
import eu.clearbudget.app.ui.quick.QuickEntryViewModel
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Photos in the forms, with a camera and a picker that answer at once. */
@RunWith(AndroidJUnit4::class)
class ReceiptFlowTest : AppTest() {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private var takesPhoto = true
    private var pickedText: String? = null

    @Before fun german() = show(
        override = germanPhone,
        results = FakeResults { contract, input ->
            when (contract) {
                is ActivityResultContracts.TakePicture -> {
                    if (takesPhoto) app.contentResolver.openOutputStream(input as Uri)!!.use(::writeTillSlip)
                    takesPhoto
                }
                is ActivityResultContracts.PickVisualMedia -> {
                    val file = File(ReceiptStore.testRoot, "picked")
                    file.outputStream().use { out -> pickedText?.let { out.write(it.toByteArray()) } ?: writeTillSlip(out) }
                    Uri.fromFile(file)
                }
                else -> error("Unexpected $contract")
            }
        },
    )

    private fun entries() = runBlocking { repository.entries.first() }

    private fun files() = File(ReceiptStore.testRoot, "receipts").list().orEmpty().toList()

    private fun takePhoto() {
        tap("Foto")
        tap("Aufnehmen")
        waitGone("Foto wird vorbereitet …")
    }

    private fun addWithPhoto() {
        type("12,50")
        takePhoto()
        tap("12,50\u00a0€ als Lebensmittel speichern")
        waitFor("12,50\u00a0€ als Lebensmittel gespeichert")
    }

    private fun openEntry() {
        tap("Buchungen")
        tap("Lebensmittel")
        waitFor("Buchung ändern")
    }

    private fun save() {
        tap("Speichern")
        waitGone("Buchung ändern")
    }

    private fun waitForFiles(count: Int) = rule.waitUntil("$count files", 5_000) { files().size == count }

    @Test fun aPhotoIsSavedWithTheEntry() {
        addWithPhoto()
        assertEquals(files().single(), entries().single().receiptFile)
        Thread.sleep(600)
        add("3", "Verkehr")
        rule.waitUntil("second entry", 5_000) { entries().size == 2 }
        assertEquals(1, entries().count { it.receiptFile != null })
    }

    @Test fun undoBringsThePhotoBackIntoTheForm() {
        addWithPhoto()
        val photo = files().single()
        tap("Rückgängig")
        rule.waitUntil("undone", 5_000) { entries().isEmpty() }
        Thread.sleep(600)
        tap("12,50\u00a0€ als Verkehr speichern")
        rule.waitUntil("saved again", 5_000) { entries().size == 1 }
        assertEquals(photo, entries().single().receiptFile)
        assertEquals(listOf(photo), files())
    }

    @Test fun undoAfterTheNextAmountDropsThePhoto() {
        addWithPhoto()
        type("7")
        tap("Rückgängig")
        rule.waitUntil("undone", 5_000) { entries().isEmpty() }
        waitForFiles(0)
    }

    @Test fun aDeletedEntryLosesItsPhotoOnlyAfterUndoIsGone() {
        addWithPhoto()
        val photo = files().single()
        openEntry()
        tap("Löschen")
        waitFor("Buchung gelöscht")
        assertEquals(listOf(photo), files())
        tap("Rückgängig")
        rule.waitUntil("back", 5_000) { entries().singleOrNull()?.receiptFile == photo }
        openEntry()
        tap("Löschen")
        waitFor("Buchung gelöscht")
        Messages.clear()
        waitForFiles(0)
    }

    @Test fun replacingDeletesTheOldPhotoOnSave() {
        addWithPhoto()
        val old = files().single()
        openEntry()
        tap("Foto")
        tap("Ersetzen")
        tap("Aus der Galerie")
        waitGone("Foto wird vorbereitet …")
        tap("Zurück")
        waitGone("Buchung ändern")
        assertEquals(old, entries().single().receiptFile)
        assertTrue(old in files())
        openEntry()
        tap("Foto")
        tap("Ersetzen")
        tap("Aus der Galerie")
        waitGone("Foto wird vorbereitet …")
        save()
        val new = entries().single().receiptFile
        assertNotEquals(old, new)
        assertTrue(new in files())
        rule.waitUntil("old photo gone", 5_000) { old !in files() }
    }

    @Test fun removingAPhoto() {
        addWithPhoto()
        openEntry()
        tap("Foto")
        tap("Entfernen")
        assertEquals(1, files().size)
        save()
        assertNull(entries().single().receiptFile)
        waitForFiles(0)
    }

    @Test fun aMissingPhotoIsSaid() {
        addWithPhoto()
        val photo = files().single()
        File(ReceiptStore.testRoot, "receipts/$photo").delete()
        openEntry()
        waitFor("Foto nicht vorhanden")
        save()
        assertEquals(photo, entries().single().receiptFile)
    }

    @Test fun cancellingTheCameraChangesNothing() {
        takesPhoto = false
        type("12,50")
        tap("Foto")
        tap("Aufnehmen")
        waitGone("Aufnehmen")
        assertFalse(isShown("Foto wird vorbereitet …"))
        tap("12,50\u00a0€ als Lebensmittel speichern")
        waitFor("12,50\u00a0€ als Lebensmittel gespeichert")
        assertNull(entries().single().receiptFile)
        assertEquals(emptyList<String>(), files())
        assertEquals(0, File(app.cacheDir, "camera").listFiles().orEmpty().count { System.currentTimeMillis() - it.lastModified() < 60_000 })
    }

    @Test fun whatIsNoPictureSaysSo() {
        pickedText = "no picture"
        tap("Foto")
        tap("Aus der Galerie")
        waitFor("Dieses Bild lässt sich nicht lesen.")
        assertEquals(emptyList<String>(), files())
    }

    private fun inGallery(test: (Gallery) -> Unit) {
        val gallery = Gallery(rule.activity.applicationContext)
        gallery.clear()
        runBlocking { settings.setReceiptsInGallery(true) }
        try { test(gallery) } finally { gallery.clear() }
    }

    private fun waitForCopy(gallery: Gallery, name: String?) =
        rule.waitUntil("the gallery has $name", 10_000) { gallery.names() == listOfNotNull(name) }

    @Test fun theGalleryFollowsTheEntry() = inGallery { gallery ->
        addWithPhoto()
        val old = entries().single().receiptFile
        waitForCopy(gallery, old)
        openEntry()
        tap("Foto")
        tap("Ersetzen")
        tap("Aus der Galerie")
        waitGone("Foto wird vorbereitet …")
        save()
        val new = entries().single().receiptFile
        assertNotEquals(old, new)
        waitForCopy(gallery, new)
        openEntry()
        tap("Foto")
        tap("Entfernen")
        save()
        waitForCopy(gallery, null)
    }

    @Test fun undoTakesThePhotoOutOfTheGallery() = inGallery { gallery ->
        addWithPhoto()
        waitForCopy(gallery, entries().single().receiptFile)
        tap("Rückgängig")
        waitForCopy(gallery, null)
        assertEquals(1, files().size)
    }

    @Test fun thePhotoOfADueEntryIsInTheGallery() = inGallery { gallery ->
        runBlocking {
            val housing = repository.categories.first().first { it.key == "housing" }.id
            repository.saveRecurring(0, RecurringDraft("Miete", Kind.EXPENSE, 85_000, housing, Interval.MONTHLY, LocalDate.now()), LocalDate.now())
        }
        tap("1 fällig")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        takePhoto()
        tap("Eintragen")
        waitFor("850,00\u00a0€ als Wohnen gespeichert")
        waitForCopy(gallery, entries().single().receiptFile)
    }

    @Test fun undoingADueEntryDropsItsPhoto() {
        runBlocking {
            val housing = repository.categories.first().first { it.key == "housing" }.id
            repository.saveRecurring(0, RecurringDraft("Miete", Kind.EXPENSE, 85_000, housing, Interval.MONTHLY, LocalDate.now()), LocalDate.now())
        }
        tap("1 fällig")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        takePhoto()
        tap("Eintragen")
        waitFor("850,00\u00a0€ als Wohnen gespeichert")
        assertEquals(files().single(), entries().single().receiptFile)
        tap("Rückgängig")
        rule.waitUntil("due again", 5_000) { runBlocking { repository.due.first() }.size == 1 }
        waitForFiles(0)
    }

    @Test fun recurringEntriesHaveNoPhoto() {
        openMenu("Wiederkehrend")
        tap("Neue wiederkehrende Buchung")
        waitFor("Monatlich")
        assertFalse(isShown("Foto"))
    }

    /** The saved state is all that is left when Android ends the app behind the camera. */
    @Test fun photoAndAmountSurviveTheEndOfTheApp() {
        val quick = SavedStateHandle()
        rule.runOnUiThread {
            QuickEntryViewModel(app, quick).apply { onKey(PadKey.Digit(7), 2); onReceipt("photo.jpg") }
            val state = QuickEntryViewModel(app, quick).state.value
            assertEquals("7" to "photo.jpg", state.input.text to state.receipt)
        }
        addWithPhoto()
        val edit = SavedStateHandle(mapOf("id" to entries().single().id, "due" to false))
        fun opened() = EditEntryViewModel(app, edit).also { model ->
            rule.runOnUiThread { model.load(2) }
            rule.waitUntil("loaded", 5_000) { model.state.value != null }
        }
        opened().let { model -> rule.runOnUiThread { model.onReceipt("other.jpg") } }
        assertEquals("other.jpg", opened().state.value!!.receipt)
    }
}
