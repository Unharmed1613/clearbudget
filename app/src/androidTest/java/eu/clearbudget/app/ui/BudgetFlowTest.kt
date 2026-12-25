package eu.clearbudget.app.ui

import android.content.res.Resources
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.RecurringDraft
import eu.clearbudget.app.data.defaultCurrencyCode
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Setting budgets and what the start screen says about them. */
@RunWith(AndroidJUnit4::class)
class BudgetFlowTest : AppTest() {
    @Before fun german() = show(override = germanPhone)

    private fun budgets() = runBlocking { repository.budgetsIn(budgetMonthOf(LocalDate.now(), 1)).first() }

    private fun setTotal(amount: String) {
        openMenu("Budgets")
        tap("Gesamtbudget")
        type(amount)
        tap("Speichern")
        waitGone("Speichern")
        tap("Zurück")
    }

    private fun budget(key: String, amount: Long) = runBlocking {
        val id = repository.categories.first().first { it.key == key }.id
        repository.setBudget(id, amount, budgetMonthOf(LocalDate.now(), 1))
    }

    @Test fun savingSaysWhatIsLeftOfTheCategory() {
        budget("eating_out", 5_000)
        add("12,50", "Essen gehen")
        waitFor("12,50\u00a0€ gespeichert. Essen gehen: noch 37,50\u00a0€")
        // Not the second tap of a double tap.
        Thread.sleep(600)
        add("42,50", "Essen gehen")
        waitFor("42,50\u00a0€ gespeichert. Essen gehen: 5,00\u00a0€ über dem Budget")
        Thread.sleep(600)
        add("3", "Verkehr")
        waitFor("3,00\u00a0€ als Verkehr gespeichert")
    }

    @Test fun aDueEntrySaysWhatIsLeftToo() {
        budget("housing", 100_000)
        runBlocking {
            val housing = repository.categories.first().first { it.key == "housing" }.id
            repository.saveRecurring(0, RecurringDraft("Miete", Kind.EXPENSE, 85_000, housing, Interval.MONTHLY, LocalDate.now()), LocalDate.now())
        }
        tap("1 fällig")
        waitFor("Miete")
        tap("Eintragen")
        waitFor("850,00\u00a0€ gespeichert. Wohnen: noch 150,00\u00a0€")
    }

    @Test fun anEntryOfAnotherMonthSaysNothingAboutTheBudget() {
        budget("eating_out", 5_000)
        val today = LocalDate.now()
        runBlocking {
            val category = repository.categories.first().first { it.key == "eating_out" }
            val entry = Entry(kind = Kind.EXPENSE, amount = 1_250, categoryId = category.id, date = today.minusMonths(1), createdAt = 1)
            Messages.show(savedMessage(repository, entry, category, MoneyFormat("EUR", Locale.GERMANY), today) { })
        }
        waitFor("12,50\u00a0€ als Essen gehen gespeichert")
    }

    @Test fun totalBudgetShowsWhatIsLeft() {
        add("12,50", "Lebensmittel")
        waitFor("Diesen Monat 12,50\u00a0€ ausgegeben")
        setTotal("100")
        waitFor("Noch 87,50\u00a0€")
        add("87,50", "Verkehr")
        waitFor("Noch 0,00\u00a0€")
        // Faster than any person: within half a second it would count as the second tap of a double tap.
        Thread.sleep(600)
        add("5", "Verkehr")
        waitFor("5,00\u00a0€ über dem Budget")
    }

    @Test fun incomeDoesNotChangeWhatIsLeft() {
        setTotal("100")
        tap("Ausgabe")
        add("500", "Gehalt")
        waitFor("Noch 100,00\u00a0€")
    }

    @Test fun removingTheBudgetBringsBackTheSum() {
        setTotal("100")
        waitFor("Noch 100,00\u00a0€")
        openMenu("Budgets")
        tap("Gesamtbudget")
        tap("Budget entfernen")
        waitGone("Budget entfernen")
        assertNull(budgets().total)
        tap("Zurück")
        waitFor("Diesen Monat 0,00\u00a0€ ausgegeben")
    }

    @Test fun emptyBudgetIsNotSaved() {
        openMenu("Budgets")
        tap("Gesamtbudget")
        tap("Speichern")
        waitFor("Erst den Betrag eingeben")
        assertEquals(Budgets(), budgets())
    }

    @Test fun hintWhenCategoriesExceedTheTotal() {
        setTotal("100")
        openMenu("Budgets")
        tap("Lebensmittel")
        type("120")
        tap("Speichern")
        waitFor("Die Kategoriebudgets ergeben zusammen 120,00\u00a0€, mehr als das Gesamtbudget.")
    }

    @Test fun aBudgetFixesTheCurrencyOfTheRegion() {
        runBlocking { settings.clearCurrency() }
        openMenu("Budgets")
        tap("Gesamtbudget")
        type("5")
        tap("Speichern")
        waitGone("Speichern")
        val region = defaultCurrencyCode(Resources.getSystem().configuration.locales[0])
        assertEquals(region, runBlocking { settings.chosenCurrency.first() })
    }
}
