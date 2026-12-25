package eu.clearbudget.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.BuildConfig
import eu.clearbudget.app.R
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.reminders.NotificationPermission
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.NotificationHint
import eu.clearbudget.app.ui.backup.BackupRows
import eu.clearbudget.app.ui.backup.BackupViewModel
import eu.clearbudget.app.ui.backup.CloudSection
import eu.clearbudget.app.ui.backup.CloudViewModel
import eu.clearbudget.app.ui.currencyFor
import eu.clearbudget.app.ui.currentLocale
import eu.clearbudget.app.ui.theme.clearColors

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
    backup: BackupViewModel = viewModel(),
    cloud: CloudViewModel = viewModel(),
) {
    val c = clearColors
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    var currencyDialog by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.menu_settings), navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val locale = currentLocale()
        val currency = currencyFor(data.chosenCurrency)
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle(stringResource(R.string.settings_saving))
            Group(Modifier.selectableGroup()) {
                ChoiceRow(stringResource(R.string.save_on_tap), !data.saveWithButton) { viewModel.setSaveWithButton(false) }
                ChoiceRow(stringResource(R.string.save_with_button), data.saveWithButton) { viewModel.setSaveWithButton(true) }
            }
            SectionTitle(stringResource(R.string.settings_currency))
            Group {
                CurrencyRow(
                    name = "${currencyName(currency, locale)} ($currency)",
                    fixed = data.currencyFixed,
                    onClick = { currencyDialog = true },
                )
            }
            SectionTitle(stringResource(R.string.settings_reminders))
            Group { ReminderRow(data.dueReminders, viewModel::setDueReminders) }
            if (data.dueReminders) NotificationHint(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            SectionTitle(stringResource(R.string.settings_photos))
            Group { GalleryRow(data.receiptsInGallery, viewModel::setReceiptsInGallery, viewModel::storageDenied) }
            SectionTitle(stringResource(R.string.settings_backup))
            Group {
                BackupRows(backup)
                SwitchRow(stringResource(R.string.google_backup), stringResource(R.string.google_backup_hint), cloud.googleBackupOn, onChange = cloud::switchGoogleBackup)
            }
            CloudSection(cloud, backup)
            SectionTitle(stringResource(R.string.settings_appearance))
            Group(Modifier.selectableGroup()) {
                for (option in Appearance.entries) {
                    val label = when (option) {
                        Appearance.SYSTEM -> R.string.appearance_system
                        Appearance.LIGHT -> R.string.appearance_light
                        Appearance.DARK -> R.string.appearance_dark
                    }
                    ChoiceRow(stringResource(label), option == data.appearance) { viewModel.setAppearance(option) }
                }
            }
            SectionTitle(stringResource(R.string.settings_info))
            Group {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.info_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyLarge, color = c.heading)
                    Spacer(Modifier.height(8.dp))
                    for (text in listOf(R.string.info_license, R.string.info_rights, R.string.info_libraries, R.string.info_privacy)) {
                        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = c.body, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
            }
        }
        if (currencyDialog && !data.currencyFixed) {
            LaunchedEffect(locale) { viewModel.loadCurrencies(currency, locale) }
            val options by viewModel.currencies.collectAsStateWithLifecycle()
            CurrencyDialog(
                options = options,
                selected = currency,
                onPick = { currencyDialog = false; viewModel.setCurrency(it) },
                onDismiss = { currencyDialog = false },
            )
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = clearColors.body,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** A raised card of setting rows. */
@Composable
internal fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(shape).background(clearColors.raised).padding(vertical = 4.dp),
        content = content,
    )
}

/** One of several options, with a radio button. */
@Composable
internal fun ChoiceRow(title: String, selected: Boolean, detail: String? = null, onSelect: () -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.heading)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.body) }
        }
    }
}

/** Switching it on also asks for the permission if it is missing. */
@Composable
private fun ReminderRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    SwitchRow(stringResource(R.string.remind_when_due), stringResource(R.string.remind_detail), on) {
        onChange(it)
        if (it && !NotificationPermission.isGranted(context)) NotificationPermission.name?.let(request::launch)
    }
}

/** Up to Android 9 it only goes on with the permission to write there. */
@Composable
private fun GalleryRow(on: Boolean, onChange: (Boolean) -> Unit, onDenied: () -> Unit) {
    val context = LocalContext.current
    val copying by ReceiptStore.copying.collectAsStateWithLifecycle()
    val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) onChange(true) else onDenied() }
    SwitchRow(stringResource(R.string.photos_in_gallery), stringResource(R.string.photos_in_gallery_detail), on, enabled = !copying) {
        val missing = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        if (it && missing) request.launch(permission) else onChange(it)
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.heading)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = c.body)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun CurrencyRow(name: String, fixed: Boolean, onClick: () -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !fixed, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = c.heading)
            if (fixed) Text(stringResource(R.string.currency_fixed), style = MaterialTheme.typography.bodyMedium, color = c.body)
        }
        Spacer(Modifier.width(8.dp))
        Icon(if (fixed) Icons.Outlined.Lock else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.body)
    }
}

@Composable
private fun CurrencyDialog(options: List<CurrencyOption>, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(options, query) {
        val q = query.trim()
        if (q.isEmpty()) options else options.filter { it.code.contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_currency)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_currency)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.selectableGroup()) {
                    items(shown, key = { it.code }) { option ->
                        ChoiceRow(option.name, option.code == selected, detail = option.code) { onPick(option.code) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
