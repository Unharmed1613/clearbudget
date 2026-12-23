package eu.clearbudget.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eu.clearbudget.app.R
import eu.clearbudget.app.core.EntryFilter
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.Period
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.rememberDateFormats
import eu.clearbudget.app.ui.settings.ChoiceRow
import eu.clearbudget.app.ui.theme.clearColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/** Period and categories to show. Every choice works at once; "Done" only closes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    filter: EntryFilter,
    categories: List<Category>,
    today: LocalDate,
    onPeriod: (Period) -> Unit,
    onCategory: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    var rangeDialog by rememberSaveable { mutableStateOf(false) }
    val dates = rememberDateFormats()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = clearColors.raised) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Heading(stringResource(R.string.period))
            Column(Modifier.selectableGroup()) {
                ChoiceRow(stringResource(R.string.period_all), filter.period == Period.All) { onPeriod(Period.All) }
                ChoiceRow(stringResource(R.string.period_this_month), filter.period == Period.ThisMonth) { onPeriod(Period.ThisMonth) }
                ChoiceRow(stringResource(R.string.period_last_month), filter.period == Period.LastMonth) { onPeriod(Period.LastMonth) }
                val range = filter.period as? Period.Range
                ChoiceRow(
                    stringResource(R.string.period_range),
                    selected = range != null,
                    detail = range?.let { "${dates.full(it.first)} – ${dates.full(it.last)}" },
                ) { rangeDialog = true }
            }
            for (kind in Kind.entries) {
                Heading(stringResource(if (kind == Kind.EXPENSE) R.string.expenses else R.string.incomes))
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (category in categories.filter { it.kind == kind }) {
                        CategoryChip(category, category.id in filter.categoryIds) { onCategory(category.id) }
                    }
                }
            }
        }
        Button(
            onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium) }
    }
    if (rangeDialog) {
        RangeDialog(
            initial = filter.period as? Period.Range,
            today = today,
            onPick = {
                rangeDialog = false
                onPeriod(it)
            },
            onDismiss = { rangeDialog = false },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = clearColors.body,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun CategoryChip(category: Category, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(categoryName(category)) },
        leadingIcon = {
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            else CategoryBadge(category.color, category.symbol, 20.dp)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(initial: Period.Range?, today: LocalDate, onPick: (Period.Range) -> Unit, onDismiss: () -> Unit) {
    // The calendar does not fit in landscape or on very small screens; typing the dates does.
    val small = LocalConfiguration.current.screenHeightDp < 560
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.first?.toMillis(),
        initialSelectedEndDateMillis = initial?.last?.toMillis(),
        initialDisplayedMonthMillis = (initial?.first ?: today).toMillis(),
        initialDisplayMode = if (small) DisplayMode.Input else DisplayMode.Picker,
    )
    val formatter = remember { DatePickerDefaults.dateFormatter() }
    val first = state.selectedStartDateMillis?.toDate()
    val last = state.selectedEndDateMillis?.toDate()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = first != null && last != null,
                onClick = { if (first != null && last != null) onPick(Period.Range(first, last)) },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        // With a larger font the head would push the calendar out of the dialog.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))) {
            DateRangePicker(
                state = state,
                dateFormatter = formatter,
                showModeToggle = !small,
                // As by default, but further from the top edge and with more room for two dates.
                title = {
                    DateRangePickerDefaults.DateRangePickerTitle(state.displayMode, Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp))
                },
                headline = {
                    DateRangePickerDefaults.DateRangePickerHeadline(
                        state.selectedStartDateMillis, state.selectedEndDateMillis, state.displayMode, formatter,
                        Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
                    )
                },
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** Date pickers count in UTC days. */
private fun LocalDate.toMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
