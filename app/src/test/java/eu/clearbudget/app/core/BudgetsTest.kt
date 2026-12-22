package eu.clearbudget.app.core

import eu.clearbudget.app.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetsTest {
    private fun month(day: String) = budgetMonthOf(d(day), 1)

    private val changes = listOf(
        BudgetChange(null, 100_000, d("2026-10-01")), BudgetChange(null, 80_000, d("2026-12-01")),
        BudgetChange(1, 25_000, d("2026-11-01")), BudgetChange(1, null, d("2026-12-01")),
    )

    @Test fun latestChangeCounts() = assertEquals(Budgets(80_000), budgetsIn(month("2026-12-01"), changes))
    @Test fun earlierMonthsKeepTheirBudget() =
        assertEquals(Budgets(100_000, mapOf(1L to 25_000L)), budgetsIn(month("2026-11-01"), changes))
    @Test fun noBudgetBeforeTheFirst() = assertEquals(Budgets(), budgetsIn(month("2026-09-01"), changes))
    @Test fun orderOfChangesDoesNotMatter() = assertEquals(Budgets(80_000), budgetsIn(month("2026-12-01"), changes.reversed()))
    @Test fun budgetSurvivesAnotherMonthStart() =
        assertEquals(80_000L, budgetsIn(budgetMonthOf(d("2026-12-24"), 25), changes).total)

    @Test fun hintOnlyWhenCategoriesExceedTotal() {
        assertFalse(Budgets(100, mapOf(1L to 60L, 2L to 40L)).exceedTotal)
        assertTrue(Budgets(100, mapOf(1L to 60L, 2L to 41L)).exceedTotal)
        assertFalse(Budgets(null, mapOf(1L to 60L)).exceedTotal)
    }
}
