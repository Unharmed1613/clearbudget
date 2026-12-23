package eu.clearbudget.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.RecurringDraft
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The list of Due entries: add, change, skip and undo. */
@RunWith(AndroidJUnit4::class)
class DueFlowTest : AppTest() {
    @Before fun german() = show(override = germanPhone)

    private val today = LocalDate.now()

    /** A monthly rent; two months ago as [next] makes exactly three Due entries. */
    private fun rent(next: LocalDate) = runBlocking {
        val housing = repository.categories.first().first { it.key == "housing" }.id
        repository.saveRecurring(0, RecurringDraft("Miete", Kind.EXPENSE, 85_000, housing, Interval.MONTHLY, next), today)
    }

    private fun due() = runBlocking { repository.due.first() }

    private fun entries() = runBlocking { repository.entries.first() }

    @Test fun theStartScreenOnlyShowsWhatIsOpen() {
        waitFor("1")
        assertFalse(isShown("0 fällig"))
        rent(today)
        tap("1 fällig")
        waitFor("Miete")
        tap("Überspringen")
        waitFor("Nichts fällig")
        tap("Zurück")
        waitFor("1")
        waitGone("1 fällig")
    }

    @Test fun addingBooksTheOldestOnItsDueDate() {
        rent(today.minusMonths(2))
        val oldest = due().first()
        tap("3 fällig")
        waitFor("Miete") // until then "Eintragen" is also the tab at the bottom
        tap("Eintragen")
        waitFor("850,00\u00a0€ als Wohnen gespeichert")
        val entry = entries().single()
        assertEquals(oldest.date, entry.date)
        assertEquals("Miete", entry.note)
        assertEquals(2, due().size)
        tap("Rückgängig")
        rule.waitUntil("undone", 20_000) { due().size == 3 }
        assertTrue(entries().isEmpty())
    }

    @Test fun aDoubleTapAddsOnlyOne() {
        rent(today.minusMonths(2))
        tap("3 fällig")
        waitFor("Miete")
        val buttons = rule.onAllNodes(hasText("Eintragen") and hasClickAction()).fetchSemanticsNodes()
        assertEquals(3, buttons.size)
        // The next row moves up under the finger.
        rule.runOnUiThread { buttons.take(2).forEach { it.config[SemanticsActions.OnClick].action!!() } }
        waitFor("850,00\u00a0€ als Wohnen gespeichert")
        assertEquals(1, entries().size)
        assertEquals(2, due().size)
    }

    @Test fun changingCountsForThisOneOnly() {
        rent(today)
        tap("1 fällig")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        repeat(3) { tap("Letzte Ziffer löschen") } // 850,00 € stands there as "850"
        type("870")
        tap("Eintragen")
        waitFor("870,00\u00a0€ als Wohnen gespeichert")
        assertEquals(87_000L, entries().single().amount)
        assertEquals(85_000L, runBlocking { repository.recurring.first() }.single().amount)
        tap("Rückgängig")
        rule.waitUntil("undone", 20_000) { due().singleOrNull()?.amount == 85_000L }
        assertTrue(entries().isEmpty())
    }

    @Test fun leavingTheFormChangesNothing() {
        rent(today)
        tap("1 fällig")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        tap("Zurück")
        waitFor("Überspringen")
        assertEquals(1, due().size)
        assertTrue(entries().isEmpty())
    }

    @Test fun aChangeToOneThatIsGoneSaysSo() {
        rent(today)
        tap("1 fällig")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        runBlocking { repository.skipDue(due().single().id) }
        tap("Eintragen")
        waitFor("Speichern nicht möglich. Es wurde nichts geändert.")
        assertTrue(entries().isEmpty())
    }

    @Test fun skippingCanBeUndone() {
        rent(today)
        tap("1 fällig")
        tap("Überspringen")
        waitFor("Miete übersprungen")
        tap("Rückgängig")
        waitFor("Überspringen")
        assertEquals(1, due().size)
    }
}
