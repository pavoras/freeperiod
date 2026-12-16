package org.freeperiod.app.ui.day

import org.freeperiod.shared.resources.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodEndPicker(start: LocalDate, today: LocalDate, onDismiss: () -> Unit, onStart: (LocalDate?) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = start.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = dateFromEpochDay(utcTimeMillis.floorDiv(MILLIS_PER_DAY))
                return date in start..today
            }
            override fun isSelectableYear(year: Int): Boolean = year in start.year..today.year
        })
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = {
        TextButton(enabled = picker.selectedDateMillis != null, onClick = {
            picker.selectedDateMillis?.let { onStart(dateFromEpochDay(it.floorDiv(MILLIS_PER_DAY))) }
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

/** The date picker works in UTC milliseconds at the start of each day. */
private const val MILLIS_PER_DAY = 86_400_000L
