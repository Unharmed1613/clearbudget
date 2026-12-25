package eu.clearbudget.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFormatTest {
    private val photo = "0f8fad5b-d9cb-469f-a165-70867728950e.jpg"
    private val sample = BackupData(
        formatVersion = 1, createdOn = "2026-12-24", appVersion = "1.0",
        settings = BackupSettings(currency = "EUR", saveWithButton = true, appearance = "DARK", dueReminders = false),
        accounts = listOf(BackupAccount(1, null)),
        categories = listOf(
            BackupCategory(1, "EXPENSE", "groceries", null, "green", "basket", 0),
            BackupCategory(2, "EXPENSE", null, "Hund 🐕", "blue", "home", 1),
            BackupCategory(3, "INCOME", "salary", null, "green", "banknote", 0),
        ),
        entries = listOf(
            BackupEntry(1, 1, "EXPENSE", 1_250, 1, "2026-12-24", "Zeile 1\nZeile 2 🧀", photo, 77),
            BackupEntry(2, 1, "INCOME", 285_000, 3, "2026-12-01", null, null, 78),
        ),
        recurring = listOf(BackupRecurring(5, 1, "Miete", "EXPENSE", 85_000, 2, "MONTHLY", "2026-10-31", "2026-12-24")),
        due = listOf(BackupDue(8, 5, 1, "2026-11-30", "Miete", "EXPENSE", 85_000, 2), BackupDue(9, null, 1, "2026-11-30", "Abo", "EXPENSE", 999, 1)),
        budgets = listOf(BackupBudget(1, null, 100_000, "2026-12-01"), BackupBudget(2, 1, null, "2026-12-01")),
        receipts = listOf(photo),
    )

    @Test fun everythingComesBack() = assertEquals(DecodedBackup.Ok(sample), decodeBackup(encodeBackup(sample)))

    @Test fun theVersionIsInTheText() = assertTrue("\"formatVersion\":1" in encodeBackup(sample))

    @Test fun aNewerVersionIsNotGuessed() {
        assertEquals(DecodedBackup.TooNew, decodeBackup("""{"formatVersion":2,"somethingElse":[]}"""))
        assertEquals(DecodedBackup.TooNew, decodeBackup(encodeBackup(sample.copy(formatVersion = 2))))
    }

    @Test fun unknownFieldsAreIgnored() =
        assertEquals(DecodedBackup.Ok(sample), decodeBackup(encodeBackup(sample).replaceFirst("{", """{"extra":{"a":1},""")))

    @Test fun anEntryMayNameAPhotoThatIsNotInTheFile() {
        val data = sample.copy(receipts = emptyList())
        assertEquals(DecodedBackup.Ok(data), decodeBackup(encodeBackup(data)))
    }

    @Test fun withoutAmountsNoCurrencyIsNeeded() {
        val data = sample.copy(
            settings = sample.settings.copy(currency = null), entries = emptyList(), recurring = emptyList(), due = emptyList(),
            budgets = sample.budgets.drop(1),
        )
        assertEquals(DecodedBackup.Ok(data), decodeBackup(encodeBackup(data)))
    }

    @Test fun textThatIsNoBackupIsDamaged() {
        val text = encodeBackup(sample)
        for (bad in listOf("", "{}", "[]", "null", "x", text.dropLast(1), text.take(text.length / 2), text.replace("1250", "\"a\""), """{"formatVersion":0}""")) {
            assertEquals(bad.take(40), DecodedBackup.Damaged, decodeBackup(bad))
        }
    }

    @Test fun whatCannotBeStoredIsDamaged() {
        val s = sample
        val entry = s.entries[0]
        val rule = s.recurring[0]
        val due = s.due[0]
        fun entry(new: BackupEntry) = s.copy(entries = listOf(new))
        val bad = mapOf(
            "date of the backup" to s.copy(createdOn = "today"),
            "account twice" to s.copy(accounts = s.accounts + s.accounts),
            "category twice" to s.copy(categories = s.categories + s.categories[0]),
            "entry twice" to s.copy(entries = s.entries + entry),
            "rule twice" to s.copy(recurring = listOf(rule, rule)),
            "due twice" to s.copy(due = s.due + due.copy(date = "2026-12-31")),
            "budget twice" to s.copy(budgets = s.budgets + s.budgets[0]),
            "id 0" to entry(entry.copy(id = 0)),
            "unknown category" to entry(entry.copy(categoryId = 99)),
            "unknown account" to entry(entry.copy(accountId = 2)),
            "category of the other kind" to entry(entry.copy(categoryId = 3)),
            "entry of 0" to entry(entry.copy(amount = 0)),
            "entry below 0" to entry(entry.copy(amount = -1)),
            "rule of 0" to s.copy(recurring = listOf(rule.copy(amount = 0))),
            "due of 0" to s.copy(due = listOf(due.copy(amount = 0))),
            "budget of 0" to s.copy(budgets = listOf(s.budgets[0].copy(amount = 0))),
            "no such day" to entry(entry.copy(date = "2026-02-30")),
            "day of a rule" to s.copy(recurring = listOf(rule.copy(anchor = "x"))),
            "generated through" to s.copy(recurring = listOf(rule.copy(generatedThrough = "x"))),
            "day of a budget" to s.copy(budgets = listOf(s.budgets[0].copy(validFrom = "x"))),
            "unknown kind" to entry(entry.copy(kind = "GIFT")),
            "unknown kind of category" to s.copy(categories = s.categories + BackupCategory(4, "GIFT", null, "x", "blue", "home", 0)),
            "unknown interval" to s.copy(recurring = listOf(rule.copy(interval = "DAILY"))),
            "no income category" to s.copy(categories = s.categories.take(2), entries = listOf(entry)),
            "no account" to s.copy(accounts = emptyList(), entries = emptyList(), recurring = emptyList(), due = emptyList()),
            "budget for income" to s.copy(budgets = listOf(BackupBudget(3, 3, 100, "2026-12-01"))),
            "due of an unknown rule" to s.copy(due = listOf(due.copy(recurringId = 6))),
            "same rule due twice a day" to s.copy(due = listOf(due, due.copy(id = 10))),
            "no currency" to s.copy(settings = s.settings.copy(currency = null)),
            "unknown currency" to s.copy(settings = s.settings.copy(currency = "EURO")),
            "path as photo of an entry" to entry(entry.copy(receiptFile = "../budget.db")),
            "path as photo" to s.copy(receipts = listOf("../budget.db")),
        )
        for ((what, data) in bad) assertEquals(what, DecodedBackup.Damaged, decodeBackup(encodeBackup(data)))
    }
}
