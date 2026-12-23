package eu.clearbudget.app.ui

import android.content.res.Resources
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.data.defaultCurrencyCode
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Adding, changing and deleting Recurring entries. */
@RunWith(AndroidJUnit4::class)
class RecurringFlowTest : AppTest() {
    @Before fun german() = show(override = germanPhone)

    private fun recurring() = runBlocking { repository.recurring.first() }

    private fun due() = runBlocking { repository.due.first() }

    private fun createRent() {
        openMenu("Wiederkehrend")
        tap("Neue wiederkehrende Buchung")
        waitFor("Monatlich")
        type("850")
        tap("Name")
        enterText("Miete")
        tap("OK")
        tap("Wohnen")
        tap("Speichern")
        waitGone("Speichern")
        waitFor("Miete")
    }

    @Test fun aNewOneDueTodayIsProposedAtOnce() {
        createRent()
        val saved = recurring().single()
        assertEquals("Miete" to 85_000L, saved.name to saved.amount)
        assertEquals(Interval.MONTHLY to LocalDate.now(), saved.interval to saved.anchor)
        assertTrue(runBlocking { repository.entries.first() }.isEmpty())
        tap("Zurück")
        waitFor("1 fällig")
    }

    @Test fun nameIsRequired() {
        openMenu("Wiederkehrend")
        tap("Neue wiederkehrende Buchung")
        waitFor("Monatlich")
        type("850")
        tap("Wohnen")
        tap("Speichern")
        waitFor("Namen eingeben")
        assertTrue(recurring().isEmpty())
    }

    @Test fun changingTheIntervalKeepsWhatIsOpen() {
        createRent()
        tap("Miete")
        tap("Monatlich")
        tapLast("Jährlich")
        tap("Speichern")
        waitGone("Speichern")
        assertEquals(Interval.YEARLY, recurring().single().interval)
        assertEquals(1, due().size)
    }

    @Test fun deletingCanBeUndone() {
        createRent()
        tap("Miete")
        tap("Löschen")
        waitFor("Miete gelöscht")
        assertTrue(recurring().isEmpty())
        assertTrue(due().isEmpty())
        tap("Rückgängig")
        waitFor("Miete")
        assertEquals(1, due().size)
    }

    @Test fun aRecurringEntryFixesTheCurrencyOfTheRegion() {
        runBlocking { settings.clearCurrency() }
        val region = defaultCurrencyCode(Resources.getSystem().configuration.locales[0])
        createRent()
        assertEquals(region, runBlocking { settings.chosenCurrency.first() })
    }
}
