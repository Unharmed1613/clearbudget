package eu.clearbudget.app.ui.entries

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.core.DayGroup
import eu.clearbudget.app.core.EntryFilter
import eu.clearbudget.app.core.EntrySearch
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.MatchSums
import eu.clearbudget.app.core.Period
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.core.contains
import eu.clearbudget.app.core.groupByDay
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.Settings
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The list as shown; null in the view model until it is read. */
data class EntriesData(
    val days: List<DayGroup<Entry>>,
    val categories: Map<Long, Category>,
    val chosenCurrency: String?,
    /** Sums of the Entries found; null while nothing is searched or filtered. */
    val sums: MatchSums?,
    /** The search and filter that led to [days]; what is typed can already be ahead of it. */
    val query: String,
    val filter: EntryFilter,
    /** There is no Entry at all, searched for or not. */
    val isEmpty: Boolean,
)

/** What the search needs from the screen, because only the screen knows the language. */
data class SearchTexts(val categoryNames: Map<Long, String>, val currencySymbol: String, val fractionDigits: Int)

/** Search and filter live here, not in saved state: they stay while the app is open and are gone after a new start. */
class EntriesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))

    /** The typed text; Compose state, so that the field never lags behind the keyboard. */
    var query by mutableStateOf("")
        private set

    private val _filter = MutableStateFlow(EntryFilter())
    val filter: StateFlow<EntryFilter> = _filter.asStateFlow()

    private val today = MutableStateFlow(Today.date())
    private val texts = MutableStateFlow(SearchTexts(emptyMap(), "", 2))

    val data: StateFlow<EntriesData?> = combine(
        combine(repository.entries, repository.categories, Settings(application).chosenCurrency, ::Triple),
        snapshotFlow { query },
        _filter,
        today,
        texts,
    ) { (entries, categories, currency), query, chosenFilter, today, texts ->
        val byId = categories.associateBy { it.id }
        val filter = chosenFilter.withExisting(byId.keys)
        val active = query.isNotBlank() || filter.isActive
        val shown = if (active) entries.matching(query, filter, today, texts) else entries
        EntriesData(
            days = groupByDay(shown, Entry::date, Entry::kind, Entry::amount),
            categories = byId,
            chosenCurrency = currency,
            sums = if (active) MatchSums(shown.sumOf(Kind.EXPENSE), shown.sumOf(Kind.INCOME)) else null,
            query = query,
            filter = filter,
            isEmpty = entries.isEmpty(),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setToday(date: LocalDate) { today.value = date }

    fun setTexts(value: SearchTexts) { texts.value = value }

    fun search(text: String) { query = text }

    fun setPeriod(period: Period) = _filter.update { it.copy(period = period) }

    /** Adds the category to the filter or takes it out. */
    fun toggleCategory(id: Long) = _filter.update {
        it.copy(categoryIds = if (id in it.categoryIds) it.categoryIds - id else it.categoryIds + id)
    }

    /** Shows everything again. */
    fun reset() {
        query = ""
        _filter.value = EntryFilter()
    }
}

private fun List<Entry>.matching(query: String, filter: EntryFilter, today: LocalDate, texts: SearchTexts): List<Entry> {
    val search = EntrySearch(query, texts.currencySymbol, texts.fractionDigits)
    return filter { entry ->
        (filter.categoryIds.isEmpty() || entry.categoryId in filter.categoryIds) &&
            filter.period.contains(entry.date, today, MONTH_START) &&
            search.matches(texts.categoryNames[entry.categoryId].orEmpty(), entry.note, entry.amount)
    }
}

private fun List<Entry>.sumOf(kind: Kind): Long = sumOf { if (it.kind == kind) it.amount else 0L }
