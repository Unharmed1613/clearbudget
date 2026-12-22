package eu.clearbudget.app.ui.overview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.currentLocale
import eu.clearbudget.app.ui.entries.EntryDays
import eu.clearbudget.app.ui.monthName
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular

/** The Entries behind one sum of the overview. */
@Composable
fun CategoryEntriesScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, viewModel: CategoryEntriesViewModel = viewModel()) {
    val c = clearColors
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val today = rememberToday()
    Scaffold(
        containerColor = c.page,
        topBar = {
            ClearTopBar(loaded?.category?.let { categoryName(it) }.orEmpty(), navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val money = rememberMoneyFormat(data.chosenCurrency)
        EntryDays(
            days = data.days,
            categories = listOfNotNull(data.category).associateBy { it.id },
            money = money,
            today = today,
            onOpen = onOpen,
            modifier = Modifier.padding(padding),
            top = {
                item(key = "head") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) { }) {
                        Text(monthName(viewModel.month, currentLocale()), style = MaterialTheme.typography.bodyLarge, color = c.body)
                        Text(money.format(data.sum), style = MaterialTheme.typography.headlineMedium.tabular(), color = c.heading)
                    }
                }
                // After the last Entry was deleted, moved to another day or category.
                if (data.days.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.no_entries_in_month),
                            style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center), color = c.body,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
            },
        )
    }
}
