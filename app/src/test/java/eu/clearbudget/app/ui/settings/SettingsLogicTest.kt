package eu.clearbudget.app.ui.settings

import eu.clearbudget.app.R
import eu.clearbudget.app.cloud.CloudService
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLogicTest {
    @Test fun theCloudIsOnlyMentionedWhenOffered() {
        assertEquals(R.string.info_privacy_local, privacyText(emptyList()))
        assertEquals(R.string.info_privacy, privacyText(listOf(CloudService.KOOFR)))
    }

    private val names = mapOf("EUR" to "Euro", "USD" to "US-Dollar", "CHF" to "Schweizer Franken", "DEM" to "Deutsche Mark", "XAU" to "Gold")

    @Test fun currenciesInUseSortedByName() {
        val options = currencyOptions(names.keys, "EUR", Locale.GERMAN, isInUse = { it in setOf("EUR", "USD", "CHF") }, nameOf = { names.getValue(it) })
        assertEquals(listOf("EUR", "CHF", "USD"), options.map { it.code })
        assertEquals("Euro", options.first().name)
    }

    @Test fun selectedCurrencyStaysEvenIfNoLongerInUse() {
        val options = currencyOptions(names.keys, "DEM", Locale.GERMAN, isInUse = { it == "EUR" }, nameOf = { names.getValue(it) })
        assertEquals(listOf("DEM", "EUR"), options.map { it.code })
    }

    @Test fun selectedCodeUnknownToTheListIsAdded() {
        val options = currencyOptions(listOf("EUR"), "ABC", Locale.ENGLISH, isInUse = { true }, nameOf = { if (it == "EUR") "Euro" else it })
        assertEquals(listOf("ABC", "EUR"), options.map { it.code })
    }

    @Test fun metalsAndTestCodesAreNoMoney() {
        assertTrue(isMoneyCode("EUR"))
        assertTrue(isMoneyCode("JPY"))
        assertFalse(isMoneyCode("XAU"))
        assertFalse(isMoneyCode("XTS"))
        assertFalse(isMoneyCode("XXX"))
        assertFalse(isMoneyCode("CHE"))
    }

    @Test fun currencyNamesAreLocalized() {
        assertEquals("Euro", currencyName("EUR", Locale.GERMAN))
        assertEquals("NOPE", currencyName("NOPE", Locale.GERMAN))
    }
}
