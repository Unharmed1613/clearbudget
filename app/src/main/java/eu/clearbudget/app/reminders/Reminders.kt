package eu.clearbudget.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import eu.clearbudget.app.core.REMINDER_TIME
import eu.clearbudget.app.core.isReminderDue
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Settings
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Creates the Due entries of the day and reminds of them, whether the app is open or not. */
object Reminders {
    /** A failure is logged and never crashes the app; the next alarm or start tries again. */
    private val logErrors = CoroutineExceptionHandler { _, e -> Log.e("Reminders", "Check failed", e) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + logErrors)

    /** One at a time, so that the alarm and an opened app do not get in each other's way. */
    private val mutex = Mutex()

    /** Call whenever the app comes to the front and when a new day begins in it. */
    fun onAppOpened(context: Context) {
        val app = context.applicationContext
        scope.launch { opened(app, LocalDateTime.now()) }
    }

    /** For receivers: runs [check] and keeps the process alive until it is done. */
    internal fun checkAsync(context: Context, pending: BroadcastReceiver.PendingResult) {
        val app = context.applicationContext
        scope.launch {
            try {
                check(app, LocalDateTime.now())
            } finally {
                pending.finish()
            }
        }
    }

    /** Someone looks at the app, which shows what is due: no notification is needed any more today. */
    internal suspend fun opened(context: Context, now: LocalDateTime) = mutex.withLock {
        Notifier.createChannel(context)
        DailyAlarm.schedule(context, now)
        BudgetRepository(BudgetDb.shared(context)).generateDue(now.toLocalDate())
        Notifier.cancel(context)
        if (now.toLocalTime() >= REMINDER_TIME) Settings(context).setRemindedThrough(now.toLocalDate())
    }

    /** The alarm, or something that may have swallowed it: restart, update, another time or time zone. */
    internal suspend fun check(context: Context, now: LocalDateTime) = mutex.withLock {
        // First the next alarm, so that a failure below never breaks the chain.
        DailyAlarm.schedule(context, now)
        val today = now.toLocalDate()
        val repository = BudgetRepository(BudgetDb.shared(context))
        repository.generateDue(today)
        if (now.toLocalTime() < REMINDER_TIME) return@withLock
        val settings = Settings(context)
        if (settings.dueReminders.first()) {
            val due = repository.due.first().filter { it.date <= today }
            if (isReminderDue(due.map { it.date }, settings.remindedThrough.first(), today)) {
                Notifier.createChannel(context)
                // Not remembered while Android blocks it, so it still comes once notifications are allowed.
                if (!NotificationPermission.canPost(context)) return@withLock
                Notifier.show(context, due, settings.chosenCurrency.first())
            }
        }
        settings.setRemindedThrough(today)
    }
}
