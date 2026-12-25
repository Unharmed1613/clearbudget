package eu.clearbudget.app.ui.entries

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.EntryForm
import eu.clearbudget.app.ui.EntryFormActions
import eu.clearbudget.app.ui.quick.noteText
import eu.clearbudget.app.ui.receipt.ReceiptField
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors

/** Changes or deletes one Entry, or changes and adds a Due entry, with the same parts as Quick entry. */
@Composable
fun EditEntryScreen(onBack: () -> Unit, viewModel: EditEntryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) onBack() }
    Scaffold(
        containerColor = clearColors.page,
        topBar = {
            ClearTopBar(
                stringResource(if (viewModel.isDue) R.string.add_due_entry else R.string.edit_entry),
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (!viewModel.isDue) {
                        IconButton(onClick = viewModel::delete) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val chosen = currency ?: return@Scaffold
        val money = rememberMoneyFormat(chosen.code)
        LaunchedEffect(money.fractionDigits) { viewModel.load(money.fractionDigits) }
        val form = state ?: return@Scaffold
        EntryForm(
            money = money,
            input = form.input,
            date = form.date,
            today = rememberToday(),
            kind = form.kind,
            note = form.note,
            categories = categories,
            selectedCategoryId = form.categoryId,
            missing = missing,
            tapSaves = false,
            actions = EntryFormActions(
                onKey = { key -> viewModel.change { it.copy(input = it.input.press(key, money.fractionDigits)) } },
                onClear = { viewModel.change { it.copy(input = AmountInput()) } },
                onDate = { date -> viewModel.change { it.copy(date = date) } },
                onKind = { kind -> viewModel.change { it.withKind(kind) } },
                onNote = { note -> viewModel.change { it.copy(note = noteText(note)) } },
                onCategory = { category -> viewModel.change { it.copy(categoryId = category.id) } },
                onSave = { viewModel.save(money) },
            ),
            modifier = Modifier.padding(padding),
            receipt = ReceiptField(form.receipt, viewModel::onReceipt),
            saveLabel = if (viewModel.isDue) R.string.due_add else R.string.save,
        )
    }
}
