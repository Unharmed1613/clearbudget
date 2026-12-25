package eu.clearbudget.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Budgets
import eu.clearbudget.app.core.CategoryUse
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BudgetRepositoryTest {
    private lateinit var db: BudgetDb
    private lateinit var repository: BudgetRepository

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        repository = BudgetRepository(db)
    }

    @After fun close() = db.close()

    private fun d(text: String) = LocalDate.parse(text)

    private val november = budgetMonthOf(d("2026-11-15"), 1)
    private val december = budgetMonthOf(d("2026-12-15"), 1)
    private val january = budgetMonthOf(d("2027-01-15"), 1)

    private suspend fun categories(kind: Kind) = repository.categories.first().filter { it.kind == kind }

    private suspend fun category(key: String) = repository.categories.first().first { it.key == key }

    private fun entry(categoryId: Long, amount: Long, date: String = "2026-12-20", kind: Kind = Kind.EXPENSE, createdAt: Long = 1) =
        Entry(kind = kind, amount = amount, categoryId = categoryId, date = LocalDate.parse(date), createdAt = createdAt)

    /** Runs [block], expects it to be refused and the categories to be the same as before. */
    private fun assertRefused(block: suspend () -> Unit) = runBlocking {
        val before = repository.categories.first()
        val entriesBefore = repository.entries.first()
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected IllegalArgumentException, got $error", error is IllegalArgumentException)
        assertEquals(before, repository.categories.first())
        assertEquals(entriesBefore, repository.entries.first())
    }

    @Test fun seedHasTenExpenseAndThreeIncomeCategories() = runBlocking {
        val expense = categories(Kind.EXPENSE)
        val income = categories(Kind.INCOME)
        assertEquals(
            listOf(
                "groceries", "eating_out", "housing", "transport", "shopping",
                "leisure", "health", "insurance", "subscriptions", "expense_other",
            ),
            expense.map { it.key },
        )
        assertEquals(listOf("salary", "gift", "income_other"), income.map { it.key })
        assertEquals((0..9).toList(), expense.map { it.position })
        assertEquals((0..2).toList(), income.map { it.position })
        assertEquals("green" to "basket", expense[0].color to expense[0].symbol)
    }

    @Test fun useOfCountsOnlyThisCategoryAndMonth() = runBlocking {
        val eatingOut = category("eating_out").id
        val groceries = category("groceries").id
        repository.setBudget(eatingOut, 5_000, december)
        assertEquals(CategoryUse(0, 5_000), repository.useOf(eatingOut, december))
        repository.add(entry(eatingOut, 1_250, "2026-12-05"))
        repository.add(entry(eatingOut, 900, "2026-11-30"))
        repository.add(entry(groceries, 700, "2026-12-05"))
        assertEquals(CategoryUse(1_250, 5_000), repository.useOf(eatingOut, december))
        assertNull(repository.useOf(groceries, december))
        assertNull(repository.useOf(eatingOut, november))
    }

    @Test fun spentCountsOnlyExpensesInsideMonth() = runBlocking {
        val groceries = category("groceries").id
        repository.add(entry(groceries, 100, "2026-12-01"))
        repository.add(entry(groceries, 20, "2026-12-31"))
        repository.add(entry(groceries, 3, "2027-01-01"))
        repository.add(entry(groceries, 4, "2026-11-30"))
        repository.add(entry(category("salary").id, 5000, "2026-12-10", Kind.INCOME))
        assertEquals(120L, repository.spentIn(december).first())
    }

    @Test fun spentIsZeroWithoutEntries() = runBlocking { assertEquals(0L, repository.spentIn(december).first()) }

    @Test fun entriesAreNewestFirst() = runBlocking {
        val id = category("groceries").id
        repository.add(entry(id, 1, "2026-12-20", createdAt = 5))
        repository.add(entry(id, 2, "2026-12-21", createdAt = 1))
        repository.add(entry(id, 3, "2026-12-20", createdAt = 9))
        repository.add(entry(id, 4, "2026-12-20", createdAt = 9))
        assertEquals(listOf(2L, 4L, 3L, 1L), repository.entries.first().map { it.amount })
    }

    @Test fun deleteThenRestoreKeepsEverything() = runBlocking {
        val id = repository.add(entry(category("groceries").id, 1250, createdAt = 77).copy(note = "Market", receiptFile = "a.jpg"))
        val before = repository.entry(id)
        assertTrue(repository.hasAmounts.first())
        val deleted = repository.delete(id)
        assertEquals(before, deleted)
        assertNull(repository.entry(id))
        assertFalse(repository.hasAmounts.first())
        repository.restore(deleted!!)
        assertEquals(before, repository.entry(id))
        assertEquals(77L, repository.entry(id)!!.createdAt)
    }

    @Test fun updateChangesTheEntry() = runBlocking {
        val id = repository.add(entry(category("groceries").id, 1250))
        val changed = repository.entry(id)!!.copy(amount = 99, categoryId = category("health").id, note = "x")
        repository.update(changed)
        assertEquals(changed, repository.entry(id))
    }

    @Test fun deleteCategoryMovesEntriesRecurringAndDue() = runBlocking {
        val from = category("groceries").id
        val to = category("eating_out").id
        val day = LocalDate.parse("2026-12-20")
        repository.add(entry(from, 1250))
        val rule = db.dao().insertRecurring(
            RecurringEntity(name = "Box", kind = Kind.EXPENSE, amount = 5, categoryId = from, interval = Interval.MONTHLY, anchor = day, generatedThrough = null),
        )
        db.dao().insertDue(DueEntity(recurringId = rule, date = day, name = "Box", kind = Kind.EXPENSE, amount = 5, categoryId = from))
        db.dao().insertBudget(BudgetEntity(categoryId = from, amount = 100, validFrom = day))
        db.dao().insertBudget(BudgetEntity(categoryId = null, amount = 900, validFrom = day))
        assertEquals(3, repository.usageOf(from))
        val spent = repository.spentIn(december).first()

        repository.deleteCategory(from, to)

        assertEquals(spent, repository.spentIn(december).first())
        assertEquals(3, repository.usageOf(to))
        assertEquals(listOf<Long?>(null), db.dao().budgets().map { it.categoryId })
        assertFalse(repository.categories.first().any { it.id == from })
    }

    @Test fun unusedCategoryNeedsNoTarget() = runBlocking {
        val id = category("health").id
        repository.deleteCategory(id, null)
        assertFalse(repository.categories.first().any { it.id == id })
    }

    @Test fun deleteUsedCategoryWithoutTargetFails() {
        val id = runBlocking { category("groceries").id.also { repository.add(entry(it, 1)) } }
        assertRefused { repository.deleteCategory(id, null) }
    }

    @Test fun deleteCategoryToOtherKindFails() {
        val id = runBlocking { category("groceries").id.also { repository.add(entry(it, 1)) } }
        assertRefused { repository.deleteCategory(id, category("salary").id) }
    }

    @Test fun deleteCategoryIntoItselfFails() {
        val id = runBlocking { category("groceries").id.also { repository.add(entry(it, 1)) } }
        assertRefused { repository.deleteCategory(id, id) }
    }

    @Test fun deleteLastCategoryOfKindFails() {
        runBlocking {
            repository.deleteCategory(category("salary").id, null)
            repository.deleteCategory(category("gift").id, null)
        }
        assertRefused { repository.deleteCategory(category("income_other").id, null) }
    }

    @Test fun newCategoryGoesToTheEndOfItsKind() = runBlocking {
        val id = repository.saveCategory(Category(0, Kind.INCOME, null, "Rent", "olive", "home", 0))
        assertEquals(id, categories(Kind.INCOME).last().id)
        assertEquals(3, categories(Kind.INCOME).last().position)
    }

    @Test fun savingAnExistingCategoryKeepsItsPlace() = runBlocking {
        val old = category("housing")
        assertEquals(old.id, repository.saveCategory(old.copy(key = null, name = "Home", color = "brown", position = 99)))
        assertEquals(old.copy(key = null, name = "Home", color = "brown"), categories(Kind.EXPENSE)[2])
    }

    @Test fun reorderSetsPositions() = runBlocking {
        val ids = categories(Kind.INCOME).map { it.id }
        repository.reorder(Kind.INCOME, ids.reversed())
        assertEquals(ids.reversed(), categories(Kind.INCOME).map { it.id })
    }

    @Test fun changingADeletedEntryFails() = runBlocking {
        val id = repository.add(entry(category("groceries").id, 100))
        val entry = repository.delete(id)!!
        assertTrue(runCatching { repository.update(entry) }.isFailure)
        assertTrue(repository.entries.first().isEmpty())
    }

    @Test fun changedBudgetLeavesEarlierMonths() = runBlocking {
        repository.setBudget(null, 100_000, november)
        repository.setBudget(null, 90_000, december)
        repository.setBudget(null, 80_000, december)
        assertEquals(100_000L, repository.budgetsIn(november).first().total)
        assertEquals(80_000L, repository.budgetsIn(december).first().total)
        assertEquals(80_000L, repository.budgetsIn(january).first().total)
        repository.setBudget(null, null, december)
        assertEquals(100_000L, repository.budgetsIn(november).first().total)
        assertNull(repository.budgetsIn(december).first().total)
        assertEquals(2, db.dao().budgets().size)
    }

    @Test fun totalAndCategoryBudgetsAreIndependent() = runBlocking {
        val groceries = category("groceries").id
        repository.setBudget(null, 100_000, december)
        repository.setBudget(groceries, 25_000, december)
        repository.setBudget(null, null, december)
        assertEquals(Budgets(null, mapOf(groceries to 25_000L)), repository.budgetsIn(december).first())
    }

    @Test fun budgetNeedsAnAmountAndAnExpenseCategory() {
        val (groceries, salary) = runBlocking { category("groceries").id to category("salary").id }
        assertRefused { repository.setBudget(groceries, 0, december) }
        assertRefused { repository.setBudget(salary, 100, december) }
    }

    @Test fun aBudgetAloneFixesTheCurrency() = runBlocking {
        assertFalse(repository.hasAmounts.first())
        repository.setBudget(null, 50_000, december)
        assertTrue(repository.hasAmounts.first())
        repository.setBudget(null, null, december)
        assertFalse(repository.hasAmounts.first())
    }

    @Test fun sumsMatchTheEntriesOfTheMonth() = runBlocking {
        val groceries = category("groceries").id
        val salary = category("salary").id
        repository.add(entry(groceries, 100, "2026-12-01"))
        repository.add(entry(groceries, 20, "2026-12-31"))
        repository.add(entry(groceries, 3, "2027-01-01"))
        repository.add(entry(salary, 5000, "2026-12-10", Kind.INCOME))
        val sums = repository.sumsIn(december).first()
        assertEquals(setOf(CategorySum(groceries, Kind.EXPENSE, 120), CategorySum(salary, Kind.INCOME, 5000)), sums.toSet())
        assertEquals(repository.spentIn(december).first(), sums.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount })
        assertEquals(listOf(20L, 100L), repository.entriesOf(groceries, december).first().map { it.amount })
        assertEquals(DateRange(d("2026-12-01"), d("2027-01-01")), repository.entryDates.first())
    }

    @Test fun noDatesWithoutEntries() = runBlocking { assertNull(repository.entryDates.first()) }
}
