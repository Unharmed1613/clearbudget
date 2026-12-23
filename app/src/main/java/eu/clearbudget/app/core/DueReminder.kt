package eu.clearbudget.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** When the notification about Due entries comes. */
val REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

/** The next [REMINDER_TIME] after [now]. */
fun nextReminderAt(now: LocalDateTime): LocalDateTime {
    val today = now.toLocalDate().atTime(REMINDER_TIME)
    return if (today > now) today else today.plusDays(1)
}

/**
 * True if something of [open], the dates of the Due entries, became due after the last reminder. Dates after
 * [today] do not count; a [remindedThrough] in the future comes from a clock set back and is ignored.
 */
fun isReminderDue(open: List<LocalDate>, remindedThrough: LocalDate?, today: LocalDate): Boolean {
    val last = remindedThrough?.takeIf { it <= today }
    return open.any { it <= today && (last == null || it > last) }
}
