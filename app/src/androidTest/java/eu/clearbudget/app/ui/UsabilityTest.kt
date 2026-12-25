package eu.clearbudget.app.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Shows that the check in Usability.kt finds what it is there for. */
@RunWith(AndroidJUnit4::class)
class UsabilityTest : AppTest() {
    private fun problems(content: @Composable () -> Unit): List<String> {
        rule.activity.runOnUiThread { rule.activity.setContent { Row(Modifier.safeDrawingPadding()) { content() } } }
        rule.waitForIdle()
        return rule.usabilityProblems()
    }

    @Test fun findsAButtonWithoutALabel() {
        val found = problems { Box(Modifier.size(48.dp).clickable {}) }
        assertTrue("$found", found.single().startsWith("no label"))
    }

    @Test fun findsSmallButtonsSideBySide() {
        val found = problems { for (name in listOf("a", "b")) Box(Modifier.size(20.dp).semantics { contentDescription = name }.clickable {}) }
        assertEquals(listOf("a and b are too close"), found)
    }

    @Test fun findsTwoButtonsAlike() {
        assertEquals(listOf("Skip twice"), problems { repeat(2) { Button({}) { Text("Skip") } } })
    }

    @Test fun acceptsGoodButtons() = assertEquals(emptyList<String>(), problems { Button({}) { Text("Save") } })
}
