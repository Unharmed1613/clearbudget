package eu.clearbudget.app.ui.recurring

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import eu.clearbudget.app.reminders.NotificationPermission
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.EntryForm
import eu.clearbudget.app.ui.EntryFormActions
import eu.clearbudget.app.ui.RecurringFields
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors

/** Adds, changes or deletes one Recurring entry, with the same parts as Quick entry. */
@Composable
fun EditRecurringScreen(onBack: () -> Unit, viewModel: EditRecurringViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) onBack() }
    val askPermission by viewModel.askPermission.collectAsStateWithLifecycle()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.permissionAnswered() }
    LaunchedEffect(askPermission) {
        if (askPermission) {
            viewModel.permissionRequested()
            NotificationPermission.name?.let(request::launch) ?: viewModel.permissionAnswered()
        }
    }
    Scaffold(
        containerColor = clearColors.page,
        topBar = {
            ClearTopBar(
                stringResource(if (viewModel.isNew) R.string.new_recurring else R.string.edit_recurring),
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (!viewModel.isNew) {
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
        val today = rememberToday()
        EntryForm(
            money = money,
            input = form.input,
            date = form.shownNext(today),
            today = today,
            kind = form.kind,
            note = "",
            categories = categories,
            selectedCategoryId = form.categoryId,
            missing = missing,
            tapSaves = false,
            actions = EntryFormActions(
                onKey = { key -> viewModel.change { it.copy(input = it.input.press(key, money.fractionDigits)) } },
                onClear = { viewModel.change { it.copy(input = AmountInput()) } },
                onDate = { date -> viewModel.change { it.withNext(date) } },
                onKind = { kind -> viewModel.change { it.withKind(kind) } },
                onNote = {},
                onCategory = { category -> viewModel.change { it.copy(categoryId = category.id) } },
                onSave = { viewModel.save(money) },
            ),
            modifier = Modifier.padding(padding),
            recurring = RecurringFields(
                name = form.name,
                interval = form.interval,
                onName = { name -> viewModel.change { it.withName(name) } },
                onInterval = { interval -> viewModel.change { it.copy(interval = interval) } },
            ),
            earliestDate = today,
        )
    }
}
