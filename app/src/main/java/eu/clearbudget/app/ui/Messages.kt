package eu.clearbudget.app.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eu.clearbudget.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

/**
 * A line at the edge of the screen; with [undo] it offers "Undo". [onExpired] runs once that can no longer be
 * tapped, because the line was replaced, dismissed or cleared; never after an undo.
 */
class Message(val text: @Composable () -> String, val onExpired: (suspend () -> Unit)? = null, val undo: (suspend () -> Unit)? = null)

/**
 * The one place for messages of all screens. It outlives a single screen, so "Undo" still works after
 * the screen that offered it was left or the phone was turned.
 */
object Messages {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _current = MutableStateFlow<Message?>(null)
    val current: StateFlow<Message?> = _current.asStateFlow()

    fun show(message: Message) = expire(_current.getAndUpdate { message })

    /** Something could not be written; nothing was changed. */
    fun showSaveFailed() = show(Message({ stringResource(R.string.save_failed) }))

    fun undo(message: Message) {
        if (!_current.compareAndSet(message, null)) return
        scope.launch { runCatching { message.undo?.invoke() }.onFailure { showSaveFailed() } }
    }

    fun dismiss(message: Message) { if (_current.compareAndSet(message, null)) expire(message) }

    fun clear() = expire(_current.getAndUpdate { null })

    private fun expire(message: Message?) {
        val last = message?.onExpired ?: return
        scope.launch { runCatching { last() }.onFailure { Log.e("Messages", "Cleaning up failed", it) } }
    }
}
