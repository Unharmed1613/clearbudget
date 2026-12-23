package eu.clearbudget.app.ui.recurring

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Recurring
import eu.clearbudget.app.data.Settings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class RecurringData(val recurring: List<Recurring>, val categories: Map<Long, Category>, val chosenCurrency: String?, val reminders: Boolean)

class RecurringViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)

    /** Null until read. */
    val data: StateFlow<RecurringData?> =
        combine(repository.recurring, repository.categories, settings.chosenCurrency, settings.dueReminders) { recurring, categories, currency, reminders ->
            RecurringData(recurring, categories.associateBy { it.id }, currency, reminders)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
