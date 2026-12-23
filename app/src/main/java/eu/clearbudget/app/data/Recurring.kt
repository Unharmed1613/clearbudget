package eu.clearbudget.app.data

import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.nextOccurrence
import java.time.LocalDate

/** A Recurring entry: from [anchor] on it is due every [interval]; Due entries exist up to [generatedThrough]. */
data class Recurring(
    val id: Long,
    val name: String,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
    val interval: Interval,
    val anchor: LocalDate,
    val generatedThrough: LocalDate?,
) {
    /** The first date that has no Due entry yet. */
    val next: LocalDate get() = nextOccurrence(anchor, interval, generatedThrough)
}

/**
 * What the form saves. [next] null keeps the dates as they are; set it only if the user picked another date,
 * because counting starts anew from it and a rule for the 31st would otherwise turn into one for the 28th.
 * A new one always needs it.
 */
data class RecurringDraft(
    val name: String,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
    val interval: Interval,
    val next: LocalDate?,
)

/** A Due entry: counts nowhere until the user adds it (ADR 0002). */
data class Due(
    val id: Long,
    val recurringId: Long?,
    val date: LocalDate,
    val name: String,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
)

/** The Entry this proposes: on the due date, with the name as note. */
fun Due.toEntry(now: Long): Entry =
    Entry(kind = kind, amount = amount, categoryId = categoryId, date = date, note = name, createdAt = now)

/** What it takes to undo adding a Due entry. */
data class AddedDue(val due: Due, val entryId: Long)

/** What it takes to undo deleting a Recurring entry: itself and its open Due entries. */
data class DeletedRecurring(val recurring: Recurring, val due: List<Due>)

internal fun RecurringEntity.toDomain() = Recurring(id, name, kind, amount, categoryId, interval, anchor, generatedThrough)

internal fun Recurring.toEntity() = RecurringEntity(
    id = id, name = name, kind = kind, amount = amount, categoryId = categoryId,
    interval = interval, anchor = anchor, generatedThrough = generatedThrough,
)

internal fun DueEntity.toDomain() = Due(id, recurringId, date, name, kind, amount, categoryId)

internal fun Due.toEntity() = DueEntity(
    id = id, recurringId = recurringId, date = date, name = name, kind = kind, amount = amount, categoryId = categoryId,
)
