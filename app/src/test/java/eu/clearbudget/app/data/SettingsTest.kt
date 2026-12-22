package eu.clearbudget.app.data

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) {
        File(folder.root, "test.preferences_pb").toOkioPath()
    }
    private val settings by lazy {
        // The Okio storage: the default one cannot replace a file on a Windows PC outside Android.
        Settings(PreferenceDataStoreFactory.create(storage, scope = scope))
    }

    @After fun stop() = scope.cancel()

    @Test fun pinKeepsFirstCurrency() = runBlocking {
        settings.pinCurrency("EUR")
        settings.pinCurrency("USD")
        assertEquals("EUR", settings.chosenCurrency.first())
    }

    @Test fun setCurrencyOverridesPin() = runBlocking {
        settings.pinCurrency("EUR")
        settings.setCurrency("USD")
        assertEquals("USD", settings.chosenCurrency.first())
    }

    @Test fun defaultsAreDirectSaveAndSystem() = runBlocking {
        assertNull(settings.chosenCurrency.first())
        assertEquals(false, settings.saveWithButton.first())
        assertEquals(Appearance.SYSTEM, settings.appearance.first())
    }

    @Test fun choicesAreKept() = runBlocking {
        settings.setSaveWithButton(true)
        settings.setAppearance(Appearance.DARK)
        assertEquals(true, settings.saveWithButton.first())
        assertEquals(Appearance.DARK, settings.appearance.first())
    }

    @Test fun regionWithoutCurrencyGivesEuro() {
        assertEquals("EUR", defaultCurrencyCode(Locale.ENGLISH))
        assertEquals("USD", defaultCurrencyCode(Locale.US))
    }
}
