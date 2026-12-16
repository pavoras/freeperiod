package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.freeperiod.engine.*

@Composable
fun reminderSummary(reminder: Reminder): String {
    val rhythm = if (reminder.kind == ReminderKind.PERIOD_DUE) pluralStringResource(
        Res.plurals.reminder_before_period, requireNotNull(reminder.daysBefore), requireNotNull(reminder.daysBefore))
    else stringResource(when (reminder.recurrence) {
        Recurrence.Daily -> Res.string.recurrence_daily
        is Recurrence.EveryNDays -> Res.string.recurrence_days
        is Recurrence.Weekly -> Res.string.recurrence_weekly
        is Recurrence.MonthlyOnDay -> Res.string.recurrence_monthly
        is Recurrence.EveryNMonths -> Res.string.recurrence_months
        is Recurrence.Once -> Res.string.recurrence_once
    })
    return stringResource(Res.string.reminder_summary_time, rhythm, reminder.time.toString())
}
