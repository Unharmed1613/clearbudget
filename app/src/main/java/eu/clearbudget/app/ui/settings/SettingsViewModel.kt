package eu.clearbudget.app.ui.settings

import android.app.Application
import android.util.Log
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.R
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsData(
    val saveWithButton: Boolean,
    /** Null while the currency follows the region of the phone. */
    val chosenCurrency: String?,
    /** With any stored amount the currency is fixed (ADR 0001). */
    val currencyFixed: Boolean,
    val appearance: Appearance,
    val dueReminders: Boolean,
    val receiptsInGallery: Boolean,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BudgetRepository(BudgetDb.shared(application))
    private val settings = Settings(application)
    private val receipts = ReceiptStore(application, repository)

    /** Null until read. */
    val data: StateFlow<SettingsData?> =
        combine(settings.saveWithButton, settings.chosenCurrency, repository.hasAmounts, settings.appearance, settings.dueReminders) {
                saveWithButton, currency, fixed, appearance, reminders ->
            SettingsData(saveWithButton, currency, fixed, appearance, reminders, receiptsInGallery = false)
        }.combine(settings.receiptsInGallery) { data, inGallery -> data.copy(receiptsInGallery = inGallery) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _currencies = MutableStateFlow<List<CurrencyOption>>(emptyList())
    val currencies: StateFlow<List<CurrencyOption>> = _currencies.asStateFlow()

    fun setSaveWithButton(on: Boolean) { viewModelScope.launch { settings.setSaveWithButton(on) } }

    fun setDueReminders(on: Boolean) { viewModelScope.launch { settings.setDueReminders(on) } }

    /** Copying many photos takes a while; if it fails after the screen was left, the message still appears. */
    fun setReceiptsInGallery(on: Boolean) {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                receipts.showInGallery(on)
            } catch (e: Exception) {
                Log.e("Settings", "The gallery could not be changed", e)
                Messages.showSaveFailed()
            }
        }
    }

    /** Up to Android 9 the gallery needs a permission, and it was refused. */
    fun storageDenied(on: Boolean) = Messages.show(Message({ stringResource(if (on) R.string.storage_denied else R.string.storage_denied_off) }))

    fun setAppearance(value: Appearance) { viewModelScope.launch { settings.setAppearance(value) } }

    /**
     * Checks again that no amount is stored, whatever the screen showed. A pending "Undo" is dropped first:
     * it would bring an amount back in the wrong currency (ADR 0001).
     */
    fun setCurrency(code: String) {
        Messages.clear()
        viewModelScope.launch { if (!repository.hasAmounts.first()) settings.setCurrency(code) }
    }

    /** Prepares the list off the main thread; sorting some 200 names by language takes a moment. */
    fun loadCurrencies(selected: String, locale: Locale) {
        viewModelScope.launch(Dispatchers.Default) {
            _currencies.value = currencyOptions(
                codes = Currency.getAvailableCurrencies().map { it.currencyCode },
                selected = selected,
                locale = locale,
                isInUse = ::isMoneyCode,
                nameOf = { currencyName(it, locale) },
            )
        }
    }
}
