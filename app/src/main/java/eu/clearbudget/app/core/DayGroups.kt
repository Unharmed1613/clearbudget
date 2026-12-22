package eu.clearbudget.app.core

import java.time.LocalDate

/** The [entries] of one day and the sum of its Expenses. */
data class DayGroup<T>(val date: LocalDate, val expenses: Long, val entries: List<T>)

/** Groups [entries] by day, newest day first; the order within a day stays as it is. */
fun <T> groupByDay(entries: List<T>, date: (T) -> LocalDate, kind: (T) -> Kind, amount: (T) -> Long): List<DayGroup<T>> =
    entries.groupBy(date)
        .map { (day, list) -> DayGroup(day, list.sumOf { if (kind(it) == Kind.EXPENSE) amount(it) else 0L }, list) }
        .sortedByDescending { it.date }
