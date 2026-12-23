package eu.clearbudget.app.core

import java.time.LocalDate

/** How often a Recurring entry is due. */
enum class Interval { WEEKLY, MONTHLY, QUARTERLY, HALF_YEARLY, YEARLY }

/**
 * All due dates from [anchor] on, without end. Each is counted from the anchor, never from the one before:
 * only then the 31st comes back after a February.
 */
private fun datesFrom(anchor: LocalDate, interval: Interval): Sequence<LocalDate> = generateSequence(0L) { it + 1 }.map { n ->
    when (interval) {
        Interval.WEEKLY -> anchor.plusWeeks(n)
        Interval.MONTHLY -> anchor.plusMonths(n)
        Interval.QUARTERLY -> anchor.plusMonths(3 * n)
        Interval.HALF_YEARLY -> anchor.plusMonths(6 * n)
        Interval.YEARLY -> anchor.plusYears(n)
    }
}

/** Due dates from [anchor] on, after [after] (null = from the anchor) and up to and including [through]. */
fun occurrences(anchor: LocalDate, interval: Interval, after: LocalDate?, through: LocalDate): List<LocalDate> =
    datesFrom(anchor, interval).takeWhile { it <= through }.filter { after == null || it > after }.toList()

/** The first due date after [after], or [anchor] if that is null. */
fun nextOccurrence(anchor: LocalDate, interval: Interval, after: LocalDate?): LocalDate =
    datesFrom(anchor, interval).first { after == null || it > after }
