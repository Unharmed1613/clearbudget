package eu.clearbudget.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
class RecurringRepositoryTest {
    private lateinit var db: BudgetDb
    private lateinit var repository: BudgetRepository

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        repository = BudgetRepository(db)
    }

    @After fun close() = db.close()

    private fun d(text: String) = LocalDate.parse(text)

    private val today = d("2026-12-23")

    private suspend fun category(key: String) = repository.categories.first().first { it.key == key }

    private suspend fun draft(next: String? = "2026-12-31", amount: Long = 85_000, interval: Interval = Interval.MONTHLY, name: String = "Miete") =
        RecurringDraft(name, Kind.EXPENSE, amount, category("housing").id, interval, next?.let(::d))

    private suspend fun due() = repository.due.first()

    private suspend fun dueDates() = due().map { it.date.toString() }

    @Test fun everyMissedDateIsItsOwnDueEntry() = runBlocking {
        repository.saveRecurring(0, draft(), today)
        assertEquals(emptyList<Due>(), due())
        repeat(2) { repository.generateDue(d("2027-03-31")) }
        assertEquals(listOf("2026-12-31", "2027-01-31", "2027-02-28", "2027-03-31"), dueDates())
        assertEquals("Nothing counts before it is added", 0L, repository.spentIn(budgetMonthOf(d("2026-12-31"), 1)).first())
    }

    @Test fun dueTodayIsThereAtOnce() = runBlocking {
        repository.saveRecurring(0, draft(next = "2026-12-23"), today)
        assertEquals(listOf("2026-12-23"), dueDates())
        assertEquals(d("2027-01-23"), repository.recurring.first().single().next)
    }

    @Test fun skippedStaysSkippedUntilUndone() = runBlocking {
        repository.saveRecurring(0, draft(next = "2026-12-23"), today)
        val skipped = repository.skipDue(due().single().id)!!
        repository.generateDue(today)
        assertEquals(emptyList<Due>(), due())
        assertNull(repository.skipDue(skipped.id))
        repository.restoreDue(skipped)
        assertEquals(listOf(skipped), due())
    }

    @Test fun addingBooksOnTheDueDateAndCanBeUndone() = runBlocking {
        repository.saveRecurring(0, draft(), today)
        repository.generateDue(d("2027-01-05"))
        val due = due().single()
        val added = repository.addDue(due.id, due.toEntry(now = 7))!!
        assertNull(repository.addDue(due.id, due.toEntry(now = 8)))
        val entry = repository.entries.first().single()
        assertEquals(Entry(added.entryId, Kind.EXPENSE, 85_000, due.categoryId, d("2026-12-31"), "Miete", null, 7), entry)
        assertEquals(emptyList<Due>(), due())
        repository.undoAddDue(added)
        assertEquals(listOf(due), due())
        assertEquals(emptyList<Entry>(), repository.entries.first())
    }

    @Test fun aNewAmountCountsFromTheNextDateAndKeepsThe31st() = runBlocking {
        val id = repository.saveRecurring(0, draft(), today)
        repository.generateDue(d("2027-01-31"))
        repository.saveRecurring(id, draft(next = null, amount = 90_000), d("2027-01-31"))
        assertEquals(d("2027-02-28"), repository.recurringEntry(id)!!.next)
        repository.generateDue(d("2027-03-31"))
        assertEquals(
            listOf("2026-12-31" to 85_000L, "2027-01-31" to 85_000L, "2027-02-28" to 90_000L, "2027-03-31" to 90_000L),
            due().map { it.date.toString() to it.amount },
        )
    }

    @Test fun aNewDateStartsTheCountAnew() = runBlocking {
        val id = repository.saveRecurring(0, draft(), today)
        repository.saveRecurring(id, draft(next = "2027-01-15"), today)
        repository.generateDue(d("2027-02-28"))
        assertEquals(listOf("2027-01-15", "2027-02-15"), dueDates())
    }

    /** The form still showed the 31st when it became due and was handled. */
    @Test fun aNewIntervalCountsFromTheDateThatIsNextNow() = runBlocking {
        val id = repository.saveRecurring(0, draft(), today)
        repository.generateDue(d("2026-12-31"))
        repository.skipDue(due().single().id)
        repository.saveRecurring(id, draft(next = null, interval = Interval.YEARLY), d("2026-12-31"))
        assertEquals(emptyList<Due>(), due())
        assertEquals(d("2027-01-31"), repository.recurringEntry(id)!!.next)
        repository.generateDue(d("2028-01-31"))
        assertEquals(listOf("2027-01-31", "2028-01-31"), dueDates())
    }

    @Test fun aDateThatIsAlreadyOpenIsNotDoubled() = runBlocking {
        val id = repository.saveRecurring(0, draft(next = "2026-12-23"), today)
        repository.saveRecurring(id, draft(next = "2026-12-23", interval = Interval.WEEKLY), today)
        assertEquals(listOf("2026-12-23"), dueDates())
        assertEquals(d("2026-12-30"), repository.recurringEntry(id)!!.next)
    }

    @Test fun aClockSetBackDoublesNothing() = runBlocking {
        repository.saveRecurring(0, draft(), today)
        repository.generateDue(d("2027-01-31"))
        due().forEach { repository.skipDue(it.id) }
        repository.generateDue(today)
        repository.generateDue(d("2027-01-31"))
        assertEquals(emptyList<Due>(), due())
    }

    @Test fun deletingTakesOpenDueEntriesButNoEntries() = runBlocking {
        val id = repository.saveRecurring(0, draft(), today)
        repository.generateDue(d("2027-01-31"))
        val (first, second) = due()
        repository.addDue(first.id, first.toEntry(now = 1))
        val recurring = repository.recurringEntry(id)
        val deleted = repository.deleteRecurring(id)!!
        assertEquals(emptyList<Due>(), due())
        assertEquals(1, repository.entries.first().size)
        repository.restoreRecurring(deleted)
        assertEquals(listOf(second), due())
        assertEquals(recurring, repository.recurringEntry(id))
    }

    @Test fun aRecurringEntryAloneFixesTheCurrency() = runBlocking {
        assertFalse(repository.hasAmounts.first())
        val id = repository.saveRecurring(0, draft(), today)
        assertTrue(repository.hasAmounts.first())
        repository.deleteRecurring(id)
        assertFalse(repository.hasAmounts.first())
    }

    @Test fun incompleteDraftsAreRefused() = runBlocking {
        val good = draft()
        val salary = category("salary").id
        for (bad in listOf(good.copy(name = " "), good.copy(amount = 0), good.copy(categoryId = salary), good.copy(next = null))) {
            val error = runCatching { repository.saveRecurring(0, bad, today) }.exceptionOrNull()
            assertTrue("$bad gave $error", error is IllegalArgumentException)
        }
        assertEquals(emptyList<Recurring>(), repository.recurring.first())
        val gone = runCatching { repository.saveRecurring(99, good, today) }.exceptionOrNull()
        assertTrue("$gone", gone is IllegalStateException)
    }
}
