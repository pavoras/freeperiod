package org.freeperiod.app.reminders

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.PredictionMode
import org.freeperiod.engine.PredictionSettings
import org.freeperiod.engine.PredictionState
import org.freeperiod.engine.Recurrence
import org.freeperiod.engine.Reminder
import org.freeperiod.engine.ReminderKind
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.nextDate
import org.freeperiod.engine.predict
import org.freeperiod.engine.predictionMode

/**
 * A pattern the system repeats by itself at the reminder's time, so the reminder keeps coming without the app being
 * opened: every day, on one weekday, or on one day of the month (only days 1–28, which every month has).
 */
sealed interface RepeatRule {
    data object Daily : RepeatRule
    data class Weekly(val day: DayOfWeek) : RepeatRule
    data class Monthly(val day: Int) : RepeatRule {
        init { require(day in 1..28) { "Repeating month day must be in 1..28" } }
    }
}

/**
 * One notification handed to the system ahead of time, first shown at [at] on [date]; with [repeat] the system repeats
 * it by itself. [days] until the earliest predicted day for period reminders.
 */
data class PlannedReminder(
    val reminder: Reminder,
    val date: LocalDate,
    val days: Int?,
    val at: LocalDateTime = LocalDateTime(date, reminder.time),
    val repeat: RepeatRule? = null,
) {
    /** Stable per reminder and day (or per repeating reminder), like Android's work names. */
    val identifier: String get() = if (repeat != null) "reminder:${reminder.id}:repeat" else "reminder:${reminder.id}:${date.toEpochDays()}"
}

/** iOS keeps at most 64 pending notifications per app; a few stay free. */
const val PLANNED_REMINDERS_MAX = 60

/**
 * Notifications to schedule for platforms that run no app code when a reminder fires (iOS). Same dates as Android:
 * period reminders [Reminder.daysBefore] the earliest predicted day while predictions are statistical and not paused,
 * other reminders on each date of their recurrence, at local wall-clock times after [now].
 *
 * Period reminders come first, so they are never crowded out. Like Android, a period reminder whose time has passed is
 * still shown (at the next full minute) until the earliest predicted day has passed, unless its date is in [delivered]
 * (reminder id to the date last shown). Recurrences the system can repeat by itself ([RepeatRule]) take one entry each and
 * never run out. One-time reminders come next, one entry each however far ahead (beyond [horizonDays] too); the
 * remaining slots, up to [limit], go to the soonest dates of the other recurrences within [horizonDays], which the app
 * tops up whenever it opens or the data changes.
 */
fun plannedReminders(
    data: BackupData,
    now: LocalDateTime,
    delivered: Map<Long, LocalDate> = emptyMap(),
    limit: Int = PLANNED_REMINDERS_MAX,
    horizonDays: Int = 400,
): List<PlannedReminder> {
    val today = now.date
    val end = today.plus(horizonDays, DAY)
    val enabled = data.reminders.filter { it.enabled }
    val periodReminders = enabled.filter { it.kind == ReminderKind.PERIOD_DUE }.mapNotNull { periodReminder(it, data, now, delivered[it.id]) }
    val repeating = mutableListOf<PlannedReminder>()
    val once = mutableListOf<PlannedReminder>()
    val single = mutableListOf<PlannedReminder>()
    enabled.filter { it.kind != ReminderKind.PERIOD_DUE }.forEach { reminder ->
        val first = firstDate(reminder.recurrence, reminder.time, now) ?: return@forEach
        val rule = reminder.recurrence.repeatRule()
        if (rule != null && firstDate(rule.recurrence(), reminder.time, now) == first) {
            repeating += PlannedReminder(reminder, first, null, repeat = rule)
            return@forEach
        }
        // A one-time reminder (implant, IUD) may lie years ahead; it keeps its slot however far away it is.
        if (reminder.recurrence is Recurrence.Once) {
            once += PlannedReminder(reminder, first, null)
            return@forEach
        }
        var count = 0
        var date: LocalDate? = first
        while (date != null && date <= end && count < limit) {
            single += PlannedReminder(reminder, date, null)
            count++
            date = reminder.recurrence.nextDate(date, inclusive = false)
        }
    }
    val order = compareBy<PlannedReminder> { it.at }.thenBy { it.reminder.id }
    return (periodReminders.sortedWith(order) + repeating.sortedWith(order) + once.sortedWith(order) + single.sortedWith(order))
        .take(limit).sortedWith(order)
}

private fun periodReminder(reminder: Reminder, data: BackupData, now: LocalDateTime, delivered: LocalDate?): PlannedReminder? {
    if (data.settings.predictionsPaused || data.situation.predictionMode() != PredictionMode.STATISTICAL) return null
    val daysBefore = reminder.daysBefore ?: return null
    val prediction = predict(data.periods, PredictionSettings(data.settings.typicalCycleLength, data.settings.predictionsPaused),
        data.situation, now.date) as? PredictionState.Range ?: return null
    val date = prediction.earliest.minus(daysBefore, DAY)
    if (date == delivered) return null
    val requested = LocalDateTime(date, reminder.time)
    val at = if (requested > now) requested else nextMinute(now)
    if (at.date > prediction.earliest) return null
    return PlannedReminder(reminder, date, (prediction.earliest.toEpochDays() - at.date.toEpochDays()).toInt(), at)
}

/** The first date of [recurrence] whose [time] comes after [now]. */
private fun firstDate(recurrence: Recurrence, time: LocalTime, now: LocalDateTime): LocalDate? {
    val date = recurrence.nextDate(now.date, inclusive = true) ?: return null
    return if (LocalDateTime(date, time) > now) date else recurrence.nextDate(date, inclusive = false)
}

/** The start of the next minute: the system shows notifications at whole minutes. */
private fun nextMinute(now: LocalDateTime): LocalDateTime {
    val minute = now.hour * 60 + now.minute + 1
    return if (minute == 24 * 60) LocalDateTime(now.date.plus(1, DAY), LocalTime(0, 0))
    else LocalDateTime(now.date, LocalTime(minute / 60, minute % 60))
}

/** The repeating pattern with exactly the dates of this recurrence from its first date on, if there is one. */
private fun Recurrence.repeatRule(): RepeatRule? = when (this) {
    Recurrence.Daily -> RepeatRule.Daily
    is Recurrence.EveryNDays -> when (n) {
        1 -> RepeatRule.Daily
        7 -> RepeatRule.Weekly(anchor.dayOfWeek)
        else -> null
    }
    is Recurrence.Weekly -> RepeatRule.Weekly(day)
    is Recurrence.MonthlyOnDay -> if (day <= 28) RepeatRule.Monthly(day) else null
    is Recurrence.EveryNMonths -> if (n == 1 && anchor.day <= 28) RepeatRule.Monthly(anchor.day) else null
    is Recurrence.Once -> null
}

private fun RepeatRule.recurrence(): Recurrence = when (this) {
    RepeatRule.Daily -> Recurrence.Daily
    is RepeatRule.Weekly -> Recurrence.Weekly(day)
    is RepeatRule.Monthly -> Recurrence.MonthlyOnDay(day)
}

/** A period reminder handed to the system; once [at] has passed the system has shown it (Android's delivered date). */
data class HandedPeriodReminder(val id: Long, val date: LocalDate, val at: LocalDateTime) {
    companion object {
        fun of(plan: List<PlannedReminder>) =
            plan.filter { it.reminder.kind == ReminderKind.PERIOD_DUE }.map { HandedPeriodReminder(it.reminder.id, it.date, it.at) }

        /** One line per reminder: id, date, time shown. */
        fun encode(handed: List<HandedPeriodReminder>): String = handed.joinToString("\n") { "${it.id} ${it.date} ${it.at}" }

        /** Unreadable lines are skipped. */
        fun decode(text: String): List<HandedPeriodReminder> = text.lineSequence().mapNotNull { line ->
            val parts = line.trim().split(' ')
            if (parts.size != 3) return@mapNotNull null
            runCatching { HandedPeriodReminder(parts[0].toLong(), LocalDate.parse(parts[1]), LocalDateTime.parse(parts[2])) }.getOrNull()
        }.toList()
    }
}
