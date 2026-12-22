package eu.clearbudget.app.core

import eu.clearbudget.app.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntrySearchTest {
    private fun amount(query: String, digits: Int = 2) = amountQuery(query, "€", digits)

    @Test fun readsAmountsWithCommaOrPoint() {
        assertEquals("12", amount("12"))
        assertEquals("12.5", amount("12,5"))
        assertEquals("12.50", amount("12.50"))
        assertEquals("12.", amount("12,"))
        assertEquals("1234", amount("1.234"))
        assertEquals("1234.50", amount("1.234,50\u00a0€"))
        assertEquals("1234.50", amount("1,234.50"))
        assertEquals("1050", amount("1.050", digits = 0))
        assertEquals("0.50", amount(",50"))
    }

    @Test fun textIsNoAmount() {
        assertNull(amount("Rewe 24"))
        assertNull(amount(""))
        assertNull(amount(","))
    }

    private fun found(query: String, name: String = "Lebensmittel", note: String? = "Café am Markt", amount: Long = 1250) =
        EntrySearch(query, "€", 2).matches(name, note, amount)

    @Test fun findsCategoryNoteAndAmount() {
        for (query in listOf("", "  ", "lebens", "CAFE", "café ", "12", "12,5", "12,50 €")) assertTrue(query, found(query))
        for (query in listOf("Verkehr", "2,50", "125", "13")) assertFalse(query, found(query))
    }

    @Test fun entryWithoutNote() = assertFalse(found("Markt", note = null))

    @Test fun periods() {
        val today = d("2026-12-22")
        assertTrue(Period.All.contains(d("2020-01-01"), today, 1))
        assertTrue(Period.ThisMonth.contains(d("2026-12-31"), today, 1))
        assertFalse(Period.ThisMonth.contains(d("2027-01-01"), today, 1))
        assertTrue(Period.LastMonth.contains(d("2026-11-30"), today, 1))
        assertFalse(Period.LastMonth.contains(d("2026-12-01"), today, 1))
        val range = Period.Range(d("2026-12-01"), d("2026-12-24"))
        assertTrue(range.contains(d("2026-12-01"), today, 1) && range.contains(d("2026-12-24"), today, 1))
        assertFalse(range.contains(d("2026-12-25"), today, 1))
    }

    @Test fun deletedCategoryLeavesTheFilter() {
        assertEquals(EntryFilter(setOf(2)), EntryFilter(setOf(1, 2)).withExisting(setOf(2, 3)))
        assertFalse(EntryFilter(setOf(1)).withExisting(setOf(2)).isActive)
    }
}
