package eu.clearbudget.app.ui

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/** A phone in a language the app is not translated into. */
@RunWith(AndroidJUnit4::class)
class LanguageTest : AppTest() {
    @Test fun anUntranslatedLanguageIsEnglishWithItsOwnAmounts() {
        show(override = DeviceConfigurationOverride.Locales(LocaleList("fr-FR")))
        waitFor("Groceries")
        listOf("1", "2", "Decimal point", "5", "0").forEach(::tap)
        tap("Save 12,50\u00a0€ as Groceries")
        tap("Entries")
        waitFor("12,50\u00a0€")
    }
}
