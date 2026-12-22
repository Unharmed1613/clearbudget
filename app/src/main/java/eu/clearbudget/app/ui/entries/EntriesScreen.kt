package eu.clearbudget.app.ui.entries

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors

/** All Entries by day, newest first. */
@Composable
fun EntriesScreen(onOpen: (Long) -> Unit, menu: @Composable () -> Unit, viewModel: EntriesViewModel = viewModel()) {
    val c = clearColors
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val today = rememberToday()
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.tab_entries), actions = { menu() }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        if (data.days.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_entries), style = MaterialTheme.typography.titleMedium, color = c.body)
            }
            return@Scaffold
        }
        val money = rememberMoneyFormat(data.chosenCurrency)
        EntryDays(data.days, data.categories, money, today, onOpen, Modifier.padding(padding))
    }
}
