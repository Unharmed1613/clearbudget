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
    val next: LocalDate,
    /** As stored; null for a new one. */
    val original: Recurring? = null,
) {
    /** Expense and Income have separate categories, so another kind needs a new choice. */
    fun withKind(kind: Kind): RecurringState = if (kind == this.kind) this else copy(kind = kind, categoryId = null)

    fun withName(name: String): RecurringState = copy(name = noteText(name, MAX_RECURRING_NAME_LENGTH))

    /** The first thing that is missing before this can be saved. */
    fun missing(fractionDigits: Int): Missing? = when {
        input.toMinor(fractionDigits) == 0L -> Missing.AMOUNT
        name.isBlank() -> Missing.NAME
        categoryId == null -> Missing.CATEGORY
        else -> null
    }

    /** What to save, or null while something is [missing]. */
    fun toDraft(fractionDigits: Int): RecurringDraft? {
        if (categoryId == null || missing(fractionDigits) != null) return null
        val datesChanged = original == null || next != original.next || interval != original.interval
        return RecurringDraft(name.trim(), kind, input.toMinor(fractionDigits), categoryId, interval, next.takeIf { datesChanged })
    }

    companion object {
        fun of(recurring: Recurring, fractionDigits: Int) = RecurringState(
            input = AmountInput.fromMinor(recurring.amount, fractionDigits),
            name = recurring.name,
            kind = recurring.kind,
            categoryId = recurring.categoryId,
            interval = recurring.interval,
            next = recurring.next,
            original = recurring,
        )
    }
}
