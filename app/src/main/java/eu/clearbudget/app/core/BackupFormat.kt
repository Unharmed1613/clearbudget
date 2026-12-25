package eu.clearbudget.app.core

import java.time.LocalDate
import java.util.Currency
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Version of `data.json` in a Backup; see docs/adr/0006. A change that older apps would misread needs a new one. */
const val BACKUP_FORMAT = 1

/**
 * `data.json` in a Backup. Classes of its own, so that a change to a table never changes the file by accident.
 * Dates are ISO dates, amounts are in the smallest unit of the currency (ADR 0001).
 */
@Serializable
data class BackupData(
    val formatVersion: Int,
    val createdOn: String,
    val appVersion: String,
    val settings: BackupSettings,
    val accounts: List<BackupAccount>,
    val categories: List<BackupCategory>,
    val entries: List<BackupEntry>,
    val recurring: List<BackupRecurring>,
    val due: List<BackupDue>,
    val budgets: List<BackupBudget>,
    /** Names of the photos in the file. An Entry may name one that is missing here. */
    val receipts: List<String>,
)

@Serializable
data class BackupSettings(val currency: String?, val saveWithButton: Boolean, val appearance: String, val dueReminders: Boolean)

@Serializable
data class BackupAccount(val id: Long, val name: String?)

@Serializable
data class BackupCategory(
    val id: Long, val kind: String, val key: String?, val name: String?, val color: String, val symbol: String, val position: Int,
)

@Serializable
data class BackupEntry(
    val id: Long, val accountId: Long, val kind: String, val amount: Long, val categoryId: Long, val date: String,
    val note: String?, val receiptFile: String?, val createdAt: Long,
)

@Serializable
data class BackupRecurring(
    val id: Long, val accountId: Long, val name: String, val kind: String, val amount: Long, val categoryId: Long,
    val interval: String, val anchor: String, val generatedThrough: String?,
)

@Serializable
data class BackupDue(
    val id: Long, val recurringId: Long?, val accountId: Long, val date: String, val name: String, val kind: String,
    val amount: Long, val categoryId: Long,
)

@Serializable
data class BackupBudget(val id: Long, val categoryId: Long?, val amount: Long?, val validFrom: String)

sealed interface DecodedBackup {
    data class Ok(val data: BackupData) : DecodedBackup
    data object TooNew : DecodedBackup
    data object Damaged : DecodedBackup
}

private val json = Json { ignoreUnknownKeys = true }

fun encodeBackup(data: BackupData): String = json.encodeToString(BackupData.serializer(), data)

/** Reads `data.json`. [DecodedBackup.Ok] only if everything in it can be stored as it is. */
fun decodeBackup(text: String): DecodedBackup = try {
    val tree = json.parseToJsonElement(text).jsonObject
    val version = tree["formatVersion"]?.jsonPrimitive?.intOrNull ?: 0
    when {
        version > BACKUP_FORMAT -> DecodedBackup.TooNew
        version < BACKUP_FORMAT -> DecodedBackup.Damaged
        else -> {
            val data = json.decodeFromJsonElement(BackupData.serializer(), tree)
            if (data.canBeStored()) DecodedBackup.Ok(data) else DecodedBackup.Damaged
        }
    }
} catch (_: SerializationException) {
    DecodedBackup.Damaged
} catch (_: IllegalArgumentException) {
    DecodedBackup.Damaged
}

/** Everything the tables and the app rely on. */
private fun BackupData.canBeStored(): Boolean {
    val accountIds = accounts.map { it.id }.toSet()
    val kinds = categories.associate { it.id to it.kind }
    val ruleIds = recurring.map { it.id }.toSet()
    fun fits(accountId: Long, categoryId: Long, kind: String, amount: Long) =
        accountId in accountIds && kinds[categoryId] == kind && amount > 0
    val hasAmounts = entries.isNotEmpty() || recurring.isNotEmpty() || due.isNotEmpty() || budgets.any { it.amount != null }
    val currency = settings.currency
    return isDay(createdOn) &&
        listOf(accounts.map { it.id }, categories.map { it.id }, entries.map { it.id }, recurring.map { it.id }, due.map { it.id }, budgets.map { it.id })
            .all { ids -> ids.all { it > 0 } && ids.toSet().size == ids.size } &&
        // The app writes to account 1 as long as there is only one (ADR 0005).
        1L in accountIds &&
        categories.all { isKind(it.kind) } && Kind.entries.all { it.name in kinds.values } &&
        entries.all { fits(it.accountId, it.categoryId, it.kind, it.amount) && isDay(it.date) && (it.receiptFile == null || isReceiptName(it.receiptFile)) } &&
        recurring.all {
            fits(it.accountId, it.categoryId, it.kind, it.amount) && Interval.entries.any { interval -> interval.name == it.interval } &&
                isDay(it.anchor) && (it.generatedThrough == null || isDay(it.generatedThrough))
        } &&
        due.all { fits(it.accountId, it.categoryId, it.kind, it.amount) && isDay(it.date) && (it.recurringId == null || it.recurringId in ruleIds) } &&
        due.filter { it.recurringId != null }.let { list -> list.distinctBy { it.recurringId to it.date }.size == list.size } &&
        budgets.all {
            isDay(it.validFrom) && (it.amount == null || it.amount > 0) && (it.categoryId == null || kinds[it.categoryId] == Kind.EXPENSE.name)
        } &&
        (if (currency == null) !hasAmounts else runCatching { Currency.getInstance(currency) }.isSuccess) &&
        receipts.all(::isReceiptName)
}

private fun isKind(name: String) = Kind.entries.any { it.name == name }

private fun isDay(text: String) = runCatching { LocalDate.parse(text) }.isSuccess
