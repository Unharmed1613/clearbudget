package eu.clearbudget.app.ui.quick

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Entry
import java.time.LocalDate

const val MAX_NOTE_LENGTH = 200

/** [text] as a note or name: one line, at most [maxLength] characters, never ending in half an emoji. */
fun noteText(text: String, maxLength: Int = MAX_NOTE_LENGTH): String {
    val line = text.replace('\n', ' ').take(maxLength)
    return if (line.lastOrNull()?.isHighSurrogate() == true) line.dropLast(1) else line
}

/** What is typed and chosen on the Quick entry screen before it is saved. */
data class QuickEntryState(
    val input: AmountInput = AmountInput(),
    /** Null means today, resolved when saving, so an app left open past midnight stays right. */
    val date: LocalDate? = null,
    val kind: Kind = Kind.EXPENSE,
    val note: String = "",
    /** File name of the photo. */
    val receipt: String? = null,
    /** Only used with the save button. */
    val selectedCategoryId: Long? = null,
) {
    /** True while there is nothing the user would miss. */
    val isUntouched: Boolean get() = copy(selectedCategoryId = null) == QuickEntryState()

    /** Expense and Income have separate categories, so another kind needs a new choice. */
    fun withKind(kind: Kind): QuickEntryState = if (kind == this.kind) this else copy(kind = kind, selectedCategoryId = null)

    fun withNote(note: String): QuickEntryState = copy(note = noteText(note))

    /** The Entry to save, or null if the amount is 0. */
    fun toEntry(categoryId: Long, fractionDigits: Int, today: LocalDate, now: Long): Entry? {
        val amount = input.toMinor(fractionDigits)
        if (amount == 0L) return null
        return Entry(
            kind = kind, amount = amount, categoryId = categoryId, date = date ?: today,
            note = note.trim().ifEmpty { null }, receiptFile = receipt, createdAt = now,
        )
    }
}

/** Brings the [saved] input back, unless the user has already started the next one. */
fun stateAfterUndo(current: QuickEntryState, saved: QuickEntryState): QuickEntryState =
    if (current.isUntouched) saved else current

/** Tells the second tap of a double tap, so that it saves once. Only a tap that saved starts the time. */
class TapGuard(val windowMillis: Long = 500) {
    private var savedAt: Long? = null

    fun saved(now: Long) { savedAt = now }

    fun isRepeat(now: Long): Boolean = savedAt?.let { now - it in 0 until windowMillis } == true
}
