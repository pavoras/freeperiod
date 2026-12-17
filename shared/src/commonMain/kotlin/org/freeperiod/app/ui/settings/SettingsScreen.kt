package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.onIos
import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.appLanguageSettingAvailable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import org.freeperiod.shared.pluralStringResource
import org.freeperiod.shared.stringResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.freeperiod.app.backup.AutoBackupInterval
import org.freeperiod.app.ui.theme.*
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.data.LockTimeout
import org.freeperiod.app.support.SupportState

data class SettingsActions(
    val typicalLength: (Int?) -> Unit = {},
    val paused: (Boolean) -> Unit = {},
    val appearance: () -> Unit = {},
    val situation: () -> Unit = {},
    val reminders: () -> Unit = {},
    val dayEntry: () -> Unit = {},
    val language: () -> Unit = {},
    val backup: () -> Unit = {},
    val csv: () -> Unit = {},
    val summary: () -> Unit = {},
    val privacy: () -> Unit = {},
    val about: () -> Unit = {},
    val support: () -> Unit = {},
    val deleteAll: () -> Unit = {},
    val lockEnabled: (Boolean) -> Unit = {},
    val lockTimeout: (LockTimeout) -> Unit = {},
)

@Composable
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions, recoveryBusy: Boolean = false, support: SupportState = SupportState()) {
    var lengthDialog by rememberSaveable { mutableStateOf(false) }
    var csvDialog by rememberSaveable { mutableStateOf(false) }
    var deleteDialog by rememberSaveable { mutableStateOf(false) }
    var feedbackDialog by rememberSaveable { mutableStateOf(false) }
    var timeoutDialog by rememberSaveable { mutableStateOf(false) }
    var lockIntro by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.loading && !state.writing && !recoveryBusy
    LazyColumn(Modifier.fillMaxSize().background(LocalDaylight.current.background), contentPadding = PaddingValues(FpSpacing.screen)) {
        item {
            FpTopBar(stringResource(Res.string.nav_settings))
        }
        // Personal settings first, then the two switches, then files, privacy and support.
        item { AppearanceTile(stringResource(accentLabel(state.accent)), enabled, actions.appearance) }
        if (state.loading) item { CircularProgressIndicator() }
        item { SettingsRow(Res.string.customize_day_entry, enabled, actions.dayEntry) }
        // Only a fallback until the first full cycle; afterwards History shows the measured length.
        if (state.measuredCycleLength == null) item {
            SettingsRow(Res.string.typical_cycle_length, enabled, { lengthDialog = true },
                state.typicalCycleLength?.let { stringResource(Res.string.settings_cycle_days, it) } ?: stringResource(Res.string.cycle_unknown))
        }
        item { SettingsRow(Res.string.my_situation, enabled, actions.situation) }
        item { SettingsRow(Res.string.reminders, enabled, actions.reminders) }
        if (appLanguageSettingAvailable()) item {
            SettingsRow(Res.string.language, enabled, actions.language)
        }
        item {
            HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 4.dp))
            SettingsSwitch(Res.string.pause_predictions, state.predictionsPaused, enabled, actions.paused)
            SettingsSwitch(Res.string.app_lock, state.device.lockEnabled, enabled && (state.device.lockEnabled || state.lockCanEnable)) {
                if (it) lockIntro = true else actions.lockEnabled(false)
            }
            if (state.lockCanEnable || state.device.lockEnabled) Text(stringResource(Res.string.lock_summary), Modifier.padding(bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall, color = LocalDaylight.current.muted)
            if (!state.lockCanEnable && !state.device.lockEnabled) Text(stringResource(Res.string.lock_unavailable), style = MaterialTheme.typography.bodySmall)
            if (state.device.lockEnabled) SettingsRow(Res.string.lock_timeout, enabled, { timeoutDialog = true }, stringResource(timeoutLabel(state.device.lockTimeout)))
            Spacer(Modifier.height(12.dp))
        }
        item {
            val device = state.device
            SettingsRow(Res.string.backup_restore, enabled, actions.backup, when {
                device.autoBackupFolder == null -> null
                device.autoBackupFailed -> stringResource(Res.string.auto_backup_row_failed)
                device.autoBackupInterval == AutoBackupInterval.DAILY -> stringResource(Res.string.auto_backup_row_daily)
                else -> stringResource(Res.string.auto_backup_row_weekly)
            })
        }
        item { SettingsRow(Res.string.export_csv, enabled, { csvDialog = true }) }
        item { SettingsRow(Res.string.summary_screen, enabled, actions.summary) }
        item { SettingsRow(Res.string.privacy_policy, enabled, actions.privacy) }
        item { SettingsRow(Res.string.feedback, enabled, { feedbackDialog = true }) }
        if (support.shown) item {
            SettingsRow(Res.string.support_title, enabled, actions.support, if (support.supported) stringResource(Res.string.support_thanks_short) else null)
        }
        item { SettingsRow(Res.string.about, enabled, actions.about) }
        item {
            TextButton(onClick = { deleteDialog = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(Res.drawable.ic_fp_delete), null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.delete_all_data), color = MaterialTheme.colorScheme.error)
            }
        }
        state.message?.let { label -> item { Text(stringResource(label), Modifier.padding(top = 12.dp)) } }
    }
    if (lengthDialog) TypicalLengthDialog(state.typicalCycleLength, { lengthDialog = false }) {
        lengthDialog = false
        actions.typicalLength(it)
    }
    if (lockIntro) AlertDialog(onDismissRequest = { lockIntro = false },
        title = { Text(stringResource(Res.string.lock_intro_title)) }, text = { Text(stringResource(if (onIos) Res.string.lock_intro_body_ios else Res.string.lock_intro_body)) },
        confirmButton = { TextButton(onClick = { lockIntro = false; actions.lockEnabled(true) }) { Text(stringResource(Res.string.lock_turn_on)) } },
        dismissButton = { TextButton(onClick = { lockIntro = false }) { Text(stringResource(Res.string.cancel)) } })
    if (csvDialog) ConfirmationDialog(Res.string.export_csv, Res.string.csv_warning, Res.string.export_csv,
        onDismiss = { csvDialog = false }, onConfirm = { csvDialog = false; actions.csv() })
    if (feedbackDialog) FeedbackDialog { feedbackDialog = false }
    if (deleteDialog) ConfirmationDialog(Res.string.delete_all_data, Res.string.delete_all_warning, Res.string.delete_all_data,
        onDismiss = { deleteDialog = false }, onConfirm = { deleteDialog = false; actions.deleteAll() })
    if (timeoutDialog) AlertDialog(onDismissRequest = { timeoutDialog = false },
        title = { Text(stringResource(Res.string.lock_timeout)) }, text = {
            Column {
                LockTimeout.entries.forEach { timeout ->
                    Row(Modifier.fillMaxWidth().clickable { actions.lockTimeout(timeout); timeoutDialog = false }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(timeout == state.device.lockTimeout, null)
                        Text(stringResource(timeoutLabel(timeout)))
                    }
                }
            }
        }, confirmButton = {}, dismissButton = { TextButton(onClick = { timeoutDialog = false }) { Text(stringResource(Res.string.cancel)) } })
}

@Composable
fun SettingsRow(label: StringResource, enabled: Boolean, onClick: () -> Unit, detail: String? = null) {
    val icon = when (label) {
        Res.string.appearance -> Res.drawable.ic_fp_appearance
        Res.string.my_situation -> Res.drawable.ic_fp_situation
        Res.string.reminders -> Res.drawable.ic_fp_reminder
        Res.string.customize_day_entry -> Res.drawable.ic_fp_note
        Res.string.feedback -> Res.drawable.ic_fp_export
        Res.string.pill_rhythm -> Res.drawable.ic_fp_cycle
        Res.string.typical_cycle_length -> Res.drawable.ic_fp_cycle
        Res.string.language -> Res.drawable.ic_fp_language
        Res.string.backup_restore -> Res.drawable.ic_fp_backup
        Res.string.export_csv -> Res.drawable.ic_fp_export
        Res.string.summary_screen -> Res.drawable.ic_fp_history
        Res.string.privacy_policy -> Res.drawable.ic_fp_privacy
        Res.string.about -> Res.drawable.ic_fp_about
        Res.string.support_title -> Res.drawable.ic_item_gift
        Res.string.lock_timeout, Res.string.daily_reminder_time -> Res.drawable.ic_fp_clock
        Res.string.reminder_days_before -> Res.drawable.ic_fp_reminder
        else -> Res.drawable.ic_fp_settings
    }
    FpSectionRow(icon, stringResource(label), detail.orEmpty(), enabled = enabled, onClick = onClick)
}

@Composable
fun SettingsSwitch(label: StringResource, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    FpSwitchRow(stringResource(label), checked, enabled, onChange)
}

private fun timeoutLabel(timeout: LockTimeout): StringResource = when (timeout) {
    LockTimeout.IMMEDIATELY -> Res.string.lock_immediately
    LockTimeout.ONE_MINUTE -> Res.string.lock_one_minute
    LockTimeout.FIVE_MINUTES -> Res.string.lock_five_minutes
    LockTimeout.TEN_MINUTES -> Res.string.lock_ten_minutes
    LockTimeout.FIFTEEN_MINUTES -> Res.string.lock_fifteen_minutes
}

/** The entry to colours and theme, shown as a tile in the chosen accent so it is easy to find. */
@Composable
private fun AppearanceTile(accent: String, enabled: Boolean, onClick: () -> Unit) {
    val t = LocalDaylight.current
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        shape = MaterialTheme.shapes.large, color = t.accent.container, contentColor = t.accent.onContainer) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(t.accent.accent), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.ic_fp_appearance), null, Modifier.size(22.dp), tint = t.accent.onAccent)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.appearance), style = MaterialTheme.typography.bodyLarge)
                Text(accent, style = MaterialTheme.typography.bodySmall)
            }
            Icon(painterResource(Res.drawable.ic_fp_next), null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TypicalLengthDialog(current: Int?, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    var value by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val length = value.toIntOrNull()
    val valid = length != null && length in 15..90
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.typical_cycle_length)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.typical_length_fallback), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(value, { value = it }, singleLine = true,
                    label = { Text(stringResource(Res.string.cycle_length_range)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = value.isNotEmpty() && !valid)
                TextButton(onClick = { onSave(null) }) { Text(stringResource(Res.string.cycle_unknown)) }
            }
        }, confirmButton = { TextButton(onClick = { onSave(length) }, enabled = valid) { Text(stringResource(Res.string.settings_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } })
}

@Composable
fun ConfirmationDialog(title: StringResource, body: StringResource, confirm: StringResource, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } })
}
