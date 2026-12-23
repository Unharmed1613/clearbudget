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
    private val form = RecurringState(AmountInput("850"), "Miete", Kind.EXPENSE, 3, Interval.MONTHLY, next = stored.next, original = stored)

    @Test fun unchangedDatesAreNotSentAgain() {
        assertEquals(d("2027-02-28"), form.next)
        assertNull(form.copy(input = AmountInput("900")).toDraft(2)!!.next)
        assertEquals(d("2027-02-28"), form.copy(interval = Interval.YEARLY).toDraft(2)!!.next)
        assertEquals(d("2027-03-01"), form.copy(next = d("2027-03-01")).toDraft(2)!!.next)
        assertEquals(d("2027-02-28"), form.copy(original = null).toDraft(2)!!.next)
    }

    @Test fun saysWhatIsMissing() {
        val empty = RecurringState(next = d("2026-12-23"))
        assertEquals(Missing.AMOUNT, empty.missing(2))
        assertEquals(Missing.NAME, empty.copy(input = AmountInput("5"), name = "  ").missing(2))
        assertEquals(Missing.CATEGORY, form.withKind(Kind.INCOME).missing(2))
        assertNull(form.missing(2))
        assertNull(empty.toDraft(2))
    }

    @Test fun namesAreTrimmedAndLimited() {
        assertEquals("Miete", form.withName(" Miete ").toDraft(2)!!.name)
        assertEquals(MAX_RECURRING_NAME_LENGTH, form.withName("x".repeat(99)).name.length)
    }
}
