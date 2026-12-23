package eu.clearbudget.app.ui.recurring

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.d
import eu.clearbudget.app.data.Recurring
import eu.clearbudget.app.ui.quick.Missing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecurringStateTest {
    private val stored = Recurring(5, "Miete", Kind.EXPENSE, 85_000, 3, Interval.MONTHLY, d("2027-01-31"), d("2027-01-31"))
    private val form = RecurringState(AmountInput("850"), "Miete", Kind.EXPENSE, 3, Interval.MONTHLY, original = stored)
    private val today = d("2027-02-01")

    @Test fun onlyAPickedDateIsSent() {
        assertEquals(d("2027-02-28"), form.shownNext(today))
        assertNull(form.copy(input = AmountInput("900")).toDraft(2, today)!!.next)
        assertNull(form.copy(interval = Interval.YEARLY).toDraft(2, today)!!.next)
        assertEquals(d("2027-03-01"), form.withNext(d("2027-03-01")).toDraft(2, today)!!.next)
        assertNull(form.withNext(d("2027-02-28")).toDraft(2, today)!!.next)
    }

    /** The form was left open or restored while a date became due. */
    @Test fun aDateThatMovedOnIsNotSentBack() {
        val later = form.copy(original = stored.copy(generatedThrough = d("2027-02-28")))
        assertEquals(d("2027-03-31"), later.shownNext(d("2027-02-28")))
        assertNull(later.toDraft(2, d("2027-02-28"))!!.next)
    }

    @Test fun aNewOneIsDueOnTheDayItIsSaved() {
        val new = form.copy(original = null)
        assertEquals(today, new.shownNext(today))
        assertEquals(today.plusDays(1), new.toDraft(2, today.plusDays(1))!!.next)
        assertEquals(d("2027-03-01"), new.withNext(d("2027-03-01")).toDraft(2, today)!!.next)
    }

    @Test fun saysWhatIsMissing() {
        val empty = RecurringState()
        assertEquals(Missing.AMOUNT, empty.missing(2))
        assertEquals(Missing.NAME, empty.copy(input = AmountInput("5"), name = "  ").missing(2))
        assertEquals(Missing.CATEGORY, form.withKind(Kind.INCOME).missing(2))
        assertNull(form.missing(2))
        assertNull(empty.toDraft(2, today))
    }

    @Test fun namesAreTrimmedAndLimited() {
        assertEquals("Miete", form.withName(" Miete ").toDraft(2, today)!!.name)
        assertEquals(MAX_RECURRING_NAME_LENGTH, form.withName("x".repeat(99)).name.length)
    }
}
