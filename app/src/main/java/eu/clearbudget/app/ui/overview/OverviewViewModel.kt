package eu.clearbudget.app.ui.overview

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.MONTH_START
import eu.clearbudget.app.core.OverviewRow
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.core.next
import eu.clearbudget.app.core.overviewRows
import eu.clearbudget.app.core.previous
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Settings
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** One month as shown; null in the view model until it is read. */
data class OverviewData(
    val month: BudgetMonth,
    /** The first and the last month to page to. */
    val firstMonth: BudgetMonth,
    val lastMonth: BudgetMonth,
    val kind: Kind,
    val sum: Long,
    /** Only for Expenses; Income has no budgets. */
    val totalBudget: Long?,
    val rows: List<OverviewRow>,
    val categories: Map<Long, Category>,
    val chosenCurrency: String?,
)

class OverviewViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))

    private val today = MutableStateFlow(Today.date())

    /** First day of the chosen month; null = the current one, so it stays right when a new month begins. */
    private val chosenStart = handle.getStateFlow<String?>(MONTH, null)
    private val kind = handle.getStateFlow(KIND, Kind.EXPENSE.name)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content = combine(chosenStart, today, ::monthOf).flatMapLatest { month ->
        combine(repository.sumsIn(month), repository.budgetsIn(month)) { sums, budgets -> Triple(month, sums, budgets) }
    }

    val data: StateFlow<OverviewData?> = combine(
        content,
        kind,
        combine(today, repository.entryDates, ::Pair),
        repository.categories,
        Settings(application).chosenCurrency,
    ) { (month, allSums, budgets), kindName, (today, dates), categories, currency ->
        val kind = Kind.valueOf(kindName)
        val sums = allSums.filter { it.kind == kind }.associate { it.categoryId to it.amount }
        val expenses = kind == Kind.EXPENSE
        OverviewData(
            month = month,
            firstMonth = budgetMonthOf(minOf(today, dates?.first ?: today), MONTH_START),
            lastMonth = budgetMonthOf(maxOf(today, dates?.last ?: today), MONTH_START),
            kind = kind,
            sum = sums.values.sum(),
            totalBudget = budgets.total.takeIf { expenses },
            rows = overviewRows(categories.filter { it.kind == kind }.map { it.id }, sums, if (expenses) budgets.byCategory else emptyMap()),
            categories = categories.associateBy { it.id },
            chosenCurrency = currency,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setToday(date: LocalDate) { today.value = date }

    fun setKind(value: Kind) { handle[KIND] = value.name }

    fun showPrevious() {
        val month = monthOf(chosenStart.value, today.value)
        if (month.start > (data.value ?: return).firstMonth.start) show(month.previous(MONTH_START))
    }

    fun showNext() {
        val month = monthOf(chosenStart.value, today.value)
        if (month.start < (data.value ?: return).lastMonth.start) show(month.next(MONTH_START))
    }

    private fun show(month: BudgetMonth) {
        handle[MONTH] = month.start.toString().takeIf { month != monthOf(null, today.value) }
    }

    private fun monthOf(start: String?, today: LocalDate) = budgetMonthOf(start?.let(LocalDate::parse) ?: today, MONTH_START)

    private companion object {
        const val MONTH = "month"
        const val KIND = "kind"
    }
}
