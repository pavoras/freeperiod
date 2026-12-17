package org.freeperiod.app.ui.onboarding

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.onIos
import androidx.compose.foundation.background
import org.freeperiod.shared.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.freeperiod.shared.stringResource
import org.freeperiod.shared.pluralStringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.app.ui.settings.*
import org.freeperiod.engine.*

data class OnboardingActions(
    val next: () -> Unit = {}, val back: () -> Unit = {}, val skip: () -> Unit = {}, val finish: () -> Unit = {},
    val phase: (LifePhase) -> Unit = {}, val method: (Method) -> Unit = {},
    val pillRhythm: (String, String) -> Unit = { _, _ -> }, val packStart: (String) -> Unit = {},
    val day: (LocalDate) -> Unit = {}, val range: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val rangeMode: (Boolean) -> Unit = {}, val ongoing: (Boolean) -> Unit = {}, val dismissOngoing: () -> Unit = {},
    val length: (String) -> Unit = {}, val unknown: (Boolean) -> Unit = {},
    val periodReminder: (Boolean) -> Unit = {}, val dailyReminder: (Boolean) -> Unit = {},
    val methodReminder: (Reminder?) -> Unit = {}, val systemSettings: () -> Unit = {},
    val importPeriods: () -> Unit = {},
    val track: (String, Boolean) -> Unit = { _, _ -> },
)

@Composable
fun OnboardingScreen(state: OnboardingUiState, actions: OnboardingActions, notificationsAvailable: Boolean = true) {
    var methodEditor by rememberSaveable { mutableStateOf(false) }
    BackHandler(methodEditor) { methodEditor = false }
    val preset = state.methodReminder ?: methodReminderPreset(state.method, state.today)
    if (methodEditor && preset != null) {
        ReminderEditor(preset, state.today, { actions.methodReminder(it); methodEditor = false }, { methodEditor = false })
        return
    }
    val tones = LocalDaylight.current
    Column(Modifier.fillMaxSize().background(tones.background).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = FpSpacing.screen), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = actions.skip, enabled = !state.busy) { Text(stringResource(Res.string.onboarding_skip)) }
        }
        Text(stringResource(Res.string.onboarding_step_of, state.page + 1, 7), Modifier.padding(horizontal = FpSpacing.screen), style = MaterialTheme.typography.bodySmall, color = tones.muted)
        Box(Modifier.weight(1f)) {
            if (state.page == 3) PastPeriodsPicker(state, actions)
            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(FpSpacing.section)) {
                when (state.page) {
                    0 -> {
                        Text(stringResource(Res.string.onboarding_welcome), style = MaterialTheme.typography.headlineLarge)
                        FpPanel { MedicalDisclaimer(Modifier.padding(12.dp), compact = true) }
                        FpPanel { Text(stringResource(Res.string.onboarding_promise), Modifier.padding(FpSpacing.screen), style = MaterialTheme.typography.titleLarge) }
                        Text(stringResource(if (onIos) Res.string.onboarding_local_ios else Res.string.onboarding_local))
                        Text(stringResource(Res.string.onboarding_optional))
                    }
                    1 -> {
                        Text(stringResource(Res.string.life_phase), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(Res.string.situation_intro))
                        LifePhase.entries.forEach { phase -> FpOptionCard(state.phase == phase, { actions.phase(phase) },
                            stringResource(phaseLabel(phase)), Modifier.fillMaxWidth(), enabled = !state.busy) }
                    }
                    2 -> {
                        Text(stringResource(Res.string.tracking_method), style = MaterialTheme.typography.titleLarge)
                        Method.entries.forEach { method -> FpOptionCard(state.method == method, { actions.method(method) },
                            stringResource(methodLabel(method)), Modifier.fillMaxWidth(), enabled = !state.busy) }
                        if (state.method == Method.PILL_COMBINED) {
                            Text(stringResource(Res.string.pill_rhythm), style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(FpSpacing.gap)) {
                                listOf(21 to 7, 24 to 4, 28 to 0).forEach { (a, b) -> FpChip(state.pillActive == a.toString() && state.pillBreak == b.toString(),
                                    { actions.pillRhythm(a.toString(), b.toString()); if (state.packStart.isBlank()) actions.packStart(state.today.toString()) },
                                    if (b == 0) stringResource(Res.string.pill_continuous) else stringResource(Res.string.pill_pattern, a, b), Modifier.weight(1f)) }
                            }
                            OutlinedTextField(state.pillActive, { actions.pillRhythm(it, state.pillBreak) }, label = { Text(stringResource(Res.string.pill_active_days)) },
                                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            OutlinedTextField(state.pillBreak, { actions.pillRhythm(state.pillActive, it) }, label = { Text(stringResource(Res.string.pill_break_days)) },
                                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            OutlinedTextField(state.packStart, actions.packStart, label = { Text(stringResource(Res.string.pack_start_date)) }, singleLine = true)
                            Text(stringResource(Res.string.date_format_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    4 -> {
                        Text(stringResource(Res.string.typical_cycle_length), style = MaterialTheme.typography.titleLarge)
                        FpSwitchRow(stringResource(Res.string.cycle_unknown), state.unknown, !state.busy, actions.unknown)
                        OutlinedTextField(state.typicalLength, actions.length, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(Res.string.cycle_length_range)) }, singleLine = true,
                            enabled = !state.busy && !state.unknown, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = !state.unknown && state.typicalLength.isNotBlank() && state.typicalLength.toIntOrNull() !in 15..90)
                    }
                    5 -> {
                        Text(stringResource(Res.string.onboarding_track_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(Res.string.onboarding_track_intro))
                        // Same card as Customize day entry, so the step shows where this lives later.
                        SettingsPanel {
                            onboardingCategories.forEach { category ->
                                FpSwitchRow(stringResource(category.label), category.key in state.tracked, !state.busy, { actions.track(category.key, it) })
                            }
                        }
                        Text(stringResource(Res.string.onboarding_track_later), style = MaterialTheme.typography.bodySmall, color = tones.muted)
                    }
                    6 -> {
                        Text(stringResource(Res.string.reminders), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(Res.string.onboarding_reminders_optional))
                        FpSwitchRow(stringResource(Res.string.period_reminder), state.periodReminder, !state.busy, actions.periodReminder)
                        FpSwitchRow(stringResource(Res.string.daily_reminder), state.dailyReminder, !state.busy, actions.dailyReminder)
                        if (preset != null) {
                            if (state.methodReminder == null) FpButton({ methodEditor = true }, primary = false) { Text(stringResource(Res.string.method_reminder_offer)) }
                            else FpSwitchRow(stringResource(Res.string.method_reminder), state.methodReminder.enabled, !state.busy,
                                { actions.methodReminder(state.methodReminder.copy(enabled = it)) })
                        }
                        Text(stringResource(Res.string.reminder_disclosure), style = MaterialTheme.typography.bodySmall)
                        if (!notificationsAvailable && (state.periodReminder || state.dailyReminder || state.methodReminder?.enabled == true)) {
                            Text(stringResource(Res.string.notifications_off))
                            TextButton(onClick = actions.systemSettings) { Text(stringResource(Res.string.notification_settings)) }
                        }
                        if (state.skippedPeriods > 0) Text(pluralStringResource(Res.plurals.onboarding_skipped_periods, state.skippedPeriods, state.skippedPeriods))
                    }
                }
            }
        }
        state.message?.let { Text(stringResource(it), Modifier.padding(horizontal = FpSpacing.screen), color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth().padding(FpSpacing.screen), horizontalArrangement = Arrangement.SpaceBetween) {
            if (state.page > 0) TextButton(onClick = actions.back, enabled = !state.busy) { Text(stringResource(Res.string.back)) }
            else Spacer(Modifier.width(FpSpacing.touch))
            val canContinue = !state.busy && when (state.page) {
                2 -> state.validPill
                4 -> state.unknown || state.typicalLength.toIntOrNull() in 15..90
                else -> true
            }
            FpButton(if (state.page == 6) actions.finish else actions.next, enabled = canContinue) {
                Text(stringResource(if (state.page == 6) Res.string.onboarding_finish else Res.string.onboarding_continue))
            }
        }
    }
    if (state.askOngoing) AlertDialog(onDismissRequest = actions.dismissOngoing, title = { Text(stringResource(Res.string.onboarding_still_ongoing)) },
        text = { Text(stringResource(Res.string.onboarding_still_ongoing_body)) },
        confirmButton = { TextButton(onClick = { actions.ongoing(true) }) { Text(stringResource(Res.string.onboarding_ongoing_yes)) } },
        dismissButton = { TextButton(onClick = { actions.ongoing(false) }) { Text(stringResource(Res.string.onboarding_ongoing_no)) } })
}
