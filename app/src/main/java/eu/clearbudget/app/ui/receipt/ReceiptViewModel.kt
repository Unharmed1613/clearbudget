package eu.clearbudget.app.ui.receipt

import android.app.Application
import android.net.Uri
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.clearbudget.app.R
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.CameraFiles
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads photos for a form; it goes on when the phone is turned meanwhile. */
class ReceiptViewModel(application: Application) : AndroidViewModel(application) {
    private val receipts = ReceiptStore(application, BudgetRepository(BudgetDb.shared(application)))
    val camera = CameraFiles(application)

    private val _importing = MutableStateFlow(false)

    /** True while a photo is read; until then nothing may be saved, or the photo would be missing. */
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    fun file(name: String): File = receipts.file(name)

    /** Stores the picture behind [uri] and tells its name to [onDone]; [temporary] is deleted afterwards. */
    fun import(uri: Uri, temporary: File? = null, onDone: (String) -> Unit) {
        if (_importing.value) return
        _importing.value = true
        viewModelScope.launch {
            try {
                onDone(receipts.import(uri))
            } catch (_: IOException) {
                Messages.show(Message({ stringResource(R.string.photo_failed) }))
            } finally {
                _importing.value = false
                temporary?.delete()
            }
        }
    }

    /** The camera was left without a photo. */
    fun discard(temporary: File) {
        viewModelScope.launch { withContext(Dispatchers.IO) { temporary.delete() } }
    }
}
