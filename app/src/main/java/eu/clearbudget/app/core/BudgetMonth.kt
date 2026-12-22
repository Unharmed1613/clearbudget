package eu.clearbudget.app.core

import java.time.LocalDate
import java.time.YearMonth

/** Day of the month a Budget month starts on; always the 1st in version 1.0 (ADR 0005). */
const val MONTH_START = 1

/** The period that budgets and overviews are computed over. */
data class BudgetMonth(val start: LocalDate, val endExclusive: LocalDate)

/**
 * The Budget month that contains [date]. It begins on day [monthStart] (1 to 31), or on the last
 * day of a month that is shorter (ADR 0005).
 */
fun budgetMonthOf(date: LocalDate, monthStart: Int): BudgetMonth {
    require(monthStart in 1..31) { "Month start must be 1 to 31, was $monthStart" }
    fun startIn(month: YearMonth) = month.atDay(minOf(monthStart, month.lengthOfMonth()))
    val month = YearMonth.from(date)
    val first = if (date < startIn(month)) month.minusMonths(1) else month
    return BudgetMonth(startIn(first), startIn(first.plusMonths(1)))
}

fun BudgetMonth.next(monthStart: Int): BudgetMonth = budgetMonthOf(endExclusive, monthStart)

fun BudgetMonth.previous(monthStart: Int): BudgetMonth = budgetMonthOf(start.minusDays(1), monthStart)
