package eu.clearbudget.app.ui.entries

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.clearbudget.app.core.DayGroup
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.dayName
import eu.clearbudget.app.ui.groupShape
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular
import java.time.LocalDate

/** The list of days with its rows; [top] comes first and scrolls along. */
@Composable
fun EntryDays(
    days: List<DayGroup<Entry>>,
    categories: Map<Long, Category>,
    money: MoneyFormat,
    today: LocalDate,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    top: LazyListScope.() -> Unit = {},
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        top()
        for (day in days) {
            item(key = day.date.toString(), contentType = "day") { DayHeader(day, today, money) }
            itemsIndexed(day.entries, key = { _, entry -> entry.id }, contentType = { _, _ -> "entry" }) { index, entry ->
                EntryRow(entry, categories[entry.categoryId], money, groupShape(index, day.entries.size)) { onOpen(entry.id) }
            }
        }
    }
}

@Composable
private fun DayHeader(day: DayGroup<Entry>, today: LocalDate, money: MoneyFormat) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 6.dp)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(dayName(day.date, today), style = MaterialTheme.typography.titleSmall, color = c.heading, modifier = Modifier.weight(1f))
        // A day with only Income has no sum of Expenses to show.
        if (day.expenses > 0) {
            Text(money.format(day.expenses), style = MaterialTheme.typography.titleSmall.tabular(), color = c.body)
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, category: Category?, money: MoneyFormat, shape: Shape, onClick: () -> Unit) {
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
            Text(
                category?.let { categoryName(it) }.orEmpty(),
                style = MaterialTheme.typography.bodyLarge, color = c.heading, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            entry.note?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = c.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        val amount = money.format(entry.amount)
        Text(
            if (entry.kind == Kind.INCOME) "+$amount" else amount,
            style = MaterialTheme.typography.bodyLarge.tabular(), color = c.heading, maxLines = 1,
        )
    }
}
