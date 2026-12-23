package eu.clearbudget.app.core

import eu.clearbudget.app.d
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceTest {
    private fun dates(vararg text: String) = text.map(::d)

    @Test fun the31stFallsOnTheLastDayOfShortMonths() = assertEquals(
        dates("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"),
        occurrences(d("2027-01-31"), Interval.MONTHLY, null, d("2027-05-30")),
    )

    @Test fun leapYears() {
        assertEquals(dates("2028-02-29"), occurrences(d("2028-01-31"), Interval.MONTHLY, d("2028-01-31"), d("2028-03-30")))
        assertEquals(
            dates("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            occurrences(d("2028-02-29"), Interval.YEARLY, null, d("2032-12-31")),
        )
    }

    @Test fun otherIntervals() {
        assertEquals(dates("2026-12-23", "2026-12-30", "2027-01-06"), occurrences(d("2026-12-23"), Interval.WEEKLY, null, d("2027-01-12")))
        assertEquals(dates("2026-11-30", "2027-02-28", "2027-05-30"), occurrences(d("2026-11-30"), Interval.QUARTERLY, null, d("2027-05-30")))
        assertEquals(dates("2026-08-31", "2027-02-28", "2027-08-31"), occurrences(d("2026-08-31"), Interval.HALF_YEARLY, null, d("2027-08-31")))
    }

    @Test fun threeMissedMonthsAreThreeDates() = assertEquals(
        dates("2027-01-31", "2027-02-28", "2027-03-31"),
        occurrences(d("2026-12-31"), Interval.MONTHLY, d("2026-12-31"), d("2027-03-31")),
    )

    @Test fun nothingBeforeTheAnchorOrWhenAlreadyDone() {
        assertEquals(emptyList<LocalDate>(), occurrences(d("2027-01-31"), Interval.MONTHLY, null, d("2027-01-30")))
        assertEquals(emptyList<LocalDate>(), occurrences(d("2027-01-31"), Interval.MONTHLY, d("2027-02-28"), d("2027-02-28")))
    }

    @Test fun nextDate() {
        assertEquals(d("2027-01-31"), nextOccurrence(d("2027-01-31"), Interval.MONTHLY, null))
        assertEquals(d("2027-01-31"), nextOccurrence(d("2027-01-31"), Interval.MONTHLY, d("2026-12-23")))
        assertEquals(d("2027-03-31"), nextOccurrence(d("2027-01-31"), Interval.MONTHLY, d("2027-02-28")))
    }
}
