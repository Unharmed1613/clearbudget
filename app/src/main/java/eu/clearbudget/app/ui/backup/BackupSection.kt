package eu.clearbudget.app.ui.backup

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearbudget.app.R
import eu.clearbudget.app.data.BackupCrypto
import eu.clearbudget.app.data.BackupSummary
import eu.clearbudget.app.data.backupFileName
import eu.clearbudget.app.ui.currentLocale
import eu.clearbudget.app.ui.inDigitsOf
import eu.clearbudget.app.ui.theme.clearColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Rows for a Backup by hand, with the dialogs that belong to them and to restoring from a cloud. */
@Composable
fun BackupRows(viewModel: BackupViewModel) {
    val encrypted = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), viewModel::fileCreated)
    val plain = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip"), viewModel::fileCreated)
    // File managers do not know the ending .clearbudget, so every file has to be on offer.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.open(uri) }
    ActionRow(stringResource(R.string.backup_write), stringResource(R.string.backup_write_detail), onClick = viewModel::askNewPassword)
    ActionRow(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_detail)) {
        try {
            open.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            viewModel.noFileDialog()
        }
    }
    val step by viewModel.step.collectAsStateWithLifecycle()
    when (val current = step) {
        BackupStep.Idle -> Unit
        BackupStep.AskNewPassword -> NewPasswordDialog(
            title = stringResource(R.string.backup_write),
            onNext = { password ->
                viewModel.begin(password)
                try {
                    (if (password != null) encrypted else plain).launch(backupFileName(LocalDate.now(), password != null))
                } catch (_: ActivityNotFoundException) {
                    viewModel.noFileDialog()
                }
            },
            onDismiss = viewModel::cancel,
        )
        BackupStep.Working -> WorkingDialog()
        is BackupStep.AskPassword -> OpenDialog(current.wrong, viewModel::passwordEntered, viewModel::cancel)
        is BackupStep.Confirm -> ConfirmDialog(current.summary, viewModel::confirm, viewModel::cancel)
        is BackupStep.Failed -> AlertDialog(
            onDismissRequest = viewModel::cancel,
            text = { Text(stringResource(current.reason)) },
            confirmButton = { TextButton(onClick = viewModel::cancel) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** "3 Buchungen", "1 Foto" and the like put into [id]. */
@Composable
internal fun stringResourceOf(id: Int, summary: BackupSummary): String = stringResource(
    id,
    pluralStringResource(R.plurals.count_entries, summary.entries, summary.entries),
    pluralStringResource(R.plurals.count_photos, summary.receipts, summary.receipts),
)

@Composable
internal fun ActionRow(title: String, detail: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = clearColors
    Column(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = c.heading)
        detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.body) }
    }
}

/** Asks for a new password twice, or for none. [onNext] gets null for "not encrypted". */
@Composable
internal fun NewPasswordDialog(title: String, onNext: (String?) -> Unit, onDismiss: () -> Unit) {
    val c = clearColors
    // Not saved: a password never leaves the memory. Turning the phone empties the fields.
    var encrypt by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val short = password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().toggleable(value = encrypt, role = Role.Switch) { encrypt = it }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.backup_encrypt), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = c.heading)
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = encrypt, onCheckedChange = null)
                }
                Text(
                    stringResource(if (encrypt) R.string.backup_password_hint else R.string.backup_plain_hint),
                    Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = c.body,
                )
                if (encrypt) {
                    PasswordField(
                        password, { password = it }, stringResource(R.string.password), visible, { visible = !visible },
                        error = if (checked && short) pluralStringResource(R.plurals.password_short, BackupCrypto.MIN_PASSWORD_LENGTH, BackupCrypto.MIN_PASSWORD_LENGTH) else null,
                        last = false,
                    )
                    PasswordField(
                        repeated, { repeated = it }, stringResource(R.string.password_repeat), visible, null,
                        error = if (checked && !short && repeated != password) stringResource(R.string.password_differs) else null,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                checked = true
                if (!encrypt) onNext(null) else if (!short && repeated == password) onNext(password)
            }) { Text(stringResource(R.string.continue_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun OpenDialog(wrong: Boolean, onNext: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore)) },
        text = {
            PasswordField(
                password, { password = it }, stringResource(R.string.password), visible, { visible = !visible },
                error = if (wrong && password.isEmpty()) stringResource(R.string.password_wrong) else null,
            )
        },
        confirmButton = {
            TextButton(onClick = { onNext(password) }, enabled = password.isNotEmpty()) { Text(stringResource(R.string.continue_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PasswordField(
    value: String, onChange: (String) -> Unit, label: String, visible: Boolean, onToggle: (() -> Unit)?, error: String?, last: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        trailingIcon = onToggle?.let {
            {
                IconButton(onClick = it) {
                    Icon(
                        if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        stringResource(if (visible) R.string.password_hide else R.string.password_show),
                    )
                }
            }
        },
        // Without the text TalkBack only says that the input is invalid.
        modifier = Modifier.fillMaxWidth().semantics { if (error != null) this.error(error) },
    )
}

@Composable
private fun ConfirmDialog(summary: BackupSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val day = summary.createdOn.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(currentLocale()).inDigitsOf(currentLocale()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_confirm_title)) },
        text = {
            Text(
                stringResource(
                    R.string.backup_confirm, day,
                    pluralStringResource(R.plurals.count_entries, summary.entries, summary.entries),
                    pluralStringResource(R.plurals.count_photos, summary.receipts, summary.receipts),
                ),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_restore)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Cannot be tapped away. */
@Composable
internal fun WorkingDialog() {
    AlertDialog(
        onDismissRequest = {},
        text = {
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.backup_working))
            }
        },
        confirmButton = {},
    )
}
