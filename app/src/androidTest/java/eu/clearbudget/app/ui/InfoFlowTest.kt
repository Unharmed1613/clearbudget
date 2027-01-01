package eu.clearbudget.app.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** The info page all clear apps share, as this app shows it. */
@RunWith(AndroidJUnit4::class)
class InfoFlowTest : AppTest() {
    @Test fun theMenuLeadsToPrivacyAndTerms() {
        show(override = germanPhone)
        openMenu("Info")
        waitFor("Entwickelt von Timo Genzen")
        for (link in listOf("Datenschutz", "Impressum", "Nutzungsbedingungen")) rule.onNode(hasText(link)).performScrollTo()
        tap("Zurück")
        waitFor("1")
        assertFalse(isShown("Entwickelt von Timo Genzen"))
    }

    @Test fun backLeavesTheLicenseStepByStep() {
        show(override = germanPhone)
        openMenu("Info")
        tap("Verwendete Bibliotheken")
        waitFor("Gson")
        tap("Apache License 2.0")
        waitGone("Gson")
        tap("Zurück")
        waitFor("Gson")
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("Entwickelt von Timo Genzen")
    }

    @Test fun theSettingsNoLongerRepeatIt() {
        show(override = germanPhone)
        openMenu("Einstellungen")
        waitFor("Darstellung")
        assertFalse(isShown("Info"))
    }
}
