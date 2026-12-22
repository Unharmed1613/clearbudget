package eu.clearbudget.app.ui.categories

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.Messages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What has to be settled before a category can be deleted. */
sealed interface DeleteQuestion {
    /** It is the last one of its kind and has to stay. */
    data object LastCategory : DeleteQuestion

    /** It is in use; its Entries need one of [targets]. */
    data class MoveEntries(val targets: List<Category>) : DeleteQuestion
}

/** For the list of categories and for the form of one. */
class CategoriesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))

    /** Null until read. */
    val categories: StateFlow<List<Category>?> =
        repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _question = MutableStateFlow<DeleteQuestion?>(null)
    val question: StateFlow<DeleteQuestion?> = _question.asStateFlow()

    /** True once the form was saved or its category deleted. */
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    private val moving = Mutex()
    private var working = false

    /** Moves a category [by] places. Quick taps are handled one after the other, each on the stored order. */
    fun move(category: Category, by: Int) {
        viewModelScope.launch {
            moving.withLock {
                val ids = repository.categories.first().filter { it.kind == category.kind }.map { it.id }
                val from = ids.indexOf(category.id)
                guarded { repository.reorder(category.kind, moved(ids, from, from + by)) }
            }
        }
    }

    fun save(category: Category) = once { repository.saveCategory(category) }

    /** Deletes an unused category at once; otherwise asks first ([question]). */
    fun delete(category: Category) {
        viewModelScope.launch {
            val targets = deleteTargets(repository.categories.first(), category)
            when {
                targets.isEmpty() -> _question.value = DeleteQuestion.LastCategory
                repository.usageOf(category.id) > 0 -> _question.value = DeleteQuestion.MoveEntries(targets)
                else -> deleteNow(category, null)
            }
        }
    }

    fun deleteNow(category: Category, moveTo: Long?) = once {
        _question.value = null
        repository.deleteCategory(category.id, moveTo)
        // An "Undo" from before could bring back an Entry of a category that is gone.
        Messages.clear()
    }

    fun dismissQuestion() { _question.value = null }

    private fun once(block: suspend () -> Unit) {
        if (working) return
        working = true
        viewModelScope.launch {
            if (guarded(block)) _done.value = true else working = false
        }
    }

    /** Runs [block]; false and a message if it could not be written. */
    private suspend fun guarded(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Messages.showSaveFailed()
        false
    }
}
