package org.freeperiod.app.reminders

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.PredictionMode
import org.freeperiod.engine.PredictionSettings
import org.freeperiod.engine.PredictionState
import org.freeperiod.engine.Reminder
import org.freeperiod.engine.ReminderKind
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.nextDate
import org.freeperiod.engine.predict
import org.freeperiod.engine.predictionMode

/** One notification handed to the system ahead of time; [days] until the predicted period for period reminders. */
data class PlannedReminder(val reminder: Reminder, val date: LocalDate, val days: Int?) {
    val at: LocalDateTime get() = LocalDateTime(date, reminder.time)
    /** Stable per reminder and day, like Android's work names. */
    val identifier: String get() = "reminder:${reminder.id}:${date.toEpochDays()}"
}

/** iOS keeps at most 64 pending notifications per app; a few stay free. */
const val PLANNED_REMINDERS_MAX = 60

/**
 * Notifications to schedule for platforms that run no app code when a reminder fires (iOS). Same dates as Android:
 * period reminders [Reminder.daysBefore] the earliest predicted day while predictions are statistical and not paused,
 * other reminders on each date of their recurrence. Only times after [now] in local wall-clock time, soonest first, at
 * most [limit]; the app plans again whenever it opens or the data changes, so the list never runs dry.
 */
fun plannedReminders(data: BackupData, now: LocalDateTime, limit: Int = PLANNED_REMINDERS_MAX, horizonDays: Int = 400): List<PlannedReminder> {
    val today = now.date
    val end = today.plus(horizonDays, DAY)
    val planned = mutableListOf<PlannedReminder>()
    data.reminders.filter { it.enabled }.forEach { reminder ->
        if (reminder.kind == ReminderKind.PERIOD_DUE) {
            if (data.settings.predictionsPaused || data.situation.predictionMode() != PredictionMode.STATISTICAL) return@forEach
            val daysBefore = reminder.daysBefore ?: return@forEach
            val prediction = predict(data.periods, PredictionSettings(data.settings.typicalCycleLength, data.settings.predictionsPaused),
                data.situation, today) as? PredictionState.Range ?: return@forEach
            val date = prediction.earliest.minus(daysBefore, DAY)
            if (LocalDateTime(date, reminder.time) > now) planned += PlannedReminder(reminder, date, daysBefore)
        } else {
            var count = 0
            var date = reminder.recurrence.nextDate(today, inclusive = true)
            while (date != null && date <= end && count < limit) {
                if (LocalDateTime(date, reminder.time) > now) { planned += PlannedReminder(reminder, date, null); count++ }
                date = reminder.recurrence.nextDate(date, inclusive = false)
            }
        }
    }
    return planned.sortedWith(compareBy<PlannedReminder> { it.at }.thenBy { it.reminder.id }).take(limit)
}
