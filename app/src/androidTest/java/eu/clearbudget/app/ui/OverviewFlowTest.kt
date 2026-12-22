package eu.clearbudget.app.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.Entry
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The sums of a month and the way from there to the Entries. */
@RunWith(AndroidJUnit4::class)
class OverviewFlowTest : AppTest() {
    @Before fun german() = show(override = germanPhone)

    private val today = LocalDate.now()
    private val lastMonth = today.withDayOfMonth(1).minusDays(1)
    private val thisMonth = budgetMonthOf(today, 1)

    private fun category(key: String) = runBlocking { repository.categories.first().first { it.key == key } }

    private fun store(key: String, amount: Long, date: LocalDate) = runBlocking {
        val category = category(key)
        repository.add(Entry(kind = category.kind, amount = amount, categoryId = category.id, date = date, createdAt = amount))
    }

    @Test fun monthsAreAddedUpSeparately() {
        store("groceries", 1250, today)
        store("transport", 2500, today)
        store("groceries", 700, lastMonth)
        tap("Übersicht")
        waitFor("37,50\u00a0€")
        waitFor("12,50\u00a0€")
        tap("Voriger Monat")
        waitFor(monthName(budgetMonthOf(lastMonth, 1), Locale.GERMANY))
        waitFor("7,00\u00a0€")
        assertFalse(isShown("Verkehr"))
        tap("Nächster Monat")
        waitFor("37,50\u00a0€")
    }

    @Test fun overspentCategorySaysSo() {
        store("groceries", 30_000, today)
        runBlocking {
            repository.setBudget(category("groceries").id, 25_000, thisMonth)
            repository.setBudget(category("health").id, 5_000, thisMonth)
        }
        tap("Übersicht")
        waitFor("50,00\u00a0€ über dem Budget von 250,00\u00a0€")
        waitFor("Noch 50,00\u00a0€ von 50,00\u00a0€")
    }

    @Test fun incomeHasItsOwnSums() {
        store("salary", 285_000, today)
        store("groceries", 1250, today)
        tap("Übersicht")
        tap("Einnahmen")
        waitFor("2.850,00\u00a0€")
        assertFalse(isShown("Lebensmittel"))
    }

    @Test fun aCategoryOpensItsEntriesOfThatMonth() {
        store("groceries", 1250, today)
        store("groceries", 700, lastMonth)
        store("transport", 2500, today)
        tap("Übersicht")
        tap("Lebensmittel")
        waitFor("12,50\u00a0€")
        waitGone("Verkehr")
        assertFalse(isShown("7,00\u00a0€"))
        tap("Zurück")
        waitFor("Verkehr")
    }

    @Test fun emptyMonthsCanStillBeLeft() {
        store("groceries", 700, lastMonth)
        tap("Übersicht")
        waitFor("Keine Buchungen in diesem Monat")
        tap("Voriger Monat")
        waitFor("7,00\u00a0€")
    }

    @Test fun arrowsStopAtTheFirstAndLastMonth() {
        store("groceries", 700, today)
        tap("Übersicht")
        waitFor("7,00\u00a0€")
        rule.onNode(hasContentDescription("Voriger Monat")).assertIsNotEnabled()
        rule.onNode(hasContentDescription("Nächster Monat")).assertIsNotEnabled()
    }

    @Test fun anotherMonthStartsAtTheTop() {
        val expenses = runBlocking { repository.categories.first().filter { it.kind == Kind.EXPENSE } }
        for ((index, category) in expenses.withIndex()) {
            val key = checkNotNull(category.key)
            runBlocking { repository.setBudget(category.id, 100_000, budgetMonthOf(lastMonth, 1)) }
            store(key, 1_000L - index, today)
            store(key, 2_000L - index, lastMonth)
        }
        tap("Übersicht")
        waitFor("Ausgaben")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(expenses.size)
        waitGone("Ausgaben")
        tap("Voriger Monat")
        waitFor("Ausgaben")
    }
}
