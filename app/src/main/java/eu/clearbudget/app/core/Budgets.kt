package eu.clearbudget.app.core

import java.time.LocalDate

/** From [validFrom] on the budget is [amount]; null = no budget any more. [categoryId] null = Total budget. */
data class BudgetChange(val categoryId: Long?, val amount: Long?, val validFrom: LocalDate)

/** The budgets of one month: the Total budget and the Category budgets, each optional. */
data class Budgets(val total: Long? = null, val byCategory: Map<Long, Long> = emptyMap()) {
    val categoriesTotal: Long get() = byCategory.values.sum()

    /** Only worth a hint: the two kinds of budget are independent of each other. */
    val exceedTotal: Boolean get() = total != null && categoriesTotal > total
}

/** What was [spent] of a Category budget. */
data class CategoryUse(val spent: Long, val budget: Long)

/**
 * The budgets that apply in [month]: for each category the latest change that begins before the month
 * ends, so a budget also survives a Budget month that starts on another day.
 */
fun budgetsIn(month: BudgetMonth, changes: List<BudgetChange>): Budgets {
    val latest = changes.filter { it.validFrom < month.endExclusive }
        .groupBy { it.categoryId }
        .mapValues { (_, list) -> list.maxBy { it.validFrom }.amount }
    val byCategory = buildMap {
        for ((id, amount) in latest) if (id != null && amount != null) put(id, amount)
    }
    return Budgets(latest[null], byCategory)
}
