package eu.clearbudget.app.ui.backup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearbudget.app.R
import eu.clearbudget.app.cloud.CloudLink
import eu.clearbudget.app.cloud.CloudProblem
import eu.clearbudget.app.cloud.CloudService
import eu.clearbudget.app.cloud.SavedBackup
import eu.clearbudget.app.ui.currentLocale
import eu.clearbudget.app.ui.inDigitsOf
import eu.clearbudget.app.ui.settings.Group
import eu.clearbudget.app.ui.settings.SectionTitle
import eu.clearbudget.app.ui.theme.clearColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The connection to Koofr, Google Drive or Dropbox. Not there while clearbudget is registered with none of them. */
@Composable
fun CloudSection(viewModel: CloudViewModel, backup: BackupViewModel) {
    val link by viewModel.link.collectAsStateWithLifecycle()
    var connecting by rememberSaveable { mutableStateOf<CloudService?>(null) }
    if (viewModel.services.isNotEmpty() || link != null) {
        SectionTitle(stringResource(R.string.cloud_backup))
        Group {
            Hint(stringResource(R.string.cloud_backup_hint))
            if (viewModel.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            when (val current = link) {
                null -> viewModel.services.forEach { service ->
                    ActionRow(stringResource(R.string.cloud_connect, service.title), enabled = !viewModel.busy) { connecting = service }
                }
                else -> Connected(current, viewModel)
            }
        }
    }
    connecting?.let { service ->
        NewPasswordDialog(
            title = service.title,
            onNext = { connecting = null; viewModel.connect(service, it) },
            onDismiss = { connecting = null },
        )
    }
    viewModel.backups?.let { backups ->
        Choice(
            backups,
            onChoose = { viewModel.fetch(it) { file, password -> backup.open(Uri.fromFile(file), temporary = file, known = password) } },
            onClose = viewModel::closeChoice,
        )
    }
    SignIn(viewModel)
}

@Composable
private fun Connected(link: CloudLink, viewModel: CloudViewModel) {
    val name = link.account?.let { "${link.service.title} ($it)" } ?: link.service.title
    val encrypted = stringResource(if (link.password != null) R.string.cloud_encrypted else R.string.cloud_plain)
    Hint(stringResource(R.string.cloud_connected, name) + "\n" + encrypted + "\n" + statusOf(link))
    val free = !viewModel.busy
    if (link.problem == CloudProblem.SIGN_IN_AGAIN) {
        ActionRow(stringResource(R.string.cloud_sign_in_again), enabled = free) { viewModel.connect(link.service, link.password) }
    } else {
        ActionRow(stringResource(R.string.cloud_save_now), enabled = free, onClick = viewModel::saveNow)
        ActionRow(stringResource(R.string.cloud_restore), stringResource(R.string.backup_restore_detail), free, viewModel::chooseBackup)
    }
    ActionRow(stringResource(R.string.cloud_disconnect), stringResource(R.string.cloud_disconnect_hint), free, viewModel::disconnect)
}

@Composable
private fun statusOf(link: CloudLink): String {
    val context = LocalContext.current
    val saved = link.savedAt?.let {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        stringResource(R.string.cloud_saved_at, DateUtils.formatDateTime(context, it, flags))
    } ?: stringResource(R.string.cloud_never_saved)
    val problem = when (link.problem) {
        CloudProblem.NO_ANSWER -> stringResource(R.string.cloud_failed)
        CloudProblem.SIGN_IN_AGAIN -> stringResource(R.string.cloud_signed_out)
        null -> return saved
    }
    return "$saved\n$problem"
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = clearColors.body,
    )
}

@Composable
private fun Choice(backups: List<SavedBackup>, onChoose: (SavedBackup) -> Unit, onClose: () -> Unit) {
    val days = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(currentLocale()).inDigitsOf(currentLocale())
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.cloud_choose)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (saved in backups) {
                    val from = if (saved.own) R.string.cloud_this_device else R.string.cloud_other_device
                    ActionRow(saved.day.format(days), stringResource(from)) { onChoose(saved) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Opens the browser or Google's window when it is time to. */
@Composable
private fun SignIn(viewModel: CloudViewModel) {
    val context = LocalContext.current
    val window = rememberLauncherForActivityResult(StartIntentSenderForResult()) { viewModel.googleAnswered(it.data) }
    val step = viewModel.step ?: return
    LaunchedEffect(step) {
        val opened = try {
            when (step) {
                is SignInStep.Page -> context.startActivity(Intent(Intent.ACTION_VIEW, step.url.toUri()))
                is SignInStep.Window -> window.launch(IntentSenderRequest.Builder(step.window.intentSender).build())
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
        viewModel.stepTaken(opened)
    }
}
