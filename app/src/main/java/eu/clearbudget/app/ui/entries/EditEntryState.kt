package eu.clearbudget.app.ui.entries

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Entry
import java.time.LocalDate

/** The form for an existing Entry; what the form does not show is kept from [original]. */
data class EditEntryState(
    val original: Entry,
    val input: AmountInput,
    val kind: Kind,
    val categoryId: Long?,
    val date: LocalDate,
    val note: String,
    /** File name of the photo. */
    val receipt: String? = null,
) {
    /** Expense and Income have separate categories, so another kind needs a new choice. */
    fun withKind(kind: Kind): EditEntryState = if (kind == this.kind) this else copy(kind = kind, categoryId = null)

    /** The changed Entry, or null if the amount is 0 or the Category is missing. */
    fun toEntry(fractionDigits: Int): Entry? {
        val amount = input.toMinor(fractionDigits)
        if (amount == 0L || categoryId == null) return null
        return original.copy(
            kind = kind, amount = amount, categoryId = categoryId, date = date, note = note.trim().ifEmpty { null },
            receiptFile = receipt,
        )
    }

    companion object {
        fun of(entry: Entry, fractionDigits: Int) = EditEntryState(
            original = entry,
            input = AmountInput.fromMinor(entry.amount, fractionDigits),
            kind = entry.kind,
            categoryId = entry.categoryId,
            date = entry.date,
            note = entry.note.orEmpty(),
            receipt = entry.receiptFile,
        )
    }
}
