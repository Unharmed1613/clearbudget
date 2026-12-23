package eu.clearbudget.app.core

import eu.clearbudget.app.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DueReminderTest {
    private val today = d("2026-12-23")

    @Test fun alarmTodayOrTomorrow() {
        assertEquals(today.atTime(9, 0), nextReminderAt(today.atTime(8, 59)))
        assertEquals(today.plusDays(1).atTime(9, 0), nextReminderAt(today.atTime(9, 0)))
    }

    @Test fun remindsOnlyAboutSomethingNew() {
        assertFalse(isReminderDue(emptyList(), null, today))
        assertTrue(isReminderDue(listOf(d("2026-12-20")), null, today))
        assertTrue(isReminderDue(listOf(d("2026-12-20"), today), d("2026-12-22"), today))
        assertFalse(isReminderDue(listOf(d("2026-12-20")), d("2026-12-22"), today))
        assertFalse(isReminderDue(listOf(today), today, today))
    }

    @Test fun aClockSetBackDoesNotSilenceReminders() {
        assertTrue(isReminderDue(listOf(today), d("2030-01-01"), today))
        assertFalse(isReminderDue(listOf(d("2029-12-31")), d("2030-01-01"), today))
    }
}
