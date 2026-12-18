package org.freeperiod.engine

import kotlinx.datetime.LocalDate
import kotlin.test.*

class PeriodEditTest {
    private fun d(value: String) = LocalDate.parse("2026-$value")
    private fun p(id: Long, start: String, end: String? = null, use: CycleUse = CycleUse.AUTO) =
        Period(id, d(start), end?.let(::d), use)
    private fun days(periods: List<Period>) = periods.sortedBy { it.start }.map { it.start to it.end }
    private val today = d("04-20")

    // Toggling a day on

    @Test fun dayNextToAPeriodJoinsIt() {
        val after = PeriodEdit.dayOn(listOf(p(1, "03-01", "03-05")), d("03-06"), today)
        assertEquals(PeriodChange.JOINED, after.change)
        assertEquals(listOf(p(1, "03-01", "03-06")), after.periods)
        val before = PeriodEdit.dayOn(listOf(p(1, "03-01", "03-05")), d("02-28"), today)
        assertEquals(listOf(p(1, "02-28", "03-05")), before.periods)
    }

    @Test fun dayBetweenTwoPeriodsMakesOne() {
        val result = PeriodEdit.dayOn(listOf(p(1, "03-01", "03-05", CycleUse.EXCLUDE), p(2, "03-07", "03-09")), d("03-06"), today)
        assertEquals(PeriodChange.JOINED, result.change)
        assertEquals(listOf(p(1, "03-01", "03-09", CycleUse.EXCLUDE)), result.periods)
    }

    @Test fun dayBeforeAnOngoingPeriodMovesItsStart() {
        val result = PeriodEdit.dayOn(listOf(p(1, "04-18")), d("04-17"), today)
        assertEquals(listOf(p(1, "04-17")), result.periods)
    }

    @Test fun fillUpToTenDays() {
        val periods = listOf(p(1, "03-01", "03-03"))
        val result = PeriodEdit.dayOn(periods, d("03-10"), today)
        assertEquals(PeriodChange.FILLED, result.change)
        assertEquals(listOf(p(1, "03-01", "03-10")), result.periods)
    }

    @Test fun elevenDaysStartANewPeriod() {
        val result = PeriodEdit.dayOn(listOf(p(1, "03-01", "03-03")), d("03-11"), today)
        assertEquals(PeriodChange.NEW, result.change)
        assertEquals(listOf(d("03-01") to d("03-03"), d("03-11") to d("03-11")), days(result.periods))
    }

    @Test fun finishedPeriodIsNeverStretchedOverAMonth() {
        // The bug: "last day" on a day a month later stretched the earlier period to it.
        val periods = listOf(p(1, "03-01", "03-05"))
        val result = PeriodEdit.dayOn(periods, d("04-02"), today)
        assertEquals(PeriodChange.NEW, result.change)
        assertEquals(p(1, "03-01", "03-05"), result.periods.single { it.id == 1L })
        assertEquals(listOf(d("03-01") to d("03-05"), d("04-02") to d("04-02")), days(result.periods))
    }

    @Test fun dayBeforeAPeriodWithAGapStartsANewOne() {
        // Filling only goes forward from a start.
        val result = PeriodEdit.dayOn(listOf(p(1, "03-05", "03-07")), d("03-02"), today)
        assertEquals(PeriodChange.NEW, result.change)
        assertEquals(2, result.periods.size)
    }

    @Test fun fillThatReachesTheNextPeriodJoinsIt() {
        val result = PeriodEdit.dayOn(listOf(p(1, "03-01", "03-02"), p(2, "03-08", "03-09")), d("03-07"), today)
        assertEquals(PeriodChange.FILLED, result.change)
        assertEquals(listOf(p(1, "03-01", "03-09")), result.periods)
    }

    @Test fun undoAfterAFillFirstRemovesTheFilledDaysThenTheTappedDay() {
        val periods = listOf(p(1, "03-01", "03-03"))
        val result = PeriodEdit.dayOn(periods, d("03-08"), today)
        assertEquals(2, result.steps.size)
        val (first, second) = result.steps
        assertEquals(periods, first.before)
        assertEquals(listOf(d("03-01") to d("03-03"), d("03-08") to d("03-08")), days(first.after))
        assertEquals(first.after, second.before)
        assertEquals(result.periods, second.after)
        // Undo runs the steps backwards: the tapped day alone, then nothing new.
        assertTrue(PeriodEdit.sameDays(result.steps.last().before, first.after))
        assertTrue(PeriodEdit.sameDays(result.steps.first().before, periods))
    }

    @Test fun afterUndoingAFillTheTappedDayStandsAloneEvenWhenNewPeriodsGoOn() {
        val result = PeriodEdit.dayOn(listOf(p(1, "04-10", "04-12")), d("04-15"), today, openNew = true)
        assertEquals(PeriodChange.FILLED, result.change)
        assertEquals(listOf(d("04-10") to d("04-12"), d("04-15") to d("04-15")), days(result.steps.first().after))
    }

    @Test fun joinAndNewPeriodTakeOneStep() {
        assertEquals(1, PeriodEdit.dayOn(listOf(p(1, "03-01", "03-05")), d("03-06"), today).steps.size)
        assertEquals(1, PeriodEdit.dayOn(emptyList(), d("03-06"), today).steps.size)
    }

    @Test fun todayGoesOn() {
        assertEquals(listOf(Period(0, today, null)), PeriodEdit.dayOn(emptyList(), today, today).periods)
        // Joined to yesterday's last day: the period goes on.
        assertEquals(listOf(p(1, "04-17", null)), PeriodEdit.dayOn(listOf(p(1, "04-17", "04-19")), today, today).periods)
    }

    @Test fun pastDayIsOnlyThatDayUnlessOpenIsAsked() {
        assertEquals(listOf(p(0, "04-10", "04-10")), PeriodEdit.dayOn(emptyList(), d("04-10"), today).periods)
        assertEquals(listOf(p(0, "04-10", null)), PeriodEdit.dayOn(emptyList(), d("04-10"), today, openNew = true).periods)
        // A later period already exists: the new one cannot go on past it.
        assertEquals(listOf(d("04-10") to d("04-10"), d("04-15") to d("04-16")),
            days(PeriodEdit.dayOn(listOf(p(1, "04-15", "04-16")), d("04-10"), today, openNew = true).periods))
    }

    @Test fun futureAndMarkedDaysAreUnchanged() {
        val periods = listOf(p(1, "03-01", "03-05"))
        assertEquals(PeriodChange.UNCHANGED, PeriodEdit.dayOn(periods, d("04-21"), today).change)
        assertEquals(PeriodChange.UNCHANGED, PeriodEdit.dayOn(periods, d("03-03"), today).change)
        assertTrue(PeriodEdit.dayOn(periods, d("03-03"), today).steps.isEmpty())
    }

    // Toggling a day off

    @Test fun firstDayOffMovesTheStart() {
        val result = PeriodEdit.dayOff(listOf(p(1, "03-01", "03-05")), d("03-01"), today)
        assertEquals(PeriodChange.SHORTENED, result.change)
        assertEquals(listOf(p(1, "03-02", "03-05")), result.periods)
    }

    @Test fun lastDayOffMovesTheEnd() {
        assertEquals(listOf(p(1, "03-01", "03-04")), PeriodEdit.dayOff(listOf(p(1, "03-01", "03-05")), d("03-05"), today).periods)
    }

    @Test fun middleDayOffEndsThePeriodTheDayBefore() {
        val result = PeriodEdit.dayOff(listOf(p(1, "03-01", "03-07")), d("03-04"), today)
        assertEquals(listOf(p(1, "03-01", "03-03")), result.periods)
    }

    @Test fun singleDayOffRemovesThePeriod() {
        val result = PeriodEdit.dayOff(listOf(p(1, "03-01", "03-01"), p(2, "04-01", "04-04")), d("03-01"), today)
        assertEquals(PeriodChange.REMOVED, result.change)
        assertEquals(listOf(p(2, "04-01", "04-04")), result.periods)
    }

    @Test fun ongoingPeriodCountsUpToToday() {
        val ongoing = listOf(p(1, "04-17"))
        assertEquals(listOf(p(1, "04-17", "04-19")), PeriodEdit.dayOff(ongoing, today, today).periods)
        assertEquals(listOf(p(1, "04-17", "04-17")), PeriodEdit.dayOff(ongoing, d("04-18"), today).periods)
        assertEquals(listOf(p(1, "04-18")), PeriodEdit.dayOff(ongoing, d("04-17"), today).periods)
        assertEquals(emptyList(), PeriodEdit.dayOff(listOf(p(1, "04-20")), today, today).periods)
    }

    @Test fun toggleSwitchesBetweenOnAndOff() {
        val periods = listOf(p(1, "03-01", "03-05"))
        val off = PeriodEdit.toggle(periods, d("03-05"), today)
        assertEquals(listOf(p(1, "03-01", "03-04")), off.periods)
        assertEquals(periods, PeriodEdit.toggle(off.periods, d("03-05"), today).periods)
    }

    // Ranges (hold and drag)

    @Test fun rangeMarksEveryDayInEitherOrder() {
        assertEquals(listOf(p(0, "03-01", "03-05")), PeriodEdit.markRange(emptyList(), d("03-05"), d("03-01"), today).periods)
    }

    @Test fun rangeMergesWhatItTouches() {
        val result = PeriodEdit.markRange(listOf(p(1, "03-01", "03-03"), p(2, "03-08", "03-09")), d("03-04"), d("03-07"), today)
        assertEquals(PeriodChange.JOINED, result.change)
        assertEquals(listOf(p(1, "03-01", "03-09")), result.periods)
    }

    @Test fun rangeReachingTodayGoesOnAndFutureDaysAreLeftOut() {
        assertEquals(listOf(p(0, "04-18", null)), PeriodEdit.markRange(emptyList(), d("04-18"), d("04-25"), today).periods)
    }

    @Test fun rangeInsideAPeriodChangesNothing() {
        assertEquals(PeriodChange.UNCHANGED, PeriodEdit.markRange(listOf(p(1, "03-01", "03-09")), d("03-02"), d("03-04"), today).change)
    }

    // "Period started" on Today and the end question (rule 6)

    @Test fun startTodayReopensAPeriodThatEndedToday() {
        assertEquals(listOf(p(1, "04-17", null)), PeriodEdit.startToday(listOf(p(1, "04-17", "04-20")), today).periods)
        assertEquals(listOf(p(1, "04-17", null)), PeriodEdit.startToday(listOf(p(1, "04-17", "04-19")), today).periods)
    }

    @Test fun startTodayFillsAndGoesOn() {
        val result = PeriodEdit.startToday(listOf(p(1, "04-14", "04-16")), today)
        assertEquals(PeriodChange.FILLED, result.change)
        assertEquals(listOf(p(1, "04-14", null)), result.periods)
        assertEquals(listOf(d("04-14") to d("04-16"), today to null), days(result.steps.first().after))
    }

    @Test fun startTodayAfterALongGapIsANewPeriod() {
        val result = PeriodEdit.startToday(listOf(p(1, "03-20", "03-24")), today)
        assertEquals(listOf(d("03-20") to d("03-24"), today to null), days(result.periods))
    }

    @Test fun endIsAskedOnlyWhenTheStartIsAtLeastTheUsualLengthAgo() {
        // Typical length 6 (median of finished periods).
        val periods = listOf(p(1, "01-01", "01-06"), p(2, "02-01", "02-06"), p(3, "03-01", "03-06"))
        assertFalse(PeriodEdit.asksEnd(periods, d("04-17"), today)) // 3 days ago
        assertFalse(PeriodEdit.asksEnd(periods, d("04-15"), today)) // 6 days up to today
        assertTrue(PeriodEdit.asksEnd(periods, d("04-14"), today))
        // Default length 5 without history.
        assertTrue(PeriodEdit.asksEnd(emptyList(), d("04-15"), today))
        assertFalse(PeriodEdit.asksEnd(emptyList(), d("04-16"), today))
    }

    @Test fun sameDaysIgnoresIdsAndOrder() {
        assertTrue(PeriodEdit.sameDays(listOf(p(1, "03-01", "03-02"), p(2, "04-01")), listOf(p(9, "04-01"), p(0, "03-01", "03-02"))))
        assertFalse(PeriodEdit.sameDays(listOf(p(1, "03-01", "03-02")), listOf(p(1, "03-01", "03-03"))))
    }
}
