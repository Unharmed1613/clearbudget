package eu.clearbudget.app.ui.quick

import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.d
import eu.clearbudget.app.type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickEntryStateTest {
    private val today = d("2026-12-22")
    private val typed = QuickEntryState(input = type("12.50", 2))
    private val next = QuickEntryState(input = type("7", 2))

    @Test fun zeroIsNotSaved() = assertNull(QuickEntryState().toEntry(1, 2, today, 0))
    @Test fun nullDateIsTheDayOfSaving() = assertEquals(d("2026-12-23"), typed.toEntry(1, 2, d("2026-12-23"), 0)!!.date)
    @Test fun chosenDateIsKept() = assertEquals(d("2026-12-01"), typed.copy(date = d("2026-12-01")).toEntry(1, 2, today, 0)!!.date)
    @Test fun receiptGoesIntoTheEntry() = assertEquals("a.jpg", typed.copy(receipt = "a.jpg").toEntry(1, 2, today, 0)!!.receiptFile)
    @Test fun aReceiptAloneIsNotUntouched() = assertFalse(QuickEntryState(receipt = "a.jpg").isUntouched)
    @Test fun anotherKindKeepsTheReceipt() = assertEquals("a.jpg", typed.copy(receipt = "a.jpg").withKind(Kind.INCOME).receipt)
    @Test fun blankNoteIsStoredAsNull() = assertNull(typed.withNote("  ").toEntry(1, 2, today, 0)!!.note)
    @Test fun noteIsOneLineOf200() {
        val note = typed.withNote("a\n".repeat(300)).note
        assertEquals(200, note.length)
        assertFalse('\n' in note)
    }
    @Test fun longNoteDoesNotCutAnEmojiInHalf() = assertEquals("a".repeat(199), typed.withNote("a".repeat(199) + "\uD83D\uDE00").note)
    @Test fun changingKindClearsCategory() = assertNull(typed.copy(selectedCategoryId = 4).withKind(Kind.INCOME).selectedCategoryId)
    @Test fun undoBringsInputBack() = assertEquals(typed, stateAfterUndo(QuickEntryState(), typed))
    @Test fun undoKeepsNewInput() = assertEquals(next, stateAfterUndo(next, typed))
    @Test fun undoBringsInputBackWhenOnlyACategoryIsMarked() =
        assertEquals(typed, stateAfterUndo(QuickEntryState(selectedCategoryId = 3), typed))
    @Test fun tapRightAfterSavingIsARepeat() {
        val guard = TapGuard()
        assertFalse(guard.isRepeat(1000))
        assertFalse("only saving counts", guard.isRepeat(1100))
        guard.saved(1100)
        assertTrue(guard.isRepeat(1400))
        assertFalse(guard.isRepeat(1600))
    }

    @Test fun entryTakesEverythingOver() {
        val entry = typed.withKind(Kind.INCOME).withNote(" Bonus ").toEntry(11, 2, today, 99)!!
        assertEquals(Kind.INCOME, entry.kind)
        assertEquals(1250L, entry.amount)
        assertEquals(11L, entry.categoryId)
        assertEquals("Bonus", entry.note)
        assertEquals(99L, entry.createdAt)
    }
}
