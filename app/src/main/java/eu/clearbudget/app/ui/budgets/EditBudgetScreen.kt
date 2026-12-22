package eu.clearbudget.app.ui.budgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.ui.AmountLine
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.SaveButton
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.entries.ChosenCurrency
import eu.clearbudget.app.ui.quick.Missing
import eu.clearbudget.app.ui.quick.NumberPad
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.theme.clearColors
import kotlinx.coroutines.flow.map

/** Sets or removes one budget from this month on, with the number pad of Quick entry. */
@Composable
fun EditBudgetScreen(onBack: () -> Unit, viewModel: EditBudgetViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val amountMissing by viewModel.amountMissing.collectAsStateWithLifecycle()
    val currency by remember(viewModel) { viewModel.currency.map(::ChosenCurrency) }.collectAsStateWithLifecycle(null)
    val done by viewModel.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) onBack() }
    val loaded = state
    Scaffold(
        containerColor = clearColors.page,
        topBar = {
            val name = when {
                loaded == null -> null
                loaded.category == null -> stringResource(R.string.total_budget)
                else -> categoryName(loaded.category)
            }
            ClearTopBar(
                name?.let { stringResource(R.string.budget_title, it) }.orEmpty(),
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (loaded?.hasBudget == true) {
                        IconButton(onClick = viewModel::remove) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_budget))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val chosen = currency ?: return@Scaffold
        val money = rememberMoneyFormat(chosen.code)
        LaunchedEffect(money.fractionDigits) { viewModel.load(money.fractionDigits) }
        val input = loaded?.input ?: return@Scaffold
        val amount: @Composable () -> Unit = { AmountLine(money.typed(input), input, if (amountMissing) Missing.AMOUNT else null) }
        val pad: @Composable (Modifier) -> Unit = { modifier ->
            NumberPad(
                money,
                onKey = { key -> viewModel.change { it.press(key, money.fractionDigits) } },
                onClear = { viewModel.change { AmountInput() } },
                modifier,
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { amount() }
                        SaveButton { viewModel.save(money) }
                    }
                    pad(Modifier.weight(0.8f).fillMaxHeight())
                }
            } else {
                val padHeight = (maxHeight * 0.4f).coerceIn(192.dp, 300.dp)
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { amount() }
                    pad(Modifier.height(padHeight).fillMaxWidth())
                    SaveButton { viewModel.save(money) }
                }
            }
        }
    }
}
