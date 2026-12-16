package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.app.backup.AutoBackupInterval
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*

@Composable
fun BackupScreen(
    state: BackupUiState,
    onBackup: (String, String) -> Unit,
    onOpen: () -> Unit,
    onDecode: (String) -> Unit,
    onRestore: () -> Unit,
    onCancelRestore: () -> Unit,
    onBack: () -> Unit,
    onImport: ((ImportStart) -> Unit)? = null,
    restoreOnly: Boolean = false,
    auto: AutoBackupUiState? = null,
    autoActions: AutoBackupActions = AutoBackupActions(),
) {
    // Passwords deliberately do not enter saved instance state.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }
    var askRestore by rememberSaveable { mutableStateOf(false) }
    var appsInfo by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.busy && !state.awaitingDocument
    Column(Modifier.fillMaxSize().background(LocalDaylight.current.background).verticalScroll(rememberScrollState()).imePadding().padding(FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsPageHeader(Res.string.backup_restore, onBack)
        if (state.summary == null) {
            // Bringing data in comes first: an own backup, a file from another app or a CSV, one tap each.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (onImport != null) Res.string.import_title else Res.string.restore_backup),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    // Which apps a file can come from.
                    if (onImport != null) IconButton(onClick = { appsInfo = true }) {
                        Icon(painterResource(Res.drawable.ic_fp_about), stringResource(Res.string.import_apps_info),
                            tint = LocalDaylight.current.muted)
                    }
                }
                if (onImport != null) Text(stringResource(Res.string.import_section_hint), style = MaterialTheme.typography.bodyMedium,
                    color = LocalDaylight.current.muted)
            }
            if (appsInfo) AlertDialog(onDismissRequest = { appsInfo = false }, containerColor = LocalDaylight.current.surface,
                textContentColor = LocalDaylight.current.ink,
                title = { Text(stringResource(Res.string.import_apps_info)) }, text = { Text(stringResource(Res.string.import_intro)) },
                confirmButton = { TextButton(onClick = { appsInfo = false }) { Text(stringResource(Res.string.got_it)) } })
            FpButton(primary = false, onClick = { restorePassword = ""; onOpen() }, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
                Text(stringResource(Res.string.restore_choose_file))
            }
            if (state.restoreFileSelected) {
                Text(stringResource(Res.string.restore_file_selected), style = MaterialTheme.typography.bodySmall)
                PasswordField(restorePassword, { restorePassword = it }, Res.string.restore_password_optional, enabled)
                FpButton(onClick = { onDecode(restorePassword); restorePassword = "" }, enabled = enabled) {
                    Text(stringResource(Res.string.restore_read))
                }
            }
            onImport?.let { start ->
                FpButton({ start(ImportStart.APP) }, Modifier.fillMaxWidth(), primary = false, enabled = enabled) {
                    Text(stringResource(Res.string.import_app))
                }
                FpButton({ start(ImportStart.CSV) }, Modifier.fillMaxWidth(), primary = false, enabled = enabled) {
                    Text(stringResource(Res.string.import_csv))
                }
            }
            if (!restoreOnly && auto != null) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                AutoBackupSection(auto, autoActions)
            }
            if (!restoreOnly) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(Res.string.create_backup), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(Res.string.backup_forgotten_warning), style = MaterialTheme.typography.bodyMedium)
                PasswordField(password, { password = it }, Res.string.backup_password, enabled)
                PasswordField(confirm, { confirm = it }, Res.string.backup_confirm_password, enabled)
                FpButton(onClick = { onBackup(password, confirm); password = ""; confirm = "" }, enabled = enabled) {
                    Text(stringResource(Res.string.create_backup))
                }
            }
        }
        state.summary?.let { summary ->
            FpCard() {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(pluralStringResource(Res.plurals.restore_periods, summary.periods, summary.periods) + ", " +
                        pluralStringResource(Res.plurals.restore_days, summary.days, summary.days), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.restore_replace_warning))
                    FpButton(onClick = { askRestore = true }, enabled = enabled) { Text(stringResource(Res.string.restore_replace)) }
                    TextButton(onClick = onCancelRestore, enabled = enabled) { Text(stringResource(Res.string.cancel)) }
                }
            }
        }
        if (state.busy) CircularProgressIndicator()
        RecoveryMessage(state)
    }
    if (askRestore && state.summary != null) ConfirmationDialog(Res.string.restore_replace, Res.string.restore_replace_warning,
        Res.string.restore_replace, onDismiss = { askRestore = false }, onConfirm = { askRestore = false; onRestore() })
}

/** Which file picker the import page opens right away, chosen on the backup page. */
enum class ImportStart { CSV, APP }

class AutoBackupActions(
    val interval: (AutoBackupInterval) -> Unit = {},
    val start: (String, String) -> Unit = { _, _ -> },
    val now: () -> Unit = {},
    val off: () -> Unit = {},
)

@Composable
private fun AutoBackupSection(state: AutoBackupUiState, actions: AutoBackupActions) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val t = LocalDaylight.current
    Text(stringResource(Res.string.auto_backup), style = MaterialTheme.typography.titleLarge)
    if (state.on) {
        val locale = LocalConfiguration.current.locales[0]
        Text(stringResource(Res.string.auto_backup_status, stringResource(intervalLabel(state.interval)), state.folderName.orEmpty()),
            style = MaterialTheme.typography.bodyLarge)
        Text(state.last?.let { stringResource(Res.string.auto_backup_last,
            it.toJavaLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))) }
            ?: stringResource(Res.string.auto_backup_none_yet), style = MaterialTheme.typography.bodyMedium, color = t.muted)
        if (state.failed) Text(stringResource(Res.string.auto_backup_failed), color = MaterialTheme.colorScheme.error)
    } else {
        Text(stringResource(Res.string.auto_backup_intro), style = MaterialTheme.typography.bodyMedium)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AutoBackupInterval.entries.forEach {
            FpChip(state.interval == it, { actions.interval(it) }, stringResource(intervalLabel(it)), enabled = !state.busy)
        }
    }
    if (state.on) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FpButton(actions.now, primary = false, enabled = !state.busy) { Text(stringResource(Res.string.auto_backup_now)) }
            TextButton(actions.off, enabled = !state.busy) { Text(stringResource(Res.string.auto_backup_turn_off)) }
        }
    } else {
        Text(stringResource(Res.string.backup_forgotten_warning), style = MaterialTheme.typography.bodyMedium)
        PasswordField(password, { password = it }, Res.string.backup_password, !state.busy)
        PasswordField(confirm, { confirm = it }, Res.string.backup_confirm_password, !state.busy)
        FpButton(onClick = { actions.start(password, confirm); password = ""; confirm = "" }, enabled = !state.busy) {
            Text(stringResource(Res.string.auto_backup_turn_on))
        }
    }
    state.message?.let { Text(stringResource(it), color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
}

internal fun intervalLabel(value: AutoBackupInterval) = when (value) {
    AutoBackupInterval.DAILY -> Res.string.auto_backup_daily
    AutoBackupInterval.WEEKLY -> Res.string.auto_backup_weekly
}

@Composable
internal fun PasswordField(value: String, onChange: (String) -> Unit, label: StringResource, enabled: Boolean) {
    OutlinedTextField(value, onChange, enabled = enabled, singleLine = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) }, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}

@Composable
internal fun RecoveryMessage(state: BackupUiState) {
    state.message?.let { Text(stringResource(it), color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
}
