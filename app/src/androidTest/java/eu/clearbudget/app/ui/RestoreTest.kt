package eu.clearbudget.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the activity as it is, in the language of the phone, because saved state belongs to its own content. */
@RunWith(AndroidJUnit4::class)
class RestoreTest : AppTest() {
    @Test fun inputSurvivesTurningThePhone() {
        tap("1")
        tap("2")
        rule.activityRule.scenario.recreate()
        rule.waitUntil("the amount is back", 20_000) { isShown("12\u00a0€") || isShown("€12") }
    }
}
