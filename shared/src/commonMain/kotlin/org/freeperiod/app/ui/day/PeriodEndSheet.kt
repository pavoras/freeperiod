package org.freeperiod.app.ui.day

import org.freeperiod.shared.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.freeperiod.shared.stringResource
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import org.freeperiod.app.ui.theme.LocalDaylight
import kotlinx.datetime.LocalDate

/**
 * Asks when a period entered for a past day ended, as a bottom sheet over the day entry. The period is already
 * saved (still going on, or only that day when a later period follows), so swiping the sheet away or "Still ongoing"
 * keeps it that way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodEndSheet(start: LocalDate, latest: LocalDate, ongoing: Boolean, onDismiss: () -> Unit, onEnd: (LocalDate) -> Unit) {
    val t = LocalDaylight.current
    val picker = rememberDatePickerState(initialDisplayedMonthMillis = start.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                dateFromEpochDay(utcTimeMillis.floorDiv(MILLIS_PER_DAY)) in start..latest
            override fun isSelectableYear(year: Int): Boolean = year in start.year..latest.year
        })
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = t.surface, modifier = Modifier.testTag("period-end-sheet")) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            // The question as a plain title, without the picker's tall "selected date" header.
            Text(stringResource(Res.string.period_end_date), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp)
                .semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            DatePicker(picker, colors = DatePickerDefaults.colors(containerColor = t.surface), showModeToggle = false,
                title = null, headline = null)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(if (ongoing) Res.string.period_still_ongoing else Res.string.cancel)) }
                TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                    picker.selectedDateMillis?.let { onEnd(dateFromEpochDay(it.floorDiv(MILLIS_PER_DAY))) }
                }) { Text(stringResource(Res.string.confirm)) }
            }
        }
    }
}

/** The date picker works in UTC milliseconds at the start of each day. */
private const val MILLIS_PER_DAY = 86_400_000L
