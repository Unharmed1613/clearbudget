package eu.clearbudget.app.core

/** One category in the overview; [share] is its [amount] relative to the largest one, for the length of the bar. */
data class OverviewRow(val categoryId: Long, val amount: Long, val budget: Long?, val share: Float)

/**
 * The categories that have Entries or a budget, largest sum first.
 *
 * @param order category ids of one kind in the user's order, which decides between equal sums
 */
fun overviewRows(order: List<Long>, sums: Map<Long, Long>, budgets: Map<Long, Long>): List<OverviewRow> {
    val largest = order.maxOfOrNull { sums[it] ?: 0 } ?: 0
    return order.filter { it in sums || it in budgets }
        .map { id ->
            val amount = sums[id] ?: 0
            OverviewRow(id, amount, budgets[id], if (largest == 0L) 0f else (amount.toDouble() / largest).toFloat())
        }
        .sortedByDescending { it.amount }
}
