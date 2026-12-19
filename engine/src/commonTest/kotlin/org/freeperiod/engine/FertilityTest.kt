package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.test.*

class FertilityTest {
    private val centre = LocalDate(2026, 4, 23)
    private val range = PredictionState.Range(centre.minus(1, DAY), centre.plus(1, DAY), Basis.HISTORY, 3, 5, 10)
    private val enabled = Situation(fertileWindowEnabled = true)

    @Test fun threeDayPredictionSpansEightDays() {
        val window = requireNotNull(fertileWindow(range, enabled))
        assertEquals(LocalDate(2026, 4, 3)..LocalDate(2026, 4, 10), window)
        assertEquals(8L, daysBetween(window.start, window.endInclusive) + 1)
    }

    @Test fun wideRangeStaysAtMostEightDaysAroundTheMiddle() {
        // Next period likely Nov 1–7 used to give 12 days; now the middle (Nov 4) decides.
        val wide = range.copy(earliest = LocalDate(2026, 11, 1), latest = LocalDate(2026, 11, 7))
        assertEquals(LocalDate(2026, 10, 15)..LocalDate(2026, 10, 22), fertileWindow(wide, enabled))
    }

    @Test fun singleDayPredictionSpansSixDays() {
        val window = requireNotNull(fertileWindow(range.copy(earliest = centre, latest = centre), enabled))
        assertEquals(centre.minus(19, DAY)..centre.minus(14, DAY), window)
        assertEquals(6L, daysBetween(window.start, window.endInclusive) + 1)
    }

    @Test fun peakDayIsTheMiddleOfTheRangeMinusFourteenInsideTheWindow() {
        assertEquals(LocalDate(2026, 4, 9), peakDay(range, enabled))
        val wide = range.copy(earliest = LocalDate(2026, 11, 1), latest = LocalDate(2026, 11, 7))
        assertEquals(LocalDate(2026, 10, 21), peakDay(wide, enabled))
        assertTrue(requireNotNull(peakDay(wide, enabled)) in requireNotNull(fertileWindow(wide, enabled)))
        assertNull(peakDay(PredictionState.NoData, enabled))
    }

    /** Range for a cycle that started on [cycleStart], as [predict] builds it: middle = start + cycle length. */
    private fun cycle(cycleStart: LocalDate, length: Int, halfWidth: Int): PredictionState.Range {
        val middle = cycleStart.plus(length, DAY)
        return range.copy(earliest = middle.minus(halfWidth, DAY), latest = middle.plus(halfWidth, DAY), cycleLength = length)
    }

    @Test fun noWindowWhenTheEstimateFallsOnOrBeforeThePeriodStart() {
        val start = LocalDate(2026, 4, 1)
        for (state in listOf(cycle(start, 16, 0), cycle(start, 19, 0), cycle(start, 20, 1), cycle(start, 16, 1))) {
            assertNull(fertileWindow(state, enabled), "$state")
            assertNull(peakDay(state, enabled), "$state")
        }
    }

    @Test fun shortCycleWindowStartsOnCycleDayTwoAtTheEarliest() {
        val start = LocalDate(2026, 4, 1)
        assertEquals(start.plus(1, DAY), requireNotNull(fertileWindow(cycle(start, 21, 1), enabled)).start)
        assertEquals(start.plus(7, DAY), peakDay(cycle(start, 21, 1), enabled))
        assertEquals(start.plus(1, DAY), requireNotNull(fertileWindow(cycle(start, 20, 0), enabled)).start)
        assertEquals(start.plus(8, DAY)..start.plus(15, DAY), fertileWindow(cycle(start, 28, 1), enabled))
    }

    @Test fun enabledByDefaultAndCanBeDisabled() {
        assertTrue(Situation().fertileWindowEnabled)
        assertNotNull(fertileWindow(range, Situation()))
        assertNull(fertileWindow(range, Situation(fertileWindowEnabled = false)))
    }

    @Test fun noFertileWindowWhenVaries() {
        assertNull(fertileWindow(PredictionState.Varies(25, 60, 4, 10), enabled))
        assertNull(fertileWindow(PredictionState.Paused, enabled))
        assertNull(fertileWindow(PredictionState.RangePassed(centre, 3, 33), enabled))
    }

    @Test fun hormonalMethodsDisallowFertileWindow() {
        for (phase in LifePhase.entries) for (method in Method.entries) for (on in listOf(false, true)) {
            val allowed = on && phase in setOf(LifePhase.REGULAR, LifePhase.TRYING_TO_CONCEIVE, LifePhase.PERIMENOPAUSE) &&
                method in setOf(Method.NONE, Method.IUD_COPPER, Method.COPPER_CHAIN, Method.COPPER_BALL, Method.CONDOM, Method.OTHER)
            val situation = Situation(phase = phase, method = method, fertileWindowEnabled = on)
            assertEquals(allowed, situation.fertileWindowAllowed(), "$phase/$method/$on")
            assertEquals(allowed, fertileWindow(range, situation) != null, "$phase/$method/$on")
        }
    }
}
