package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.engine.importing.CsvDateFormat

@Composable
fun ImportScreen(state: ImportUiState, onCsv: () -> Unit, onBackup: () -> Unit,
    onFormat: (CsvDateFormat) -> Unit, onConfirm: () -> Unit, onBack: () -> Unit,
    onApp: () -> Unit = {}, onFloPassword: (String) -> Unit = {}, choices: Boolean = true) {
    // The Flo password deliberately does not enter saved instance state.
    var floPassword by remember { mutableStateOf("") }
    val tones = LocalDaylight.current
    val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0])
    Column(Modifier.fillMaxSize().background(tones.background).verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(FpSpacing.section)) {
        FpTopBar(stringResource(Res.string.import_title), onBack)
        // Started from the backup page for one file: the picker already opened, so no second set of choices.
        if (choices) {
            Text(stringResource(Res.string.import_intro))
            FpButton(onCsv, Modifier.fillMaxWidth(), enabled = !state.busy, primary = false) { Text(stringResource(Res.string.import_csv)) }
            FpButton(onApp, Modifier.fillMaxWidth(), enabled = !state.busy, primary = false) { Text(stringResource(Res.string.import_app)) }
            FpButton(onBackup, Modifier.fillMaxWidth(), enabled = !state.busy, primary = false) { Text(stringResource(Res.string.import_backup)) }
        }
        if (state.floPassword) {
            Text(stringResource(Res.string.import_flo_password), style = MaterialTheme.typography.titleMedium)
            PasswordField(floPassword, { floPassword = it }, Res.string.backup_password, !state.busy)
            FpButton(onClick = { onFloPassword(floPassword); floPassword = "" }, enabled = !state.busy && floPassword.isNotEmpty()) {
                Text(stringResource(Res.string.import_flo_open))
            }
        }
        if (state.formats.isNotEmpty()) {
            Text(stringResource(Res.string.import_choose_format), style = MaterialTheme.typography.titleMedium)
            state.formats.forEach { format ->
                FpChip(false, { onFormat(format) }, stringResource(when (format) {
                    CsvDateFormat.ISO -> Res.string.import_format_iso
                    CsvDateFormat.DAY_MONTH_YEAR -> Res.string.import_format_dmy
                    CsvDateFormat.MONTH_DAY_YEAR -> Res.string.import_format_mdy
                }), Modifier.fillMaxWidth(), enabled = !state.busy)
            }
        }
        // What this file leaves out, before the import starts.
        state.notice?.let { notice ->
            if (state.imported == null) Surface(Modifier.fillMaxWidth(), shape = FpShapes.card, color = tones.accent.container,
                contentColor = tones.accent.onContainer) {
                Text(stringResource(notice), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (state.dayLogs.isNotEmpty()) Text(pluralStringResource(
            if (state.imported != null) Res.plurals.import_entries_imported
            else if (state.merges) Res.plurals.import_app_entry_preview else Res.plurals.import_entry_preview,
            state.dayLogs.size, state.dayLogs.size))
        if (state.periods.isNotEmpty()) {
            val first = state.periods.minOf { it.start }
            val last = state.periods.maxOf { it.end ?: it.start }
            SettingsPanel {
                Text(pluralStringResource(Res.plurals.import_preview, state.periods.size, state.periods.size, first.toJavaLocalDate().format(dates), last.toJavaLocalDate().format(dates)), style = MaterialTheme.typography.titleMedium)
                if (state.periods.any { it.end == null }) Text(stringResource(Res.string.import_ongoing))
                if (state.imported == null) FpButton(onConfirm, enabled = !state.busy) { Text(stringResource(Res.string.import_confirm)) }
                else Text(listOfNotNull(pluralStringResource(Res.plurals.import_imported, state.imported, state.imported),
                    if (state.skipped > 0) pluralStringResource(Res.plurals.import_skipped, state.skipped, state.skipped) else null).joinToString(" "))
            }
        }
        if (state.periods.isEmpty() && state.dayLogs.isNotEmpty()) {
            if (state.imported == null) FpButton(onConfirm, enabled = !state.busy) { Text(stringResource(Res.string.import_confirm)) }
        }
        if (state.busy) CircularProgressIndicator()
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    }
}
