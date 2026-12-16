package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.getQuantityString
import org.freeperiod.shared.getString
import android.content.res.Resources
import kotlinx.datetime.toJavaLocalTime
import org.freeperiod.engine.*

internal fun reminderSummary(reminder: Reminder, resources: Resources): String {
    val rhythm = if (reminder.kind == ReminderKind.PERIOD_DUE) resources.getQuantityString(
        Res.plurals.reminder_before_period, requireNotNull(reminder.daysBefore), requireNotNull(reminder.daysBefore))
    else resources.getString(when (reminder.recurrence) {
        Recurrence.Daily -> Res.string.recurrence_daily
        is Recurrence.EveryNDays -> Res.string.recurrence_days
        is Recurrence.Weekly -> Res.string.recurrence_weekly
        is Recurrence.MonthlyOnDay -> Res.string.recurrence_monthly
        is Recurrence.EveryNMonths -> Res.string.recurrence_months
        is Recurrence.Once -> Res.string.recurrence_once
    })
    return resources.getString(Res.string.reminder_summary_time, rhythm, reminder.time.toJavaLocalTime().toString())
}
