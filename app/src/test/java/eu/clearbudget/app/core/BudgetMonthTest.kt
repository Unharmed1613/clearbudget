package eu.clearbudget.app.core

import eu.clearbudget.app.d
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetMonthTest {
    @Test fun monthFromFirst() = assertEquals(BudgetMonth(d("2026-12-01"), d("2027-01-01")), budgetMonthOf(d("2026-12-31"), 1))
    @Test fun monthFromPayday() = assertEquals(BudgetMonth(d("2026-11-25"), d("2026-12-25")), budgetMonthOf(d("2026-12-24"), 25))
    @Test fun monthStart31IsClamped() = assertEquals(BudgetMonth(d("2027-02-28"), d("2027-03-31")), budgetMonthOf(d("2027-03-01"), 31))

    @Test fun nextAndPreviousMonth() {
        val december = budgetMonthOf(d("2026-12-15"), 1)
        assertEquals(BudgetMonth(d("2027-01-01"), d("2027-02-01")), december.next(1))
        assertEquals(BudgetMonth(d("2026-11-01"), d("2026-12-01")), december.previous(1))
    }

    @Test fun monthStart31SkipsNoMonth() {
        val january = budgetMonthOf(d("2027-01-31"), 31)
        assertEquals(d("2027-02-28"), january.next(31).start)
        assertEquals(january, january.next(31).previous(31))
    }
}
