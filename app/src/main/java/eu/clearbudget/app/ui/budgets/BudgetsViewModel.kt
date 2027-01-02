package eu.clearbudget.app.ui.budgets

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.Route
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The Expense categories and the budgets of the current month. */
data class BudgetsData(val categories: List<Category>, val budgets: Budgets, val chosenCurrency: String?)

class BudgetsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val today = MutableStateFlow(Today.date())

    /** Null until read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val data: StateFlow<BudgetsData?> = combine(
        repository.categories,
        today.flatMapLatest { repository.budgetsIn(budgetMonthOf(it, MONTH_START)) },
        Settings(application).chosenCurrency,
    ) { categories, budgets, currency ->
        BudgetsData(categories.filter { it.kind == Kind.EXPENSE }, budgets, currency)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setToday(date: LocalDate) { today.value = date }
}

/** One budget while it is typed. */
data class EditBudgetState(
    val input: AmountInput,
    /** Null for the Total budget. */
    val category: Category?,
    /** Whether there is a budget that can be removed. */
    val hasBudget: Boolean,
)

class EditBudgetViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)
    private val categoryId = handle.toRoute<Route.EditBudget>().categoryId.takeIf { it != 0L }

    private val _state = MutableStateFlow<EditBudgetState?>(null)

    /** Null until [load] has read the budget. */
    val state: StateFlow<EditBudgetState?> = _state.asStateFlow()

    private val _amountMissing = MutableStateFlow(false)
    val amountMissing: StateFlow<Boolean> = _amountMissing.asStateFlow()

    /** True once the screen has nothing left to do and should close. */
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    val currency = settings.chosenCurrency

    private var loading = false
    private var working = false

    /** Reads the budget once; an amount typed before the system ended the app is put back on top. */
    fun load(fractionDigits: Int) {
        if (loading) return
        loading = true
        viewModelScope.launch {
            val category = categoryId?.let { id -> repository.categories.first().firstOrNull { it.id == id } }
            if (categoryId != null && category == null) {
                _done.value = true
                return@launch
            }
            val budgets = repository.budgetsIn(currentMonth()).first()
            val stored = if (categoryId == null) budgets.total else budgets.byCategory[categoryId]
            val input = handle.get<String>(AMOUNT)?.let(::AmountInput) ?: AmountInput.fromMinor(stored ?: 0, fractionDigits)
            _state.value = EditBudgetState(input, category, hasBudget = stored != null)
        }
    }

    fun change(edit: (AmountInput) -> AmountInput) {
        val old = _state.value ?: return
        val input = edit(old.input)
        _state.value = old.copy(input = input)
        _amountMissing.value = false
        handle[AMOUNT] = input.text
    }

    fun save(money: MoneyFormat) {
        val amount = _state.value?.input?.toMinor(money.fractionDigits) ?: return
        if (amount == 0L) {
            _amountMissing.value = true
            return
        }
        once {
            settings.pinCurrency(money.currencyCode)
            repository.setBudget(categoryId, amount, currentMonth())
        }
    }

    /** From this month on there is no budget; earlier months keep theirs. */
    fun remove() = once { repository.setBudget(categoryId, null, currentMonth()) }

    private fun currentMonth() = budgetMonthOf(Today.date(), MONTH_START)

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

    private companion object {
        const val AMOUNT = "amount"
    }
}
