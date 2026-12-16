package org.freeperiod.app.ui.day

import org.freeperiod.shared.resources.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodEndPicker(start: LocalDate, today: LocalDate, onDismiss: () -> Unit, onStart: (LocalDate?) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = start.toJavaLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().toKotlinLocalDate()
                return date in start..today
            }
            override fun isSelectableYear(year: Int): Boolean = year in start.year..today.year
        })
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = {
        TextButton(enabled = picker.selectedDateMillis != null, onClick = {
            picker.selectedDateMillis?.let { onStart(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toKotlinLocalDate()) }
        }) { Text(stringResource(Res.string.confirm)) }
    }, dismissButton = {
        Row {
            TextButton(onClick = { onStart(null) }) { Text(stringResource(Res.string.period_still_ongoing)) }
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        }
    }) {
        DatePicker(picker, title = { Text(stringResource(Res.string.period_end_date)) }, showModeToggle = true)
    }
}
