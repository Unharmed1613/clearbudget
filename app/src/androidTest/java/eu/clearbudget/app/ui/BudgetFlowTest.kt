package eu.clearbudget.app.ui

import android.content.res.Resources
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.defaultCurrencyCode
import java.time.LocalDate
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
