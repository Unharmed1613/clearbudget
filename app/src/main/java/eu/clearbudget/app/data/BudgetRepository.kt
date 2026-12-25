package eu.clearbudget.app.data

import androidx.room.withTransaction
import eu.clearbudget.app.core.BudgetChange
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.CategoryUse
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetsIn as budgetsOf
import eu.clearbudget.app.core.occurrences
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

    /** True once an amount is stored, in an Entry, a budget, a Recurring or a Due entry; from then on the currency is fixed (ADR 0001). */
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

    /** What was spent of the budget of a category in [month]; null if it has none. */
    suspend fun useOf(categoryId: Long, month: BudgetMonth): CategoryUse? {
        val budget = budgetsIn(month).first().byCategory[categoryId] ?: return null
        return CategoryUse(sumsIn(month).first().firstOrNull { it.categoryId == categoryId }?.amount ?: 0, budget)
    }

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

    /** File names of all photos that Entries have. */
    suspend fun usedReceipts(): Set<String> = dao.usedReceipts().toSet()

    suspend fun isReceiptUsed(name: String): Boolean = dao.isReceiptUsed(name)

    /** Recurring entries, the next one due first. */
    val recurring: Flow<List<Recurring>> = dao.observeRecurring().map { list ->
        list.map { it.toDomain() }.sortedWith(compareBy({ it.next }, { it.name }, { it.id }))
    }

    /** Open Due entries, oldest first. */
    val due: Flow<List<Due>> = dao.observeDue().map { list -> list.map { it.toDomain() } }

    suspend fun recurringEntry(id: Long): Recurring? = dao.recurring(id)?.toDomain()

    suspend fun dueEntry(id: Long): Due? = dao.due(id)?.toDomain()

    /** Creates the Due entries of all dates up to [today]; running it again changes nothing. */
    suspend fun generateDue(today: LocalDate) = db.withTransaction {
        for (recurring in dao.allRecurring()) generateDue(recurring, today)
    }

    /** [RecurringEntity.generatedThrough] never goes back, so a clock set back creates nothing twice. */
    private suspend fun generateDue(recurring: RecurringEntity, today: LocalDate) {
        if (recurring.generatedThrough != null && recurring.generatedThrough >= today) return
        val dates = occurrences(recurring.anchor, recurring.interval, recurring.generatedThrough, today)
        dao.insertNewDue(
            dates.map {
                DueEntity(
                    recurringId = recurring.id, accountId = recurring.accountId, date = it, name = recurring.name,
                    kind = recurring.kind, amount = recurring.amount, categoryId = recurring.categoryId,
                )
            },
        )
        dao.updateRecurring(recurring.copy(generatedThrough = today))
    }

    /**
     * Adds (id 0) or changes a Recurring entry and creates what is due by [today]. Open Due entries stay
     * as they are; a change counts from the next date on.
     */
    suspend fun saveRecurring(id: Long, draft: RecurringDraft, today: LocalDate): Long = db.withTransaction {
        require(draft.name.isNotBlank()) { "A Recurring entry needs a name" }
        require(draft.amount > 0) { "The amount must be more than 0, was ${draft.amount}" }
        require(dao.category(draft.categoryId)?.kind == draft.kind) { "The category must be of the same kind" }
        val saved = if (id == 0L) {
            val new = RecurringEntity(
                name = draft.name, kind = draft.kind, amount = draft.amount, categoryId = draft.categoryId, interval = draft.interval,
                anchor = requireNotNull(draft.next) { "A new Recurring entry needs a date" }, generatedThrough = null,
            )
            new.copy(id = dao.insertRecurring(new))
        } else {
            // Read again here: Due entries may have been created while the form was open.
            val old = checkNotNull(dao.recurring(id)) { "No recurring entry $id" }
            // Another interval counts from the date that is next now, not from what the form showed.
            val start = draft.next ?: old.toDomain().next.takeIf { draft.interval != old.interval }
            old.copy(
                name = draft.name, kind = draft.kind, amount = draft.amount, categoryId = draft.categoryId, interval = draft.interval,
                anchor = start ?: old.anchor,
                generatedThrough = if (start == null) old.generatedThrough else null,
            ).also { dao.updateRecurring(it) }
        }
        generateDue(saved, today)
        saved.id
    }

    /** Deletes a Recurring entry with its open Due entries; Entries stay. Can be undone with [restoreRecurring]. */
    suspend fun deleteRecurring(id: Long): DeletedRecurring? = db.withTransaction {
        dao.recurring(id)?.let { recurring ->
            val due = dao.dueOf(id).map { it.toDomain() }
            dao.deleteRecurring(id)
            DeletedRecurring(recurring.toDomain(), due)
        }
    }

    suspend fun restoreRecurring(deleted: DeletedRecurring) = db.withTransaction {
        dao.insertRecurring(deleted.recurring.toEntity())
        deleted.due.forEach { dao.insertDue(it.toEntity()) }
    }

    /** Turns a Due entry into [entry]; null if it is gone, for example after a double tap. */
    suspend fun addDue(id: Long, entry: Entry): AddedDue? = db.withTransaction {
        dao.due(id)?.toDomain()?.let { due ->
            dao.deleteDue(id)
            AddedDue(due, dao.insertEntry(entry.toEntity()))
        }
    }

    suspend fun undoAddDue(added: AddedDue) = db.withTransaction {
        dao.deleteEntry(added.entryId)
        restoreDue(added.due)
    }

    /** Drops a Due entry and returns it, so that it can be [restoreDue]d. */
    suspend fun skipDue(id: Long): Due? = db.withTransaction {
        dao.due(id)?.toDomain()?.also { dao.deleteDue(id) }
    }

    suspend fun restoreDue(due: Due) {
        dao.insertDue(due.toEntity())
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
