package org.freeperiod.spike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.freeperiod.spike.resources.Res
import org.freeperiod.spike.resources.accessibility_not_selected
import org.freeperiod.spike.resources.accessibility_off
import org.freeperiod.spike.resources.accessibility_on
import org.freeperiod.spike.resources.accessibility_selected
import org.freeperiod.spike.resources.back
import org.freeperiod.spike.resources.day_entry
import org.freeperiod.spike.resources.day_period_heading
import org.freeperiod.spike.resources.entry_flow
import org.freeperiod.spike.resources.entry_none
import org.freeperiod.spike.resources.entry_note
import org.freeperiod.spike.resources.entry_symptoms
import org.freeperiod.spike.resources.error_storage
import org.freeperiod.spike.resources.flow_heavy
import org.freeperiod.spike.resources.flow_light
import org.freeperiod.spike.resources.flow_medium
import org.freeperiod.spike.resources.flow_spotting
import org.freeperiod.spike.resources.settings_save
import org.freeperiod.spike.resources.symptom_cramps
import org.freeperiod.spike.resources.symptom_fatigue
import org.freeperiod.spike.resources.symptom_headache
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val flowOptions = listOf(
    null to Res.string.entry_none,
    "SPOTTING" to Res.string.flow_spotting,
    "LIGHT" to Res.string.flow_light,
    "MEDIUM" to Res.string.flow_medium,
    "HEAVY" to Res.string.flow_heavy,
)

private val symptomOptions = listOf(
    "CRAMPS" to Res.string.symptom_cramps,
    "HEADACHE" to Res.string.symptom_headache,
    "FATIGUE" to Res.string.symptom_fatigue,
)

@Composable
internal fun DayEditor(date: String, editor: DayEditorViewModel, close: () -> Unit) {
    val focus = LocalFocusManager.current
    val draft = editor.draft
    val editable = !editor.saving && !editor.saved
    LaunchedEffect(editor.saved) {
        if (editor.saved) close()
    }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = close, enabled = editable) { Text(stringResource(Res.string.back)) }
            Button(
                onClick = {
                    focus.clearFocus()
                    editor.save()
                },
                enabled = draft != null && editable,
                modifier = Modifier.testTag("save-entry"),
            ) { Text(stringResource(Res.string.settings_save)) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.day_entry), style = MaterialTheme.typography.headlineMedium)
            Text(date, style = MaterialTheme.typography.bodyLarge)
            if (editor.storageError) {
                Text(stringResource(Res.string.error_storage), color = MaterialTheme.colorScheme.error)
            }
            if (draft != null) {
                EntryFields(draft, editable, editor::edit)
            } else if (!editor.storageError) {
                CircularProgressIndicator()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryFields(draft: DayLogEntity, enabled: Boolean, edit: ((DayLogEntity) -> DayLogEntity) -> Unit) {
    val period = stringResource(Res.string.day_period_heading)
    val periodState = stringResource(if (draft.period) Res.string.accessibility_on else Res.string.accessibility_off)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(period, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(
            checked = draft.period,
            onCheckedChange = { checked -> edit { it.copy(period = checked) } },
            enabled = enabled,
            modifier = Modifier.testTag("period").semantics {
                contentDescription = period
                stateDescription = periodState
            },
        )
    }

    Column {
        Text(stringResource(Res.string.entry_flow), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            flowOptions.forEach { (key, label) ->
                EntryChip(
                    id = "flow-${key ?: "NONE"}",
                    label = label,
                    selected = draft.flow == key,
                    enabled = enabled,
                ) { edit { it.copy(flow = key) } }
            }
        }
    }

    val symptoms = draft.symptomNames()
    Column {
        Text(stringResource(Res.string.entry_symptoms), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            symptomOptions.forEach { (key, label) ->
                EntryChip(
                    id = "symptom-$key",
                    label = label,
                    selected = key in symptoms,
                    enabled = enabled,
                ) {
                    edit { entry ->
                        val current = entry.symptomNames()
                        val updated = if (key in current) current - key else current + key
                        entry.copy(symptoms = updated.sorted().joinToString(";"))
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = draft.note.orEmpty(),
        onValueChange = { note ->
            if (note.length <= 2000) edit { it.copy(note = note.ifEmpty { null }) }
        },
        label = { Text(stringResource(Res.string.entry_note)) },
        enabled = enabled,
        minLines = 2,
        modifier = Modifier.fillMaxWidth().testTag("entry-note").semantics {
            draft.note?.let { stateDescription = it }
        },
    )
}

@Composable
private fun EntryChip(id: String, label: StringResource, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(label)
    val state = stringResource(if (selected) Res.string.accessibility_selected else Res.string.accessibility_not_selected)
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(text) },
        modifier = Modifier.testTag(id).semantics(mergeDescendants = true) {
            contentDescription = text
            stateDescription = state
        },
    )
}

private fun DayLogEntity.symptomNames(): Set<String> = symptoms.split(';').filter(String::isNotEmpty).toSet()
