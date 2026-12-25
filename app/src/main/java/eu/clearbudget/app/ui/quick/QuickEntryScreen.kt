package eu.clearbudget.app.ui.quick

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.EntryForm
import eu.clearbudget.app.ui.EntryFormActions
import eu.clearbudget.app.ui.budgetColor
import eu.clearbudget.app.ui.budgetText
import eu.clearbudget.app.ui.receipt.ReceiptField
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors

/** The screen the app opens on: type an amount, tap a category, saved. */
@Composable
fun QuickEntryScreen(
    onDue: () -> Unit,
    menu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuickEntryViewModel = viewModel(),
) {
    val today = rememberToday()
    LaunchedEffect(today) { viewModel.setToday(today) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    // A few milliseconds after the start; the page colour is already there.
    val data = loaded ?: return Box(modifier.fillMaxSize())
    val money = rememberMoneyFormat(data.chosenCurrency)
    EntryForm(
        money = money,
        input = state.input,
        date = state.date,
        today = today,
        kind = state.kind,
        note = state.note,
        categories = data.categories,
        selectedCategoryId = state.selectedCategoryId.takeIf { data.saveWithButton },
        missing = missing,
        tapSaves = !data.saveWithButton,
        actions = EntryFormActions(
            onKey = { viewModel.onKey(it, money.fractionDigits) },
            onClear = viewModel::onClear,
            onDate = viewModel::onDate,
            onKind = viewModel::onKind,
            onNote = viewModel::onNote,
            onCategory = { viewModel.onCategory(it, money) },
            onSave = if (data.saveWithButton) ({ viewModel.onSave(money) }) else null,
        ),
        modifier = modifier,
        receipt = ReceiptField(state.receipt, viewModel::onReceipt),
        header = {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    data.totalBudget?.let { budgetText(data.spent, it, money, full = false) }
                        ?: stringResource(R.string.spent_this_month, money.format(data.spent)),
                    style = MaterialTheme.typography.titleMedium,
                    color = data.totalBudget?.let { budgetColor(data.spent, it) } ?: clearColors.heading,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (data.dueCount > 0) {
                    val showDue = stringResource(R.string.show_due)
                    TextButton(
                        onClick = onDue,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { onClick(showDue) { onDue(); true } },
                    ) { Text(pluralStringResource(R.plurals.due_count, data.dueCount, data.dueCount), maxLines = 1) }
                }
                menu()
            }
        },
    )
}
