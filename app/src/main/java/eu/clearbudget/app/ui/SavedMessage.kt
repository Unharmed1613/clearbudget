package eu.clearbudget.app.ui

import androidx.compose.ui.res.stringResource
import eu.clearbudget.app.R
import eu.clearbudget.app.core.CategoryUse
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/**
 * Says that [entry] was saved and, for an Expense of this month, what is left of its category.
 * Call it after saving. A budget that cannot be read is left out: the Entry is stored, so this must not look like a failure.
 */
suspend fun savedMessage(
    repository: BudgetRepository,
    entry: Entry,
    category: Category?,
    money: MoneyFormat,
    today: LocalDate,
    undo: suspend () -> Unit,
): Message {
    val month = budgetMonthOf(today, MONTH_START)
    val counts = entry.kind == Kind.EXPENSE && entry.date >= month.start && entry.date < month.endExclusive
    val use: CategoryUse? = if (!counts) null else try {
        repository.useOf(entry.categoryId, month)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    val amount = money.format(entry.amount)
    return Message({
        val name = category?.let { categoryName(it) }.orEmpty()
        when {
            use == null -> stringResource(R.string.saved_as, amount, name)
            use.spent > use.budget -> stringResource(R.string.saved_over, amount, name, money.format(use.spent - use.budget))
            else -> stringResource(R.string.saved_left, amount, name, money.format(use.budget - use.spent))
        }
    }, undo = undo)
}
