package eu.clearbudget.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The daily ways through the app, on the real screens. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest : AppTest() {
    @Before fun german() = show(override = germanPhone)

    private fun entries() = runBlocking { repository.entries.first() }
    private fun spent() = runBlocking { repository.spentIn(budgetMonthOf(LocalDate.now(), 1)).first() }

    @Test fun amountAndCategorySaveAnExpenseForToday() {
        add("12,50", "Lebensmittel")
        waitFor("12,50\u00a0€ als Lebensmittel gespeichert")
        val entry = entries().single()
        assertEquals(1250L, entry.amount)
        assertEquals(Kind.EXPENSE, entry.kind)
        assertEquals(LocalDate.now(), entry.date)
        waitFor("Diesen Monat 12,50\u00a0€ ausgegeben")
    }

    @Test fun doubleTapSavesOnceAndKeepsUndo() {
        type("12,50")
        val tile = "12,50\u00a0€ als Lebensmittel speichern"
        val node = rule.onAllNodes(hasContentDescription(tile)).fetchSemanticsNodes().single()
        val click = node.config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { click(); click() }
        waitFor("Rückgängig")
        assertEquals(1, entries().size)
        assertFalse(isShown("Erst den Betrag eingeben"))
    }

    @Test fun emptyAmountShowsAHintAndSavesNothing() {
        tap("Lebensmittel")
        waitFor("Erst den Betrag eingeben")
        assertTrue(entries().isEmpty())
        type("5")
        waitGone("Erst den Betrag eingeben")
    }

    @Test fun undoBringsTheAmountBack() {
        add("12,50", "Lebensmittel")
        tap("Rückgängig")
        waitFor("12,50\u00a0€ als Verkehr speichern")
        assertTrue(entries().isEmpty())
    }

    @Test fun undoKeepsTheNextAmount() {
        add("12,50", "Lebensmittel")
        type("7")
        tap("Rückgängig")
        rule.waitUntil(5_000) { entries().isEmpty() }
        waitFor("7\u00a0€ als Verkehr speichern")
    }

    @Test fun incomeHasItsOwnCategoriesAndIsNotSpent() {
        tap("Ausgabe")
        waitFor("Gehalt")
        assertFalse(isShown("Lebensmittel"))
        add("500", "Gehalt")
        waitFor("Ausgabe")
        assertEquals(0L, spent())
        tap("Buchungen")
        waitFor("+500,00\u00a0€")
    }

    @Test fun saveButtonNeedsAmountAndCategory() {
        runBlocking { settings.setSaveWithButton(true) }
        tap("Speichern")
        waitFor("Erst den Betrag eingeben")
        type("3")
        tap("Speichern")
        waitFor("Kategorie wählen")
        tap("Verkehr")
        assertTrue(entries().isEmpty())
        tap("Speichern")
        waitFor("Rückgängig")
        assertEquals(300L, entries().single().amount)
    }

    @Test fun changeDeleteAndUndoAnEntry() {
        add("12,50", "Lebensmittel")
        val original = entries().single()
        tap("Buchungen")
        tap("Lebensmittel")
        waitFor("Buchung ändern")
        tap("Letzte Ziffer löschen")
        tap("Letzte Ziffer löschen")
        type("9")
        tap("Verkehr")
        tap("Speichern")
        waitFor("12,90\u00a0€")
        val changed = entries().single()
        assertEquals(1290L, changed.amount)
        assertEquals(original.createdAt, changed.createdAt)

        tap("Verkehr")
        tap("Löschen")
        waitFor("Noch keine Buchungen")
        tap("Rückgängig")
        waitFor("Verkehr")
        assertEquals(changed, entries().single())
        tap("Eintragen")
        waitFor("Diesen Monat 12,90\u00a0€ ausgegeben")
    }

    @Test fun anotherKindNeedsANewCategoryBeforeSaving() {
        add("12,50", "Lebensmittel")
        tap("Buchungen")
        tap("Lebensmittel")
        waitFor("Buchung ändern")
        tap("Ausgabe")
        tap("Speichern")
        waitFor("Kategorie wählen")
        assertEquals(Kind.EXPENSE, entries().single().kind)
        tap("Geschenk")
        tap("Speichern")
        waitFor("+12,50\u00a0€")
    }

    @Test fun deletingAUsedCategoryMovesItsEntries() {
        val groceries = runBlocking { repository.categories.first().first() }
        runBlocking {
            for (amount in listOf(1250L, 750L)) {
                repository.add(Entry(kind = Kind.EXPENSE, amount = amount, categoryId = groceries.id, date = LocalDate.now(), createdAt = amount))
            }
        }
        waitFor("Diesen Monat 20,00\u00a0€ ausgegeben")
        openMenu("Kategorien")
        tap("Lebensmittel")
        waitFor("Kategorie ändern")
        tap("Löschen")
        waitFor("Buchungen verschieben nach")
        assertEquals(2, entries().count { it.categoryId == groceries.id })
        tap("Essen gehen")
        // The dialog's button, not the bin in the bar.
        tapLast("Löschen")
        waitGone("Kategorie ändern")
        assertFalse(isShown("Lebensmittel"))
        assertEquals(2000L, spent())
        tap("Zurück")
        tap("Buchungen")
        waitFor("Essen gehen")
    }

    @Test fun newCategoryAppearsInQuickEntry() {
        openMenu("Kategorien")
        tap("Neue Kategorie")
        waitFor("Farbe")
        tap("Speichern")
        waitFor("Namen eingeben")
        enterText("Katze")
        tap("Pfote")
        tap("Braun")
        tap("Speichern")
        waitGone("Farbe")
        waitFor("Katze")
        val category = runBlocking { repository.categories.first().first { it.name == "Katze" } }
        assertEquals("brown" to "pet", category.color to category.symbol)
        tap("Zurück")
        waitFor("1")
        assertTrue(runBlocking { repository.categories.first() }.last { it.kind == Kind.EXPENSE }.name == "Katze")
    }

    @Test fun movingACategoryChangesTheOrder() {
        openMenu("Kategorien")
        tap("Lebensmittel nach unten")
        tap("Lebensmittel nach unten")
        rule.waitUntil(5_000) { runBlocking { repository.categories.first()[2].key } == "groceries" }
    }

    @Test fun currencyIsFixedByTheFirstEntry() {
        openMenu("Einstellungen")
        waitFor("Euro (EUR)")
        assertFalse(isShown("Fest seit der ersten Buchung"))
        runBlocking {
            val category = repository.categories.first().first()
            repository.add(Entry(kind = Kind.EXPENSE, amount = 1, categoryId = category.id, date = LocalDate.now(), createdAt = 1))
        }
        waitFor("Fest seit der ersten Buchung")
    }

    @Test fun appearanceIsStored() {
        openMenu("Einstellungen")
        tap("Dunkel")
        rule.waitUntil(5_000) { runBlocking { settings.appearance.first() } == Appearance.DARK }
    }
}
