package eu.clearbudget.app.ui.due

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Due
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.NameAndAmount
import eu.clearbudget.app.ui.dayName
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import java.time.LocalDate

/** Everything that is due, oldest first; each one is added, changed or skipped by hand (ADR 0002). */
@Composable
fun DueScreen(onBack: () -> Unit, onChange: (Long) -> Unit, viewModel: DueViewModel = viewModel()) {
    val c = clearColors
    val today = rememberToday()
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.due_title), navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val money = rememberMoneyFormat(data.chosenCurrency)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Room at the end, so that "Undo" never covers the last buttons.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (data.due.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.nothing_due),
                        style = MaterialTheme.typography.bodyLarge, color = c.body, modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                    )
                }
            }
            items(data.due, key = { it.id }) { due ->
                val category = data.categories[due.categoryId]
                DueCard(
                    due, category, money, today,
                    onAdd = { viewModel.add(due, category, money) },
                    onChange = { onChange(due.id) },
                    onSkip = { viewModel.skip(due) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun DueCard(
    due: Due,
    category: Category?,
    money: MoneyFormat,
    today: LocalDate,
    onAdd: () -> Unit,
    onChange: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier,
) {
    val c = clearColors
    val day = dayName(due.date, today)
    val add = stringResource(R.string.due_add)
    val change = stringResource(R.string.due_change)
    val skip = stringResource(R.string.due_skip)

    /** Tells the same buttons of several rows apart when TalkBack reads them. */
    fun spoken(action: String) = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$action, ${due.name}, $day" }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.raised).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
            if (category != null) CategoryBadge(category.color, category.symbol, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val amount = money.format(due.amount)
                NameAndAmount(due.name, if (due.kind == Kind.INCOME) "+$amount" else amount)
                Text(day, style = MaterialTheme.typography.bodyMedium, color = c.body)
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = onAdd, modifier = spoken(add)) { Text(add) }
            TextButton(onClick = onChange, modifier = spoken(change)) { Text(change) }
            TextButton(onClick = onSkip, modifier = spoken(skip)) { Text(skip) }
        }
    }
}
