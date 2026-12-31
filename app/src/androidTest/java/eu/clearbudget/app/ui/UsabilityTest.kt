package eu.clearbudget.app.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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

    @Test fun findsAButtonLyingOverAnother() {
        val found = problems {
            Box {
                Button({}, Modifier.width(200.dp)) { Text("Save") }
                Button({}, Modifier.padding(start = 150.dp).width(200.dp)) { Text("Seven") }
            }
        }
        assertEquals(listOf("Save and Seven lie over each other"), found)
    }

    @Test fun findsAButtonPushedOffTheScreen() {
        val found = problems { Box(Modifier.size(200.dp).clipToBounds()) { Button({}, Modifier.offset(y = 180.dp)) { Text("Save") } } }
        assertEquals(listOf("Save is cut off"), found)
    }

    @Test fun acceptsWhatCanBeScrolledTo() {
        val found = problems {
            Column(Modifier.size(200.dp).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(180.dp))
                Button({}) { Text("Save") }
            }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test fun acceptsGoodButtons() = assertEquals(emptyList<String>(), problems { Button({}) { Text("Save") } })
}
