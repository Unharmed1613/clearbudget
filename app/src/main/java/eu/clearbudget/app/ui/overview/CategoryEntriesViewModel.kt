package eu.clearbudget.app.ui.overview

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.DayGroup
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.core.groupByDay
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.Route
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** The Entries of one category in one month; null in the view model until they are read. */
data class CategoryEntriesData(val category: Category?, val days: List<DayGroup<Entry>>, val sum: Long, val chosenCurrency: String?)

class CategoryEntriesViewModel(application: Application, handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val route = handle.toRoute<Route.CategoryEntries>()

    val month: BudgetMonth = budgetMonthOf(LocalDate.parse(route.monthStart), MONTH_START)

    val data: StateFlow<CategoryEntriesData?> = combine(
        repository.categories,
        repository.entriesOf(route.categoryId, month),
        Settings(application).chosenCurrency,
    ) { categories, entries, currency ->
        CategoryEntriesData(
            category = categories.firstOrNull { it.id == route.categoryId },
            days = groupByDay(entries, Entry::date, Entry::kind, Entry::amount),
            sum = entries.sumOf { it.amount },
            chosenCurrency = currency,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
