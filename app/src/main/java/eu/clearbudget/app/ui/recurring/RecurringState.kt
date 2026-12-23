package eu.clearbudget.app.ui.recurring

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Recurring
import eu.clearbudget.app.data.RecurringDraft
import eu.clearbudget.app.ui.quick.Missing
import eu.clearbudget.app.ui.quick.noteText
import java.time.LocalDate

const val MAX_RECURRING_NAME_LENGTH = 60

/** The form for a Recurring entry. */
data class RecurringState(
    val input: AmountInput = AmountInput(),
    val name: String = "",
    val kind: Kind = Kind.EXPENSE,
    val categoryId: Long? = null,
    val interval: Interval = Interval.MONTHLY,
    /** Only a date the user picked, so that a form left open never brings back one that has passed. */
    val next: LocalDate? = null,
    /** As stored; null for a new one. */
    val original: Recurring? = null,
) {
    /** Expense and Income have separate categories, so another kind needs a new choice. */
    fun withKind(kind: Kind): RecurringState = if (kind == this.kind) this else copy(kind = kind, categoryId = null)

    fun withName(name: String): RecurringState = copy(name = noteText(name, MAX_RECURRING_NAME_LENGTH))

    /** Picking the date that is next anyway is no change. */
    fun withNext(date: LocalDate): RecurringState = copy(next = date.takeIf { it != original?.next })

    /** The next date as the form shows it; a new one starts [today]. */
    fun shownNext(today: LocalDate): LocalDate = next ?: original?.next ?: today

    /** The first thing that is missing before this can be saved. */
    fun missing(fractionDigits: Int): Missing? = when {
        input.toMinor(fractionDigits) == 0L -> Missing.AMOUNT
        name.isBlank() -> Missing.NAME
        categoryId == null -> Missing.CATEGORY
        else -> null
    }

    /** What to save, or null while something is [missing]. */
    fun toDraft(fractionDigits: Int, today: LocalDate): RecurringDraft? {
        if (categoryId == null || missing(fractionDigits) != null) return null
        val date = if (original == null) shownNext(today) else next
        return RecurringDraft(name.trim(), kind, input.toMinor(fractionDigits), categoryId, interval, date)
    }

    companion object {
        fun of(recurring: Recurring, fractionDigits: Int) = RecurringState(
            input = AmountInput.fromMinor(recurring.amount, fractionDigits),
            name = recurring.name,
            kind = recurring.kind,
            categoryId = recurring.categoryId,
            interval = recurring.interval,
            original = recurring,
        )
    }
}
