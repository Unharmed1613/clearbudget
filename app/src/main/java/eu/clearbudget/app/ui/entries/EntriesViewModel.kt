package eu.clearbudget.app.ui.entries

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.core.DayGroup
import eu.clearbudget.app.core.groupByDay
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The list as shown; null in the view model until it is read. */
data class EntriesData(val days: List<DayGroup<Entry>>, val categories: Map<Long, Category>, val chosenCurrency: String?)

class EntriesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))

    val data: StateFlow<EntriesData?> = combine(
        repository.entries.map { groupByDay(it, Entry::date, Entry::kind, Entry::amount) },
        repository.categories.map { list -> list.associateBy { it.id } },
        Settings(application).chosenCurrency,
        ::EntriesData,
    ).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
