package eu.clearbudget.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Fills a database file of its own, never the one of the app. */
@RunWith(AndroidJUnit4::class)
class ManyEntriesTest {
    @Test fun tenThousandEntriesAreReadQuickly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "many-entries-test.db"
        context.deleteDatabase(name)
        val db = BudgetDb.create(context, name)
        try {
            val repository = BudgetRepository(db)
            val today = LocalDate.now()
            val categories = repository.categories.first().filter { it.kind == Kind.EXPENSE }
            db.dao().insertEntries(
                (0 until 10_000).map {
                    Entry(
                        kind = Kind.EXPENSE, amount = 100L + it % 5_000, categoryId = categories[it % categories.size].id,
                        date = today.minusDays(it / 5L), note = "Note $it".takeIf { _ -> it % 3 == 0 }, createdAt = it.toLong(),
                    ).toEntity()
                },
            )
            val month = budgetMonthOf(today, 1)
            repository.setBudget(null, 100_000, month)
            // What the start screen waits for.
            val start = measureTimeMillis {
                repository.categories.first()
                assertTrue(repository.spentIn(month).first() > 0)
                assertEquals(100_000L, repository.budgetsIn(month).first().total)
            }
            assertTrue("Reading the start screen took $start ms", start < 500)
            val overview = measureTimeMillis { assertEquals(categories.size, repository.sumsIn(month).first().size) }
            assertTrue("Reading the overview took $overview ms", overview < 500)
            assertEquals(10_000, repository.entries.first().size)

            // Fifty weekly Recurring entries, and the app was not opened for a year.
            val yearAgo = today.minusYears(1)
            repeat(50) { repository.saveRecurring(0, RecurringDraft("Rule $it", Kind.EXPENSE, 1_000, categories[0].id, Interval.WEEKLY, yearAgo), yearAgo) }
            val catchingUp = measureTimeMillis { repository.generateDue(today) }
            val due = repository.due.first().size
            assertTrue("Only $due are due", due >= 50 * 52)
            assertTrue("Creating $due Due entries took $catchingUp ms", catchingUp < 2_000)
            val again = measureTimeMillis { repository.generateDue(today) }
            assertTrue("Finding nothing new took $again ms", again < 200)
            assertEquals(due, repository.due.first().size)
        } finally {
            db.close()
            // Kept on request, so that the app can be tried with it.
            if (InstrumentationRegistry.getArguments().getString("keep") != "true") context.deleteDatabase(name)
        }
    }
}
