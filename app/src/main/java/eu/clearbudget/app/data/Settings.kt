package eu.clearbudget.app.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import eu.clearbudget.app.core.BackupSettings
import java.io.File
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** A damaged settings file is replaced by the defaults instead of breaking every read. */
private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** ISO 4217 code of the currency used in the region of [locale], or "EUR" if there is none. */
fun defaultCurrencyCode(locale: Locale = Locale.getDefault()): String =
    runCatching { Currency.getInstance(locale)?.currencyCode }.getOrNull() ?: "EUR"

enum class Appearance { SYSTEM, LIGHT, DARK }

/** What holds only for this phone: neither Google's backup nor moving to a new phone takes it along. */
private object PhoneStore {
    @Volatile private var store: DataStore<Preferences>? = null

    fun of(context: Context): DataStore<Preferences> = store ?: synchronized(this) {
        store ?: PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) {
            File(context.applicationContext.noBackupFilesDir, "phone.preferences_pb")
        }.also { store = it }
    }
}

/** App settings in DataStore. */
class Settings(private val store: DataStore<Preferences>, private val phoneStore: DataStore<Preferences> = store) {
    constructor(context: Context) : this(context.applicationContext.settingsStore, PhoneStore.of(context))

    /** The stored currency, or null while it still follows the phone's region. */
    val chosenCurrency: Flow<String?> = read { it[CURRENCY] }

    /** True: tapping a Category only marks it and a button saves. */
    val saveWithButton: Flow<Boolean> = read { it[SAVE_WITH_BUTTON] ?: false }

    val appearance: Flow<Appearance> = read { prefs ->
        Appearance.entries.firstOrNull { it.name == prefs[APPEARANCE] } ?: Appearance.SYSTEM
    }

    /** Whether a notification comes when something is due. */
    val dueReminders: Flow<Boolean> = read { it[DUE_REMINDERS] ?: true }

    /** Whether copies of the Receipts lie in the gallery (ADR 0004). Another phone decides for itself. */
    val receiptsInGallery: Flow<Boolean> = read(phoneStore) { it[RECEIPTS_IN_GALLERY] ?: false }

    /** The last day whose Due entries the user was reminded of or has seen; null before the first. */
    val remindedThrough: Flow<LocalDate?> = read { it[REMINDED_THROUGH]?.let(LocalDate::parse) }

    /**
     * Fixes the currency for good before the first Entry is saved, so that a new language or region
     * never changes the meaning of stored amounts (ADR 0001). Does nothing if one is stored.
     */
    suspend fun pinCurrency(code: String) {
        store.edit { if (it[CURRENCY] == null) it[CURRENCY] = code }
    }

    suspend fun setCurrency(code: String) { store.edit { it[CURRENCY] = code } }

    /** Only for tests: as on a new phone. */
    @VisibleForTesting internal suspend fun clearCurrency() { store.edit { it -= CURRENCY } }

    suspend fun setSaveWithButton(on: Boolean) { store.edit { it[SAVE_WITH_BUTTON] = on } }

    suspend fun setAppearance(value: Appearance) { store.edit { it[APPEARANCE] = value.name } }

    suspend fun setDueReminders(on: Boolean) { store.edit { it[DUE_REMINDERS] = on } }

    suspend fun setReceiptsInGallery(on: Boolean) { phoneStore.edit { it[RECEIPTS_IN_GALLERY] = on } }

    suspend fun setRemindedThrough(date: LocalDate?) {
        store.edit { if (date == null) it -= REMINDED_THROUGH else it[REMINDED_THROUGH] = date.toString() }
    }

    suspend fun forBackup() = BackupSettings(chosenCurrency.first(), saveWithButton.first(), appearance.first().name, dueReminders.first())

    /** All at once. What the user was reminded of belongs to the replaced data. */
    suspend fun restore(backup: BackupSettings) {
        store.edit {
            if (backup.currency == null) it -= CURRENCY else it[CURRENCY] = backup.currency
            it[SAVE_WITH_BUTTON] = backup.saveWithButton
            it[APPEARANCE] = backup.appearance
            it[DUE_REMINDERS] = backup.dueReminders
            it -= REMINDED_THROUGH
        }
    }

    private fun <T> read(from: DataStore<Preferences> = store, value: (Preferences) -> T): Flow<T> = from.data.map { value(it) }.distinctUntilChanged()

    private companion object {
        val CURRENCY = stringPreferencesKey("currency")
        val SAVE_WITH_BUTTON = booleanPreferencesKey("save_with_button")
        val APPEARANCE = stringPreferencesKey("appearance")
        val DUE_REMINDERS = booleanPreferencesKey("due_reminders")
        val RECEIPTS_IN_GALLERY = booleanPreferencesKey("receipts_in_gallery")
        val REMINDED_THROUGH = stringPreferencesKey("reminded_through")
    }
}
