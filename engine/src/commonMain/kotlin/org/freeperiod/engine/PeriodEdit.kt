package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** What one edit did to the period days, for the message shown with Undo. */
enum class PeriodChange {
    /** A new period of its own. */
    NEW,
    /** The day joined a period right next to it (or two periods became one). */
    JOINED,
    /** The days between a recent period and the marked day were filled in. */
    FILLED,
    /** A period lost a day at its start or end, or ends the day before the unmarked day. */
    SHORTENED,
    /** A one-day period was removed. */
    REMOVED,
    UNCHANGED,
}

/** One undoable step: all periods before and after it. */
data class PeriodStep(val before: List<Period>, val after: List<Period>)

/**
 * Periods after an edit plus the undo steps that lead there, oldest first. A fill takes two steps, so the first
 * Undo removes only the filled days (the marked day stays) and the next one the marked day.
 * New periods have id 0 until they are saved.
 */
data class PeriodEditResult(val periods: List<Period>, val change: PeriodChange, val steps: List<PeriodStep>)

/**
 * Marking and unmarking single period days (calendar edit mode, diary switch) and ranges (hold and drag).
 * Periods that touch always join; a finished period is never stretched over a longer gap.
 */
object PeriodEdit {
    /** A marked day after a period start fills the days in between when the period is then at most this long. */
    const val FILL_LIMIT = 10

    /** Marks [day] when it is no period day, otherwise unmarks it. [openNew]: see [dayOn]. */
    fun toggle(periods: List<Period>, day: LocalDate, today: LocalDate, openNew: Boolean = day == today): PeriodEditResult =
        if (PeriodRules.periodOn(periods, day, today) != null) dayOff(periods, day, today) else dayOn(periods, day, today, openNew)

    /**
     * Marks [day] as a period day. Next to a period it joins it; after a finished period that started at most
     * [FILL_LIMIT] days before (counting both days), the days in between are filled; otherwise it starts a new period.
     * Marking today keeps the period going (no end yet). [openNew]: a new period stays open, unless one starts later.
     */
    fun dayOn(periods: List<Period>, day: LocalDate, today: LocalDate, openNew: Boolean = day == today): PeriodEditResult {
        if (day > today || PeriodRules.periodOn(periods, day, today) != null) return unchanged(periods)
        // Neither covers the day, so the one before is finished.
        val before = periods.filter { it.start < day }.maxByOrNull { it.start }
        val after = periods.filter { it.start > day }.minByOrNull { it.start }
        val end = if (day == today && after == null) null else day
        val joinsBefore = before?.end == day.minus(1, DAY)
        val joinsAfter = after?.start == day.plus(1, DAY)
        val fills = before?.end != null && !joinsBefore && daysBetween(before.start, day) + 1 <= FILL_LIMIT
        val alone = when {
            joinsBefore && joinsAfter -> join(periods, before!!, after!!)
            joinsBefore -> replace(periods, before!!, before.copy(end = end))
            joinsAfter -> replace(periods, after!!, after.copy(start = day))
            // Before a fill-in the day stands alone (the first Undo goes back to this), so it does not go on.
            else -> periods + Period(0, day, if (openNew && after == null && !fills) null else end)
        }
        val firstStep = PeriodStep(periods, alone)
        if (!fills) return PeriodEditResult(alone, if (joinsBefore || joinsAfter) PeriodChange.JOINED else PeriodChange.NEW, listOf(firstStep))
        val filled = if (joinsAfter) join(periods, before!!, after!!) else replace(periods, before!!, before.copy(end = end))
        return PeriodEditResult(filled, PeriodChange.FILLED, listOf(firstStep, PeriodStep(alone, filled)))
    }

    /**
     * Unmarks [day]: on the first day the start moves one day later, on the last day the end one day earlier,
     * on a day in the middle the period ends the day before (the later days are no longer marked). A one-day
     * period is removed. A period still going on counts up to today.
     */
    fun dayOff(periods: List<Period>, day: LocalDate, today: LocalDate): PeriodEditResult {
        val period = PeriodRules.periodOn(periods, day, today) ?: return unchanged(periods)
        val last = period.end ?: today
        val (next, change) = when {
            period.start == day && last == day -> periods - period to PeriodChange.REMOVED
            period.start == day -> replace(periods, period, period.copy(start = day.plus(1, DAY))) to PeriodChange.SHORTENED
            else -> replace(periods, period, period.copy(end = day.minus(1, DAY))) to PeriodChange.SHORTENED
        }
        return PeriodEditResult(next, change, listOf(PeriodStep(periods, next)))
    }

    /**
     * Marks every day from [first] to [last] (either order, future days left out). Periods it overlaps or touches
     * become one period, which goes on when it reaches today or contains a period that goes on.
     */
    fun markRange(periods: List<Period>, first: LocalDate, last: LocalDate, today: LocalDate): PeriodEditResult {
        val start = minOf(first, last)
        val end = minOf(maxOf(first, last), today)
        if (start > end) return unchanged(periods)
        val touched = periods.filter { it.start <= end.plus(1, DAY) && (it.end ?: today) >= start.minus(1, DAY) }
        if (touched.size == 1 && touched[0].start <= start && (touched[0].end ?: today) >= end) return unchanged(periods)
        val keep = touched.minByOrNull { it.start }
        val open = end == today || touched.any { it.end == null }
        val merged = Period(keep?.id ?: 0, minOf(start, keep?.start ?: start),
            if (open) null else maxOf(end, touched.maxOfOrNull { it.end!! } ?: end), keep?.cycleUse ?: CycleUse.AUTO)
        val next = periods - touched.toSet() + merged
        return PeriodEditResult(next, if (touched.isEmpty()) PeriodChange.NEW else PeriodChange.JOINED, listOf(PeriodStep(periods, next)))
    }

    /**
     * "Period started" on Today: today becomes a period day that goes on. A period that ended today is reopened;
     * otherwise the same rules as marking a day apply (join, fill, or a new period).
     */
    fun startToday(periods: List<Period>, today: LocalDate): PeriodEditResult {
        val covering = PeriodRules.periodOn(periods, today, today)
        if (covering != null) {
            if (covering.end == null) return unchanged(periods)
            val next = replace(periods, covering, covering.copy(end = null))
            return PeriodEditResult(next, PeriodChange.JOINED, listOf(PeriodStep(periods, next)))
        }
        return dayOn(periods, today, today, openNew = true)
    }

    /**
     * Whether a new period on [day] asks for its end: only when it started at least the usual period length ago
     * (more recent ones are simply still going on).
     */
    fun asksEnd(periods: List<Period>, day: LocalDate, today: LocalDate): Boolean =
        daysBetween(day, today) >= PeriodRules.typicalPeriodLength(periods.filter { it.start <= today })

    /** Same days, regardless of ids and order (new periods get their id only when saved). */
    fun sameDays(first: List<Period>, second: List<Period>): Boolean = days(first) == days(second)

    private fun days(periods: List<Period>) = periods.map { Triple(it.start, it.end, it.cycleUse) }.sortedBy { it.first }

    private fun unchanged(periods: List<Period>) = PeriodEditResult(periods, PeriodChange.UNCHANGED, emptyList())

    private fun replace(periods: List<Period>, old: Period, new: Period) = periods.map { if (it === old) new else it }

    /** Two periods with one day between them become one, keeping the earlier one's id and counting choice. */
    private fun join(periods: List<Period>, before: Period, after: Period) =
        replace(periods, before, before.copy(end = after.end)).filterNot { it === after }
}
