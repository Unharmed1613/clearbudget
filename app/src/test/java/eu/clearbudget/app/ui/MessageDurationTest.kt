package eu.clearbudget.app.ui

import androidx.compose.material3.SnackbarDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageDurationTest {
    @Test fun undoWaitsForPeopleUsingTalkBack() {
        assertEquals(SnackbarDuration.Indefinite, messageDuration(canUndo = true, touchExploration = true))
        assertEquals(SnackbarDuration.Long, messageDuration(canUndo = true, touchExploration = false))
    }

    @Test fun aMessageWithoutUndoGoesAwayByItself() {
        assertEquals(SnackbarDuration.Short, messageDuration(canUndo = false, touchExploration = true))
        assertEquals(SnackbarDuration.Short, messageDuration(canUndo = false, touchExploration = false))
    }
}
