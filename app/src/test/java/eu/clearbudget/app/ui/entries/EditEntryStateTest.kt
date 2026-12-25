package eu.clearbudget.app.ui.entries

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.d
import eu.clearbudget.app.data.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditEntryStateTest {
    private val e = Entry(7, Kind.EXPENSE, 1250, 3, d("2026-12-20"), "Market", "a.jpg", 77)

    @Test fun unchangedEntryRoundTrips() {
        assertEquals(e, EditEntryState.of(e, 2).toEntry(2))
        assertEquals(e.copy(note = null), EditEntryState.of(e.copy(note = null), 2).toEntry(2))
    }

    @Test fun changingKindNeedsNewCategory() {
        val changed = EditEntryState.of(e, 2).withKind(Kind.INCOME)
        assertNull(changed.categoryId)
        assertNull(changed.toEntry(2))
        assertEquals(Kind.INCOME, changed.copy(categoryId = 11).toEntry(2)!!.kind)
    }

    @Test fun choosingTheSameKindKeepsTheCategory() = assertEquals(3L, EditEntryState.of(e, 2).withKind(Kind.EXPENSE).categoryId)

    @Test fun receiptGoesIntoTheEntry() {
        val form = EditEntryState.of(e, 2)
        assertEquals("a.jpg", form.receipt)
        assertEquals("b.jpg", form.copy(receipt = "b.jpg").toEntry(2)!!.receiptFile)
        assertNull(form.copy(receipt = null).toEntry(2)!!.receiptFile)
        assertEquals("a.jpg", form.withKind(Kind.INCOME).receipt)
    }

    @Test fun zeroAmountCannotBeSaved() = assertNull(EditEntryState.of(e, 2).copy(input = AmountInput()).toEntry(2))
}
