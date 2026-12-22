package eu.clearbudget.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eu.clearbudget.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A line at the edge of the screen; with [undo] it offers "Undo". */
class Message(val text: @Composable () -> String, val undo: (suspend () -> Unit)? = null)

/**
 * The one place for messages of all screens. It outlives a single screen, so "Undo" still works after
 * the screen that offered it was left or the phone was turned.
 */
object Messages {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _current = MutableStateFlow<Message?>(null)
    val current: StateFlow<Message?> = _current.asStateFlow()

    fun show(message: Message) { _current.value = message }

    /** Something could not be written; nothing was changed. */
    fun showSaveFailed() = show(Message({ stringResource(R.string.save_failed) }))

    fun undo(message: Message) {
        if (!_current.compareAndSet(message, null)) return
        scope.launch { runCatching { message.undo?.invoke() }.onFailure { showSaveFailed() } }
    }

    fun dismiss(message: Message) { _current.compareAndSet(message, null) }

    fun clear() { _current.value = null }
}
