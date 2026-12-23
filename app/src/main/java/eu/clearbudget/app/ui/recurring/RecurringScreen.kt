package eu.clearbudget.app.ui.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Recurring
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.NameAndAmount
import eu.clearbudget.app.ui.NotificationHint
import eu.clearbudget.app.ui.groupShape
import eu.clearbudget.app.ui.intervalName
import eu.clearbudget.app.ui.rememberDateFormats
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import java.time.LocalDate

/** The Recurring entries, the next one due first. [onOpen] gets the id, 0 for a new one. */
@Composable
fun RecurringScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, viewModel: RecurringViewModel = viewModel()) {
    val c = clearColors
    val today = rememberToday()
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.menu_recurring), navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val money = rememberMoneyFormat(data.chosenCurrency)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Room at the end, so that "Undo" never covers the button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
        ) {
            if (data.recurring.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.no_recurring),
                        style = MaterialTheme.typography.bodyLarge, color = c.body, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
            if (data.recurring.isNotEmpty() && data.reminders) {
                item(key = "hint") { NotificationHint(Modifier.padding(bottom = 12.dp)) }
            }
            itemsIndexed(data.recurring, key = { _, recurring -> recurring.id }) { index, recurring ->
                RecurringRow(recurring, data.categories[recurring.categoryId], money, today, groupShape(index, data.recurring.size)) { onOpen(recurring.id) }
            }
            item(key = "new") {
                Button(onClick = { onOpen(0) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.new_recurring))
                }
            }
        }
    }
}

@Composable
private fun RecurringRow(recurring: Recurring, category: Category?, money: MoneyFormat, today: LocalDate, shape: Shape, onClick: () -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.raised)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (category != null) CategoryBadge(category.color, category.symbol, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val amount = money.format(recurring.amount)
            NameAndAmount(recurring.name, if (recurring.kind == Kind.INCOME) "+$amount" else amount)
            Text(
                stringResource(R.string.recurring_line, intervalName(recurring.interval), rememberDateFormats().short(recurring.next, today)),
                style = MaterialTheme.typography.bodyMedium, color = c.body,
            )
        }
    }
}
