package eu.clearbudget.app.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.groupShape
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular

/** The Total budget and the budget of every Expense category. [onOpen] gets the category id, 0 for the Total budget. */
@Composable
fun BudgetsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, viewModel: BudgetsViewModel = viewModel()) {
    val c = clearColors
    val today = rememberToday()
    LaunchedEffect(today) { viewModel.setToday(today) }
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.menu_budgets), navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val money = rememberMoneyFormat(data.chosenCurrency)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item(key = "info") {
                Text(
                    stringResource(R.string.budgets_from_now),
                    style = MaterialTheme.typography.bodyMedium, color = c.body,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            item(key = "total") {
                BudgetRow(stringResource(R.string.total_budget), null, data.budgets.total, money, groupShape(0, 1)) { onOpen(0) }
            }
            item(key = "hint") {
                if (data.budgets.exceedTotal) {
                    Text(
                        stringResource(R.string.budgets_exceed_total, money.format(data.budgets.categoriesTotal)),
                        style = MaterialTheme.typography.bodyMedium, color = c.heading,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            itemsIndexed(data.categories, key = { _, category -> category.id }) { index, category ->
                BudgetRow(
                    categoryName(category), category, data.budgets.byCategory[category.id], money,
                    groupShape(index, data.categories.size),
                ) { onOpen(category.id) }
            }
        }
    }
}

@Composable
private fun BudgetRow(name: String, category: Category?, budget: Long?, money: MoneyFormat, shape: Shape, onClick: () -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.raised)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (category != null) {
            CategoryBadge(category.color, category.symbol, 36.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            name, style = MaterialTheme.typography.bodyLarge, color = c.heading,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            budget?.let(money::format) ?: stringResource(R.string.no_budget),
            style = MaterialTheme.typography.bodyLarge.tabular(), color = if (budget == null) c.body else c.heading, maxLines = 1,
        )
    }
}
