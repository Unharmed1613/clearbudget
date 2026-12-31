package eu.clearbudget.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.MatchSums
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular

/** All Entries by day, newest first, with search and filter. */
@Composable
fun EntriesScreen(onOpen: (Long) -> Unit, menu: @Composable () -> Unit, viewModel: EntriesViewModel = viewModel()) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val chosenFilter by viewModel.filter.collectAsStateWithLifecycle()
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val today = rememberToday()
    LaunchedEffect(today) { viewModel.setToday(today) }
    Scaffold(
        containerColor = clearColors.page,
        topBar = { ClearTopBar(stringResource(R.string.tab_entries), actions = { menu() }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        if (data.isEmpty) {
            CenteredText(stringResource(R.string.no_entries), Modifier.padding(padding))
            return@Scaffold
        }
        val money = rememberMoneyFormat(data.chosenCurrency)
        val names = data.categories.mapValues { (_, category) -> categoryName(category) }
        LaunchedEffect(names, money) { viewModel.setTexts(SearchTexts(names, money.symbol, money.fractionDigits)) }
        val filter = chosenFilter.withExisting(data.categories.keys)
        val focus = LocalFocusManager.current
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(viewModel.query, viewModel::search, focus, Modifier.weight(1f))
                FilterButton(filter.isActive) {
                    focus.clearFocus()
                    filterOpen = true
                }
            }
            data.sums?.let { SumsRow(it, money, viewModel::reset) }
            if (data.days.isEmpty()) {
                CenteredText(stringResource(R.string.nothing_found), announced = true)
            } else {
                // Another search starts at the top of its own list. By what the data belongs to, not by what
                // is typed: else the old result would hold its place in the new list.
                key(data.query, data.filter) {
                    EntryDays(
                        data.days, data.categories, money, today, onOpen,
                        Modifier.nestedScroll(remember(focus) { HideKeyboardOnScroll(focus) }),
                    )
                }
            }
        }
        if (filterOpen) {
            FilterSheet(
                filter = filter,
                categories = data.categories.values.toList(),
                today = today,
                onPeriod = viewModel::setPeriod,
                onCategory = viewModel::toggleCategory,
                onClose = { filterOpen = false },
            )
        }
    }
}

@Composable
private fun CenteredText(text: String, modifier: Modifier = Modifier, announced: Boolean = false) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text, style = MaterialTheme.typography.titleMedium, color = clearColors.body,
            modifier = if (announced) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
        )
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, focus: FocusManager, modifier: Modifier) {
    val c = clearColors
    val label = stringResource(R.string.search)
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text(label, maxLines = 1) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) null else ({
            IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.clear_search)) }
        }),
        singleLine = true,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = c.raised, unfocusedContainerColor = c.raised),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        // The placeholder is gone once something is typed; the field keeps its name.
        modifier = modifier.semantics { contentDescription = label },
    )
}

/** Filled while a filter is active, which TalkBack says in words. */
@Composable
private fun FilterButton(active: Boolean, onClick: () -> Unit) {
    val spoken = stringResource(if (active) R.string.filter_active else R.string.filter)
    val modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }
    val text: @Composable () -> Unit = { Text(stringResource(R.string.filter), maxLines = 1) }
    if (active) Button(onClick, modifier) { text() } else OutlinedButton(onClick, modifier) { text() }
}

/** What the Entries found add up to, and the way back to all of them. */
@Composable
private fun SumsRow(sums: MatchSums, money: MoneyFormat, onReset: () -> Unit) {
    val style = MaterialTheme.typography.titleSmall.tabular()
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // A changed text is read out only if it is a live region itself, not just its parent.
        val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        Column(Modifier.weight(1f).then(announced)) {
            if (sums.expenses > 0) Text(stringResource(R.string.sum_expenses, money.format(sums.expenses)), announced, style = style, color = clearColors.heading)
            if (sums.income > 0) Text(stringResource(R.string.sum_income, money.format(sums.income)), announced, style = style, color = clearColors.heading)
        }
        TextButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.reset)) }
    }
}

/** The keyboard covers half of the list, so it goes away as soon as the list is moved. */
private class HideKeyboardOnScroll(private val focus: FocusManager) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) focus.clearFocus()
        return Offset.Zero
    }
}
