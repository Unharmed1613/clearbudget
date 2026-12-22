package eu.clearbudget.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.data.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Finding Entries again by text, category and period. */
@RunWith(AndroidJUnit4::class)
class SearchFlowTest : AppTest() {
    private fun category(key: String) = runBlocking { repository.categories.first().first { it.key == key } }

    private fun store(key: String, amount: Long, date: LocalDate, note: String? = null) = runBlocking {
        val category = category(key)
        repository.add(Entry(kind = category.kind, amount = amount, categoryId = category.id, date = date, note = note, createdAt = amount))
    }

    @Before fun entries() {
        val today = LocalDate.now()
        store("groceries", 1250, today, "Wochenmarkt")
        store("transport", 2590, today)
        store("groceries", 700, today.withDayOfMonth(1).minusDays(1))
        store("salary", 50_000, today)
        show(override = germanPhone)
        tap("Buchungen")
        waitFor("Wochenmarkt")
    }

    /** Taps [choices] in the filter sheet; the names of categories also stand in the list behind it. */
    private fun filter(vararg choices: String) {
        tap("Filter")
        waitFor("Fertig")
        choices.forEach { tapLast(it) }
        tapLast("Fertig")
        waitGone("Fertig")
    }

    @Test fun searchFindsNotes() {
        enterText("markt")
        waitGone("Verkehr")
        waitFor("Wochenmarkt")
        waitFor("Ausgaben: 12,50\u00a0€")
    }

    @Test fun nothingFoundSaysSo() {
        enterText("xyz")
        waitFor("Nichts gefunden")
        tap("Zurücksetzen")
        waitFor("Verkehr")
        waitGone("xyz")
        waitGone("Zurücksetzen")
    }

    @Test fun categoryAndPeriodWorkTogether() {
        filter("Lebensmittel", "Letzter Monat")
        waitGone("Wochenmarkt")
        waitGone("Verkehr")
        waitFor("7,00\u00a0€")
    }

    @Test fun sumsAreSeparate() {
        filter("Dieser Monat")
        waitFor("Ausgaben: 38,40\u00a0€")
        waitFor("Einnahmen: 500,00\u00a0€")
    }

    @Test fun filterStaysWhileSwitchingTabs() {
        filter("Letzter Monat")
        waitGone("Wochenmarkt")
        tap("Eintragen")
        waitFor("1")
        tap("Buchungen")
        waitFor("Filter aktiv")
        waitFor("7,00\u00a0€")
        waitGone("Wochenmarkt")
    }

    @Test fun deletingTheFilteredCategoryShowsEverythingAgain() {
        filter("Lebensmittel")
        waitGone("Verkehr")
        runBlocking { repository.deleteCategory(category("groceries").id, moveTo = category("transport").id) }
        for (amount in listOf("12,50\u00a0€", "25,90\u00a0€", "7,00\u00a0€", "+500,00\u00a0€")) waitFor(amount)
        waitGone("Zurücksetzen")
    }
}
