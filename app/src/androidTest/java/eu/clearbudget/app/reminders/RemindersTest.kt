package eu.clearbudget.app.reminders

import android.app.Notification
import android.app.NotificationManager
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.RecurringDraft
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.allowNotifications
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The check at nine and opening the app, with real notifications and a database in memory. */
@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val settings = Settings(context)
    private val today = LocalDate.now()
    private val nine = today.atTime(9, 0)
    private lateinit var db: BudgetDb
    private lateinit var repository: BudgetRepository

    @Before fun open() {
        allowNotifications()
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        BudgetDb.instance = db
        repository = BudgetRepository(db)
        manager.cancelAll()
        runBlocking {
            settings.setCurrency("EUR")
            settings.setDueReminders(true)
            settings.setRemindedThrough(null)
        }
    }

    @After fun close() {
        // Also puts the alarm back, which the tests have set for other days.
        runBlocking {
            settings.setRemindedThrough(null)
            Reminders.opened(context, LocalDateTime.now())
        }
        BudgetDb.instance = null
        db.close()
    }

    private suspend fun recurring(name: String, next: LocalDate = today) {
        val housing = repository.categories.first().first { it.key == "housing" }.id
        repository.saveRecurring(0, RecurringDraft(name, Kind.EXPENSE, 85_000, housing, Interval.MONTHLY, next), today)
    }

    /** The notifications of the app once there are [count], or what there is after twenty seconds. */
    private suspend fun shown(count: Int): List<Notification> {
        // Posting takes a moment; for "none" give a wrong one the time to appear.
        if (count == 0) delay(1_000)
        for (i in 1..200) if (manager.activeNotifications.size != count) delay(100)
        return manager.activeNotifications.map { it.notification }
    }

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Test fun oneNotificationForAll() = runBlocking {
        recurring("Miete")
        recurring("Strom")
        Reminders.check(context, nine)
        val text = shown(1).single().text()
        assertTrue(text, "Miete" in text && "Strom" in text)
    }

    @Test fun beforeNineNothingIsShown() = runBlocking {
        recurring("Miete")
        Reminders.check(context, nine.minusMinutes(1))
        assertEquals(0, shown(0).size)
        Reminders.check(context, nine)
        val title = shown(1).single().extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        assertTrue(title, "Miete" in title)
    }

    @Test fun noSecondReminderForTheSame() = runBlocking {
        recurring("Miete")
        Reminders.check(context, nine)
        assertEquals(1, shown(1).size)
        manager.cancelAll()
        Reminders.check(context, nine.plusDays(1))
        assertEquals(0, shown(0).size)
    }

    @Test fun switchedOffShowsNothing() = runBlocking {
        settings.setDueReminders(false)
        recurring("Miete", today.plusDays(1))
        Reminders.check(context, nine.plusDays(1))
        assertEquals(0, shown(0).size)
        assertEquals(1, repository.due.first().size)
    }

    @Test fun openingTheAppCountsAsSeen() = runBlocking {
        recurring("Miete")
        Reminders.check(context, nine)
        assertEquals(1, shown(1).size)
        settings.setRemindedThrough(null)
        Reminders.opened(context, nine.plusMinutes(5))
        assertEquals(0, shown(0).size)
        assertEquals(today, settings.remindedThrough.first())
    }

    @Test fun theCheckCreatesWhatIsDue() = runBlocking {
        recurring("Miete", today.plusDays(1))
        assertEquals(0, repository.due.first().size)
        Reminders.check(context, nine.plusDays(1))
        assertEquals(1, repository.due.first().size)
        assertEquals(1, shown(1).size)
    }
}
