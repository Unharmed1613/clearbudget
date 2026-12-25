package eu.clearbudget.app.ui.entries

import android.app.Application
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.data.toEntry
import eu.clearbudget.app.reminders.Notifier
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.Route
import eu.clearbudget.app.ui.due.showAdded
import eu.clearbudget.app.ui.quick.Missing
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Wraps the stored currency, so that "none stored" and "not read yet" are different. */
data class ChosenCurrency(val code: String?)

class EditEntryViewModel(private val application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)
    private val receipts = ReceiptStore(application, repository)
    private val id = handle.toRoute<Route.EditEntry>().id

    /** True if this is a Due entry, which becomes an Entry only by saving. */
    val isDue = handle.toRoute<Route.EditEntry>().due

    private val _state = MutableStateFlow<EditEntryState?>(null)

    /** Null until [load] has read the Entry. */
    val state: StateFlow<EditEntryState?> = _state.asStateFlow()

    private val _missing = MutableStateFlow<Missing?>(null)
    val missing: StateFlow<Missing?> = _missing.asStateFlow()

    /** True once the screen has nothing left to do and should close. */
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    val categories: StateFlow<List<Category>> =
        repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _currency = MutableStateFlow<ChosenCurrency?>(null)
    val currency: StateFlow<ChosenCurrency?> = _currency.asStateFlow()

    private var working = false

    init {
        viewModelScope.launch { settings.chosenCurrency.collect { _currency.value = ChosenCurrency(it) } }
    }

    /** Reads the Entry once; changes made before the system ended the app are put back on top. */
    fun load(fractionDigits: Int) {
        if (_state.value != null || _done.value) return
        viewModelScope.launch {
            val entry = if (isDue) repository.dueEntry(id)?.toEntry(System.currentTimeMillis()) else repository.entry(id)
            if (entry == null) {
                _done.value = true
                return@launch
            }
            if (_state.value == null) _state.value = EditEntryState.of(entry, fractionDigits).withSavedChanges()
        }
    }

    fun change(edit: (EditEntryState) -> EditEntryState) {
        val new = edit(_state.value ?: return)
        _state.value = new
        _missing.value = null
        handle[AMOUNT] = new.input.text
        handle[KIND] = new.kind.name
        handle[CATEGORY] = new.categoryId
        handle[DATE] = new.date.toString()
        handle[NOTE] = new.note
        handle[RECEIPT] = new.receipt
    }

    /** The stored photo stays until the form is saved; one chosen only now is dropped at once. */
    fun onReceipt(name: String?) {
        val old = _state.value?.receipt
        change { it.copy(receipt = name) }
        viewModelScope.launch { receipts.release(old) }
    }

    fun save(money: MoneyFormat) {
        val state = _state.value ?: return
        val entry = state.toEntry(money.fractionDigits)
        if (entry == null) {
            _missing.value = if (state.input.toMinor(money.fractionDigits) == 0L) Missing.AMOUNT else Missing.CATEGORY
            return
        }
        once {
            if (isDue) {
                addDue(entry.copy(createdAt = System.currentTimeMillis()), money)
            } else {
                repository.update(entry)
                receipts.stored(entry.receiptFile)
                receipts.release(state.original.receiptFile)
            }
        }
    }

    private suspend fun addDue(entry: Entry, money: MoneyFormat) {
        // Fails if it was handled elsewhere meanwhile, instead of looking saved.
        val added = checkNotNull(repository.addDue(id, entry)) { "No due entry $id" }
        receipts.stored(entry.receiptFile)
        Notifier.cancel(application)
        val category = repository.categories.first().firstOrNull { it.id == entry.categoryId }
        showAdded(repository, receipts, added, entry, category, money)
    }

    /** Deletes without asking; "Undo" brings the Entry back as it was stored. */
    fun delete() = once {
        val deleted = repository.delete(id) ?: return@once
        Messages.show(
            Message({ stringResource(R.string.entry_deleted) }, onExpired = { receipts.release(deleted.receiptFile) }) { repository.restore(deleted) },
        )
    }

    private fun once(block: suspend () -> Unit) {
        if (working) return
        working = true
        viewModelScope.launch {
            try {
                block()
                _done.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                working = false
                Messages.showSaveFailed()
            }
        }
    }

    private fun EditEntryState.withSavedChanges(): EditEntryState {
        val kindName = handle.get<String>(KIND) ?: return this
        return copy(
            input = AmountInput(handle[AMOUNT] ?: ""),
            kind = Kind.valueOf(kindName),
            categoryId = handle[CATEGORY],
            date = LocalDate.parse(handle.get<String>(DATE)),
            note = handle[NOTE] ?: "",
            receipt = handle[RECEIPT],
        )
    }

    private companion object {
        const val AMOUNT = "amount"
        const val KIND = "kind"
        const val CATEGORY = "category"
        const val DATE = "date"
        const val NOTE = "note"
        const val RECEIPT = "receipt"
    }
}
