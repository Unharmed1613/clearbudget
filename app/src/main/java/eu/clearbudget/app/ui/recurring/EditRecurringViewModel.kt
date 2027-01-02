package eu.clearbudget.app.ui.recurring

import android.app.Application
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.reminders.NotificationPermission
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.Route
import eu.clearbudget.app.ui.entries.ChosenCurrency
import eu.clearbudget.app.ui.quick.Missing
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Adds (id 0), changes or deletes one Recurring entry. */
class EditRecurringViewModel(private val application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)
    private val id = handle.toRoute<Route.EditRecurring>().id
    val isNew = id == 0L

    private val _state = MutableStateFlow<RecurringState?>(null)

    /** Null until [load] has read the Recurring entry. */
    val state: StateFlow<RecurringState?> = _state.asStateFlow()

    private val _missing = MutableStateFlow<Missing?>(null)
    val missing: StateFlow<Missing?> = _missing.asStateFlow()

    /** True once the screen has nothing left to do and should close. */
    private val _done = MutableStateFlow(handle[SAVED] ?: false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    /** True while the notification permission has to be requested; the screen closes after the answer. */
    private val _askPermission = MutableStateFlow(false)
    val askPermission: StateFlow<Boolean> = _askPermission.asStateFlow()

    val categories: StateFlow<List<Category>> =
        repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until read. */
    val currency: StateFlow<ChosenCurrency?> =
        settings.chosenCurrency.map(::ChosenCurrency).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var working = false

    /** Reads it once; changes made before the system ended the app are put back on top. */
    fun load(fractionDigits: Int) {
        if (_state.value != null || _done.value) return
        viewModelScope.launch {
            val stored = if (isNew) null else repository.recurringEntry(id)
            if (stored == null && !isNew) {
                _done.value = true
                return@launch
            }
            if (_state.value != null) return@launch
            val state = stored?.let { RecurringState.of(it, fractionDigits) } ?: RecurringState()
            _state.value = state.withSavedChanges()
        }
    }

    fun change(edit: (RecurringState) -> RecurringState) {
        val new = edit(_state.value ?: return)
        _state.value = new
        _missing.value = null
        handle[AMOUNT] = new.input.text
        handle[NAME] = new.name
        handle[KIND] = new.kind.name
        handle[CATEGORY] = new.categoryId
        handle[INTERVAL] = new.interval.name
        handle[NEXT] = new.next?.toString()
    }

    fun save(money: MoneyFormat) {
        val state = _state.value ?: return
        val today = Today.date()
        val draft = state.toDraft(money.fractionDigits, today)
        if (draft == null) {
            _missing.value = state.missing(money.fractionDigits)
            return
        }
        once {
            settings.pinCurrency(money.currencyCode)
            repository.saveRecurring(id, draft, today)
            if (isNew && settings.dueReminders.first() && !NotificationPermission.isGranted(application)) {
                // Remembered, so that it is not added again if the system ends the app while it asks.
                handle[SAVED] = true
                _askPermission.value = true
            }
        }
    }

    /** The request is on its way; turning the phone must not start another one. */
    fun permissionRequested() { _askPermission.value = false }

    /** Whatever the answer was: without the permission the Due entries still show in the app. */
    fun permissionAnswered() { _done.value = true }

    /** Deletes without asking; "Undo" brings it back with its open Due entries. */
    fun delete() = once {
        val deleted = repository.deleteRecurring(id) ?: return@once
        Messages.show(Message({ stringResource(R.string.recurring_deleted, deleted.recurring.name) }) { repository.restoreRecurring(deleted) })
    }

    private fun once(block: suspend () -> Unit) {
        if (working) return
        working = true
        viewModelScope.launch {
            try {
                block()
                if (!_askPermission.value) _done.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                working = false
                Messages.showSaveFailed()
            }
        }
    }

    private fun RecurringState.withSavedChanges(): RecurringState {
        val kindName = handle.get<String>(KIND) ?: return this
        return copy(
            input = AmountInput(handle[AMOUNT] ?: ""),
            name = handle[NAME] ?: "",
            kind = Kind.valueOf(kindName),
            categoryId = handle[CATEGORY],
            interval = Interval.valueOf(handle[INTERVAL] ?: interval.name),
            next = handle.get<String>(NEXT)?.let(LocalDate::parse),
        )
    }

    private companion object {
        const val AMOUNT = "amount"
        const val NAME = "name"
        const val KIND = "kind"
        const val CATEGORY = "category"
        const val INTERVAL = "interval"
        const val NEXT = "next"
        const val SAVED = "saved"
    }
}
