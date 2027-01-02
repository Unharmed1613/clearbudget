package eu.clearbudget.app.ui.due

import android.app.Application
import android.os.SystemClock
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.data.AddedDue
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.data.Due
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.data.toEntry
import eu.clearbudget.app.reminders.Notifier
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.quick.TapGuard
import eu.clearbudget.app.ui.savedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DueData(val due: List<Due>, val categories: Map<Long, Category>, val chosenCurrency: String?)

class DueViewModel(private val application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val receipts = ReceiptStore(application, repository)
    private val taps = TapGuard()

    /** Null until read. */
    val data: StateFlow<DueData?> =
        combine(repository.due, repository.categories, Settings(application).chosenCurrency) { due, categories, currency ->
            DueData(due, categories.associateBy { it.id }, currency)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Adds [due] as it is. */
    fun add(due: Due, category: Category?, money: MoneyFormat) = once {
        val entry = due.toEntry(System.currentTimeMillis())
        repository.addDue(due.id, entry)?.let { showAdded(repository, receipts, it, entry, category, money) }
    }

    fun skip(due: Due) = once {
        repository.skipDue(due.id)?.let { skipped ->
            Messages.show(Message({ stringResource(R.string.due_skipped, skipped.name) }) { repository.restoreDue(skipped) })
        }
    }

    /**
     * Ignores the second tap of a double tap. It counts from the tap, not from the write: the next row moves
     * up under the finger at once, and nothing may be added unseen (ADR 0002).
     */
    private fun once(block: suspend () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (taps.isRepeat(now)) return
        taps.saved(now)
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { block() }
                Notifier.cancel(application)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Messages.showSaveFailed()
            }
        }
    }
}

/** Says that a Due entry became [entry]; "Undo" makes it due again. */
internal suspend fun showAdded(
    repository: BudgetRepository, receipts: ReceiptStore, added: AddedDue, entry: Entry, category: Category?, money: MoneyFormat,
) {
    Messages.show(
        savedMessage(repository, entry, category, money, Today.date()) {
            repository.undoAddDue(added)
            // A Due entry has no photo.
            receipts.release(entry.receiptFile)
        },
    )
}
