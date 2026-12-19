package org.freeperiod.app.ui.settings

import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.freeperiod.app.ui.theme.LocalDaylight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import org.freeperiod.shared.stringResource
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.FpSpacing
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

fun phaseLabel(value: LifePhase): StringResource = when (value) {
    LifePhase.REGULAR -> Res.string.phase_regular
    LifePhase.TRYING_TO_CONCEIVE -> Res.string.phase_ttc
    LifePhase.PREGNANT -> Res.string.phase_pregnant
    LifePhase.POSTPARTUM -> Res.string.phase_postpartum
    LifePhase.PERIMENOPAUSE -> Res.string.phase_perimenopause
    LifePhase.MENOPAUSE -> Res.string.phase_menopause
}
fun methodLabel(value: Method): StringResource = when (value) {
    Method.NONE -> Res.string.method_none
    Method.PILL_COMBINED -> Res.string.method_combined
    Method.PILL_PROGESTIN -> Res.string.method_minipill
    Method.RING -> Res.string.method_ring
    Method.PATCH -> Res.string.method_patch
    Method.IUD_HORMONAL -> Res.string.method_iud_hormonal
    Method.IUD_COPPER -> Res.string.method_iud_copper
    Method.COPPER_CHAIN -> Res.string.method_copper_chain
    Method.COPPER_BALL -> Res.string.method_copper_ball
    Method.IMPLANT -> Res.string.method_implant
    Method.INJECTION -> Res.string.method_injection
    Method.CONDOM -> Res.string.method_condom
    Method.OTHER -> Res.string.method_other
}

fun phaseDescription(value: LifePhase): StringResource = when (value) {
    LifePhase.REGULAR -> Res.string.phase_regular_detail
    LifePhase.TRYING_TO_CONCEIVE -> Res.string.phase_ttc_detail
    LifePhase.PREGNANT, LifePhase.POSTPARTUM -> Res.string.phase_paused_detail
    LifePhase.PERIMENOPAUSE -> Res.string.phase_perimenopause_detail
    LifePhase.MENOPAUSE -> Res.string.phase_menopause_detail
}

/** Presets are drafts only. The editor requires explicit saving and enabling. */
fun methodReminderPreset(method: Method, today: LocalDate): Reminder? {
    val recurrence = when (method) {
        Method.PILL_COMBINED, Method.PILL_PROGESTIN -> Recurrence.Daily
        Method.RING -> Recurrence.EveryNDays(1, today)
        Method.PATCH -> Recurrence.EveryNDays(1, today)
        Method.INJECTION -> Recurrence.EveryNDays(1, today)
        Method.IUD_HORMONAL, Method.IUD_COPPER, Method.COPPER_CHAIN, Method.COPPER_BALL, Method.IMPLANT -> Recurrence.Once(today)
        else -> return null
    }
    return Reminder(0, if (method in listOf(Method.PILL_COMBINED, Method.PILL_PROGESTIN)) ReminderKind.PILL else ReminderKind.METHOD,
        null, recurrence, LocalTime(20, 0), false)
}

/** Optional day-entry parts switched on from My situation: built-in categories off by default, and the pain diary (on, hide its categories). */
data class TrackingExtras(val shown: Set<String> = emptySet(), val onShow: (String, Boolean) -> Unit = { _, _ -> },
    val painDiary: (Boolean, Boolean) -> Unit = { _, _ -> })

/** Built-in categories that are off until turned on here (or in Customize day entry). */
val optionalCategories = listOf("medication", "appetite", "libido")

/** Pregnancy-chance days are switched on but not shown because the cycles are too short for a calendar estimate. */
fun pregnancyChanceHiddenByShortCycles(data: BackupData, situation: Situation, today: LocalDate): Boolean =
    situation.fertileWindowAllowed() && cycleTooShortForFertileWindow(predict(data.periods,
        PredictionSettings(data.settings.typicalCycleLength, data.settings.predictionsPaused), situation, today))

/** [shortCycles]: see [pregnancyChanceHiddenByShortCycles]. */
@Composable
fun SituationScreen(situation: Situation, today: LocalDate, onSave: (Situation) -> Unit, onBack: () -> Unit,
    onOfferReminder: (Reminder) -> Unit, extras: TrackingExtras = TrackingExtras(), shortCycles: Boolean = false) {
    var offer by remember { mutableStateOf<Method?>(null) }
    var painDiaryOff by rememberSaveable { mutableStateOf(false) }
    var pillDialog by rememberSaveable { mutableStateOf(false) }
    var methodSheet by rememberSaveable { mutableStateOf(false) }
    val t = LocalDaylight.current
    LazyColumn(Modifier.fillMaxSize().background(t.background), contentPadding = PaddingValues(FpSpacing.screen), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { FpTopBar(stringResource(Res.string.my_situation), onBack) }
        item { Text(stringResource(Res.string.situation_intro), style = MaterialTheme.typography.bodyMedium, color = t.muted) }
        item {
            SettingsPanel {
                Text(stringResource(Res.string.life_phase), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    LifePhase.entries.forEachIndexed { index, phase ->
                        if (index > 0) HorizontalDivider(color = t.line)
                        SettingsChoiceRow(stringResource(phaseLabel(phase)), situation.phase == phase,
                            { onSave(situation.copy(phase = phase)) }, stringResource(phaseDescription(phase)))
                    }
                }
            }
        }
        item {
            SettingsPanel {
                SettingsPickerRow(stringResource(Res.string.tracking_method), stringResource(methodLabel(situation.method)), { methodSheet = true })
                if (situation.method == Method.PILL_COMBINED) {
                    HorizontalDivider(color = t.line)
                    SettingsPickerRow(stringResource(Res.string.pill_rhythm), situation.pill?.let {
                        stringResource(Res.string.pill_rhythm_summary, it.activeDays, it.breakDays, it.packStart.toString())
                    } ?: stringResource(Res.string.pill_rhythm_missing), { pillDialog = true })
                }
                if (situation.method == Method.PILL_PROGESTIN) Text(stringResource(Res.string.method_irregular),
                    style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
        if (situation.copy(fertileWindowEnabled = true).fertileWindowAllowed()) item {
            SettingsPanel {
                FpSwitchRow(stringResource(Res.string.show_pregnancy_chance), situation.fertileWindowEnabled,
                    onChange = { onSave(situation.copy(fertileWindowEnabled = it)) })
                // Switched on but nothing to show: say why instead of leaving the calendar silently empty.
                if (shortCycles) Text(stringResource(Res.string.pregnancy_chance_short_cycles),
                    style = MaterialTheme.typography.bodySmall)
                Text(stringResource(Res.string.pregnancy_chance_detail), style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
        if (situation.phase == LifePhase.PERIMENOPAUSE) item { Text(stringResource(Res.string.phase_vary), color = t.muted) }
        // A fixed sentence for the phase, never triggered by entries.
        if (situation.phase == LifePhase.MENOPAUSE) item { Text(stringResource(Res.string.menopause_bleeding_note), color = t.muted) }
        item {
            SettingsPanel {
                Text(stringResource(Res.string.also_track), style = MaterialTheme.typography.titleMedium)
                FpSwitchRow(stringResource(Res.string.pain_diary), situation.painDiary,
                    onChange = { if (it) extras.painDiary(true, false) else painDiaryOff = true })
                Text(stringResource(Res.string.pain_diary_detail), style = MaterialTheme.typography.bodySmall, color = t.muted)
                HorizontalDivider(color = t.line)
                FpSwitchRow(stringResource(Res.string.entry_medication), "medication" in extras.shown, onChange = { extras.onShow("medication", it) })
                Text(stringResource(Res.string.medication_hint), style = MaterialTheme.typography.bodySmall, color = t.muted)
                HorizontalDivider(color = t.line)
                FpSwitchRow(stringResource(Res.string.entry_appetite), "appetite" in extras.shown, onChange = { extras.onShow("appetite", it) })
                FpSwitchRow(stringResource(Res.string.entry_libido), "libido" in extras.shown, onChange = { extras.onShow("libido", it) })
                Text(stringResource(Res.string.levels_hint), style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
        item { Text(stringResource(Res.string.situation_disclosure), style = MaterialTheme.typography.bodySmall, color = t.muted) }
    }
    if (painDiaryOff) AlertDialog(containerColor = LocalDaylight.current.surface, onDismissRequest = { painDiaryOff = false },
        title = { Text(stringResource(Res.string.pain_diary_off)) }, text = { Text(stringResource(Res.string.pain_diary_off_body)) },
        confirmButton = { TextButton(onClick = { painDiaryOff = false; extras.painDiary(false, true) }) { Text(stringResource(Res.string.hide_them)) } },
        dismissButton = { TextButton(onClick = { painDiaryOff = false; extras.painDiary(false, false) }) { Text(stringResource(Res.string.keep_them)) } })
    if (methodSheet) SettingsChoiceSheet(stringResource(Res.string.tracking_method), Method.entries, situation.method,
        { stringResource(methodLabel(it)) }, { methodSheet = false }) { method ->
        methodSheet = false
        onSave(situation.copy(method = method))
        if (method != situation.method && methodReminderPreset(method, today) != null) offer = method
    }
    offer?.let { method ->
        AlertDialog(containerColor = LocalDaylight.current.surface, onDismissRequest = { offer = null }, title = { Text(stringResource(Res.string.method_reminder_offer)) },
            text = { Text(stringResource(Res.string.method_reminder_offer_body)) },
            confirmButton = { TextButton(onClick = { offer = null; onOfferReminder(requireNotNull(methodReminderPreset(method, today))) }) { Text(stringResource(Res.string.add_reminder)) } },
            dismissButton = { TextButton(onClick = { offer = null }) { Text(stringResource(Res.string.cancel)) } })
    }
    if (pillDialog) PillRhythmDialog(situation.pill, today, { pillDialog = false }) {
        pillDialog = false; onSave(situation.copy(pill = it))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillRhythmDialog(current: PillSchedule?, today: LocalDate, onDismiss: () -> Unit, onSave: (PillSchedule?) -> Unit) {
    var active by rememberSaveable { mutableStateOf((current?.activeDays ?: 21).toString()) }
    var rest by rememberSaveable { mutableStateOf((current?.breakDays ?: 7).toString()) }
    var start by rememberSaveable { mutableStateOf((current?.packStart ?: today).toString()) }
    val date = runCatching { LocalDate.parse(start) }.getOrNull()
    val valid = active.toIntOrNull() in 1..365 && rest.toIntOrNull() in 0..30 && date != null
    SettingsEditorDialog(stringResource(Res.string.pill_rhythm), onDismiss,
        { onSave(PillSchedule(requireNotNull(date), active.toInt(), rest.toInt())) }, valid) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(21 to 7, 24 to 4, 28 to 0).forEach { (a, b) ->
                FpChip(active == a.toString() && rest == b.toString(), { active = a.toString(); rest = b.toString() },
                    if (b == 0) stringResource(Res.string.pill_continuous) else "$a+$b", Modifier.widthIn(min = 64.dp))
            }
        }
        SettingsTextField(active, { active = it }, stringResource(Res.string.pill_active_days), keyboardType = KeyboardType.Number)
        SettingsTextField(rest, { rest = it }, stringResource(Res.string.pill_break_days), keyboardType = KeyboardType.Number)
        SettingsTextField(start, { start = it }, stringResource(Res.string.pack_start_date), keyboardType = KeyboardType.Ascii)
        Text(stringResource(Res.string.date_format_hint), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { onSave(null) }) { Text(stringResource(Res.string.pill_clear_rhythm)) }
    }
}
