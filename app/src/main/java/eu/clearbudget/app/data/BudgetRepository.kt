package eu.clearbudget.app.data

import androidx.room.withTransaction
import eu.clearbudget.app.core.BudgetChange
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetsIn as budgetsOf
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A Category; one of the starter set has a [key] (name from resources), all others a [name]. */
data class Category(
    val id: Long,
    val kind: Kind,
    val key: String?,
    val name: String?,
    val color: String,
    val symbol: String,
    val position: Int,
)

/** One Expense or Income; [amount] is in the smallest unit of the currency (ADR 0001). */
data class Entry(
    val id: Long = 0,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
    val date: LocalDate,
    val note: String? = null,
    val receiptFile: String? = null,
    val createdAt: Long,
)

/** Both days are included. */
data class DateRange(val first: LocalDate, val last: LocalDate)

/** Everything the UI reads and writes; entities stay inside `data`. */
class BudgetRepository(private val db: BudgetDb) {
    private val dao = db.dao()

    /** Expense categories first, each kind in the user's order. */
    val categories: Flow<List<Category>> = dao.observeCategories().map { list -> list.map { it.toDomain() } }

    /** Newest day first; within a day the last added first. */
    val entries: Flow<List<Entry>> = dao.observeEntries().map { list -> list.map { it.toDomain() } }

    /** True once an amount is stored, in an Entry or a budget; from then on the currency is fixed (ADR 0001). */
    val hasAmounts: Flow<Boolean> = dao.observeHasAmounts().distinctUntilChanged()

    /** The days of the oldest and the newest Entry, or null without Entries. */
    val entryDates: Flow<DateRange?> = dao.observeEntryDates().distinctUntilChanged().map { dates ->
        if (dates.oldest == null || dates.newest == null) null else DateRange(dates.oldest, dates.newest)
    }

    /** Sum of the Expenses in [month]. */
    fun spentIn(month: BudgetMonth): Flow<Long> = dao.observeSpent(month.start, month.endExclusive).distinctUntilChanged()

    /** Sums of the categories that have Entries in [month]. */
    fun sumsIn(month: BudgetMonth): Flow<List<CategorySum>> = dao.observeSums(month.start, month.endExclusive).distinctUntilChanged()

    /** The Entries of one category in [month], in the order of [entries]. */
    fun entriesOf(categoryId: Long, month: BudgetMonth): Flow<List<Entry>> =
        dao.observeEntriesOf(categoryId, month.start, month.endExclusive).map { list -> list.map { it.toDomain() } }

    /** The budgets that apply in [month]. */
    fun budgetsIn(month: BudgetMonth): Flow<Budgets> = dao.observeBudgets()
        .map { list -> budgetsOf(month, list.map { BudgetChange(it.categoryId, it.amount, it.validFrom) }) }
        .distinctUntilChanged()

    /**
     * Sets the budget of [categoryId] (null = Total budget) from [month] on; [amount] null removes it.
     * Earlier months keep theirs.
     */
    suspend fun setBudget(categoryId: Long?, amount: Long?, month: BudgetMonth) = db.withTransaction {
        require(amount == null || amount > 0) { "A budget must be more than 0, was $amount" }
        if (categoryId != null) require(dao.category(categoryId)?.kind == Kind.EXPENSE) { "Only Expense categories have a budget" }
        dao.deleteBudgetsFrom(categoryId, month.start)
        dao.insertBudget(BudgetEntity(categoryId = categoryId, amount = amount, validFrom = month.start))
        Unit
    }

    suspend fun entry(id: Long): Entry? = dao.entry(id)?.toDomain()

    suspend fun add(entry: Entry): Long = dao.insertEntry(entry.toEntity())

    /** Changes an Entry; fails if it is gone, instead of looking saved. */
    suspend fun update(entry: Entry) {
        check(dao.updateEntry(entry.toEntity()) == 1) { "No entry ${entry.id}" }
    }

    /** Deletes an Entry and returns it, so that it can be [restore]d. */
    suspend fun delete(id: Long): Entry? = db.withTransaction {
        dao.entry(id)?.toDomain()?.also { dao.deleteEntry(id) }
    }

    /** Puts a deleted Entry back under the same id. */
    suspend fun restore(entry: Entry) {
        dao.insertEntry(entry.toEntity())
    }

    /** How many Entries, Recurring entries and Due entries use the category. */
    suspend fun usageOf(categoryId: Long): Int = dao.usageOf(categoryId)

    /** Adds a category (id 0) at the end of its kind, or changes an existing one, which keeps its place. */
    suspend fun saveCategory(category: Category): Long = db.withTransaction {
        if (category.id == 0L) {
            dao.insertCategory(category.toEntity(dao.nextPosition(category.kind)))
        } else {
            val old = requireNotNull(dao.category(category.id)) { "No category ${category.id}" }
            require(old.kind == category.kind) { "A category cannot change its kind" }
            dao.updateCategory(category.toEntity(old.position))
            category.id
        }
    }

    /** Puts the categories of [kind] in the order of [ids]. */
    suspend fun reorder(kind: Kind, ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { position, id -> dao.setPosition(kind, id, position) }
    }

    /**
     * Deletes a category. Everything that uses it moves to [moveTo], which is required if anything
     * does; its budget is dropped. The last category of a kind cannot be deleted.
     */
    suspend fun deleteCategory(id: Long, moveTo: Long?) = db.withTransaction {
        val category = requireNotNull(dao.category(id)) { "No category $id" }
        require(dao.categoryCount(category.kind) > 1) { "The last category of a kind must stay" }
        if (moveTo == null) {
            require(dao.usageOf(id) == 0) { "Category $id is in use and needs a target" }
        } else {
            require(moveTo != id) { "A category cannot move to itself" }
            require(dao.category(moveTo)?.kind == category.kind) { "Target must be a category of the same kind" }
            dao.moveEntries(id, moveTo)
            dao.moveRecurring(id, moveTo)
            dao.moveDue(id, moveTo)
        }
        dao.deleteBudgetsOf(id)
        dao.deleteCategory(id)
    }
}

private fun CategoryEntity.toDomain() = Category(id, kind, key, name, color, symbol, position)

private fun Category.toEntity(position: Int) = CategoryEntity(id, kind, key, name, color, symbol, position)

private fun EntryEntity.toDomain() = Entry(id, kind, amount, categoryId, date, note, receiptFile, createdAt)

internal fun Entry.toEntity() = EntryEntity(
    id = id, kind = kind, amount = amount, categoryId = categoryId, date = date,
    note = note, receiptFile = receiptFile, createdAt = createdAt,
)
