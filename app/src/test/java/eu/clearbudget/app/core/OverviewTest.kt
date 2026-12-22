package eu.clearbudget.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewTest {
    @Test fun largestFirstWithShareOfLargest() = assertEquals(
        listOf(OverviewRow(3, 400, null, 1f), OverviewRow(1, 100, 250, 0.25f)),
        overviewRows(listOf(1, 2, 3), mapOf(1L to 100L, 3L to 400L), mapOf(1L to 250L)),
    )

    @Test fun equalSumsKeepTheUsersOrder() =
        assertEquals(listOf(2L, 1L), overviewRows(listOf(2, 1), mapOf(1L to 5L, 2L to 5L), emptyMap()).map { it.categoryId })

    @Test fun budgetWithoutExpensesIsListedLast() = assertEquals(
        listOf(OverviewRow(2, 5, null, 1f), OverviewRow(1, 0, 250, 0f)),
        overviewRows(listOf(1, 2), mapOf(2L to 5L), mapOf(1L to 250L)),
    )

    @Test fun onlyBudgetsGiveEmptyBars() =
        assertEquals(0f, overviewRows(listOf(1), emptyMap(), mapOf(1L to 250L)).single().share)
}
