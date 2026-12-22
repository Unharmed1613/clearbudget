package eu.clearbudget.app.core

import eu.clearbudget.app.d
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DayGroupsTest {
    private data class Row(val name: String, val date: LocalDate, val kind: Kind, val amount: Long)

    private fun group(vararg rows: Row) = groupByDay(rows.toList(), Row::date, Row::kind, Row::amount)

    @Test fun newestDayFirstAndOrderWithinDayKept() {
        val groups = group(
            Row("a", d("2026-12-20"), Kind.EXPENSE, 100),
            Row("b", d("2026-12-22"), Kind.EXPENSE, 200),
            Row("c", d("2026-12-20"), Kind.EXPENSE, 300),
        )
        assertEquals(listOf(d("2026-12-22"), d("2026-12-20")), groups.map { it.date })
        assertEquals(listOf("a", "c"), groups[1].entries.map { it.name })
        assertEquals(400L, groups[1].expenses)
    }

    @Test fun incomeDoesNotCountAsExpense() {
        val day = group(Row("a", d("2026-12-20"), Kind.INCOME, 5000), Row("b", d("2026-12-20"), Kind.EXPENSE, 200)).single()
        assertEquals(200L, day.expenses)
        assertEquals(2, day.entries.size)
    }
}
