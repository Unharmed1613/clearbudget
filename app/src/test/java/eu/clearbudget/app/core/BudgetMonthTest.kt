package eu.clearbudget.app.core

import eu.clearbudget.app.d
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetMonthTest {
    @Test fun monthFromFirst() = assertEquals(BudgetMonth(d("2026-12-01"), d("2027-01-01")), budgetMonthOf(d("2026-12-31"), 1))
    @Test fun monthFromPayday() = assertEquals(BudgetMonth(d("2026-11-25"), d("2026-12-25")), budgetMonthOf(d("2026-12-24"), 25))
    @Test fun monthStart31IsClamped() = assertEquals(BudgetMonth(d("2027-02-28"), d("2027-03-31")), budgetMonthOf(d("2027-03-01"), 31))
}
