package eu.clearbudget.app.ui.quick

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.PadKey
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.savedMessage
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the screen shows besides the input; null in the view model until everything is read. */
data class QuickEntryData(
    val categories: List<Category>,
    val chosenCurrency: String?,
    val saveWithButton: Boolean,
    /** Expenses and Total budget of the same month; no budget is null. */
    val spent: Long,
    val totalBudget: Long?,
    /** How many Due entries wait. */
    val dueCount: Int,
)

/** What is missing before the input can be saved. */
enum class Missing { AMOUNT, NAME, CATEGORY }

class QuickEntryViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)
    private val receipts = ReceiptStore(application, repository)
    private val taps = TapGuard()

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<QuickEntryState> = _state.asStateFlow()

    private val _missing = MutableStateFlow<Missing?>(null)
    val missing: StateFlow<Missing?> = _missing.asStateFlow()

    private val today = MutableStateFlow(Today.date())

    @OptIn(ExperimentalCoroutinesApi::class)
    val data: StateFlow<QuickEntryData?> = combine(
        repository.categories,
        settings.chosenCurrency,
        settings.saveWithButton,
        today.flatMapLatest {
            val month = budgetMonthOf(it, MONTH_START)
            combine(repository.spentIn(month), repository.budgetsIn(month)) { spent, budgets -> spent to budgets.total }
        },
        repository.due.map { it.size }.distinctUntilChanged(),
    ) { categories, currency, saveWithButton, (spent, totalBudget), dueCount ->
        QuickEntryData(categories, currency, saveWithButton, spent, totalBudget, dueCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setToday(date: LocalDate) { today.value = date }

    fun onKey(key: PadKey, fractionDigits: Int) = change { it.copy(input = it.input.press(key, fractionDigits)) }

    fun onClear() = change { it.copy(input = AmountInput()) }

    /** Today is stored as "today", not as a date, so it is still right after midnight. */
    fun onDate(date: LocalDate) = change { it.copy(date = date.takeIf { day -> day != Today.date() }) }

    fun onKind(kind: Kind) = change { it.withKind(kind) }

    fun onNote(note: String) = change { it.withNote(note) }

    fun onReceipt(name: String?) {
        val old = _state.value.receipt
        change { it.copy(receipt = name) }
        viewModelScope.launch { receipts.release(old) }
    }

    /** Saves with [category], or only marks it if the user prefers the save button. */
    fun onCategory(category: Category, money: MoneyFormat) {
        if (data.value?.saveWithButton == true) change { it.copy(selectedCategoryId = category.id) } else if (!isRepeatedTap()) save(category, money)
    }

    fun onSave(money: MoneyFormat) {
        if (isRepeatedTap()) return
        val state = _state.value
        val category = data.value?.categories?.firstOrNull { it.id == state.selectedCategoryId && it.kind == state.kind }
        when {
            category != null -> save(category, money)
            state.input.toMinor(money.fractionDigits) == 0L -> _missing.value = Missing.AMOUNT
            else -> _missing.value = Missing.CATEGORY
        }
    }

    /** The second tap of a double tap does nothing at all, not even show a hint. */
    private fun isRepeatedTap() = taps.isRepeat(SystemClock.elapsedRealtime())

    private fun save(category: Category, money: MoneyFormat) {
        val typed = _state.value
        val entry = typed.toEntry(category.id, money.fractionDigits, Today.date(), System.currentTimeMillis())
        if (entry == null) {
            _missing.value = Missing.AMOUNT
            return
        }
        taps.saved(SystemClock.elapsedRealtime())
        // Cleared before writing: the next amount can be typed at once.
        change { QuickEntryState() }
        viewModelScope.launch {
            try {
                // Finished even if the app is closed right after the tap.
                val id = withContext(NonCancellable) {
                    settings.pinCurrency(money.currencyCode)
                    repository.add(entry).also { receipts.stored(entry.receiptFile) }
                }
                Messages.show(
                    savedMessage(repository, entry, category, money, Today.date()) {
                        repository.delete(id)
                        change { stateAfterUndo(it, typed) }
                        if (_state.value.receipt != typed.receipt) receipts.release(typed.receipt) else receipts.undone(typed.receipt)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                change { stateAfterUndo(it, typed) }
                Messages.showSaveFailed()
            }
        }
    }

    private fun change(edit: (QuickEntryState) -> QuickEntryState) {
        val new = edit(_state.value)
        _state.value = new
        _missing.value = null
        handle[AMOUNT] = new.input.text
        handle[DATE] = new.date?.toString()
        handle[KIND] = new.kind.name
        handle[NOTE] = new.note
        handle[CATEGORY] = new.selectedCategoryId
        handle[RECEIPT] = new.receipt
    }

    private fun readState() = QuickEntryState(
        input = AmountInput(handle[AMOUNT] ?: ""),
        date = handle.get<String>(DATE)?.let(LocalDate::parse),
        kind = handle.get<String>(KIND)?.let(Kind::valueOf) ?: Kind.EXPENSE,
        note = handle[NOTE] ?: "",
        receipt = handle[RECEIPT],
        selectedCategoryId = handle[CATEGORY],
    )

    private companion object {
        const val AMOUNT = "amount"
        const val DATE = "date"
        const val KIND = "kind"
        const val NOTE = "note"
        const val CATEGORY = "category"
        const val RECEIPT = "receipt"
    }
}
