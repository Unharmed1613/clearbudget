package eu.clearbudget.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.theme.clearColors

/** "312,00 € left" or "87,00 € over budget"; with [full] also "of 1.000,00 €". */
@Composable
fun budgetText(spent: Long, budget: Long, money: MoneyFormat, full: Boolean): String {
    val over = spent > budget
    val difference = money.format(if (over) spent - budget else budget - spent)
    return if (full) {
        stringResource(if (over) R.string.budget_over_of else R.string.budget_left_of, difference, money.format(budget))
    } else {
        stringResource(if (over) R.string.budget_over else R.string.budget_left, difference)
    }
}

/** Overspending is also said in words, never by colour alone. */
@Composable
fun budgetColor(spent: Long, budget: Long): Color = if (spent > budget) clearColors.error else clearColors.heading
