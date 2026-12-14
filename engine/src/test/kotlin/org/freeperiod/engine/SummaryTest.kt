package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.*
import org.junit.Test

class SummaryTest {
    private val day = LocalDate(2026, 3, 1)

    @Test fun periodsTouchingTheRangeWithTheirLengthAndDaysToTheNextStart() {
        val periods = listOf(Period(3, day.plus(26, DAY), null), Period(1, day.minus(30, DAY), day.minus(26, DAY)),
            Period(2, day.minus(2, DAY), day.plus(2, DAY)))
        val facts = summary(periods, emptyList(), day, day.plus(27, DAY))
        assertEquals(listOf(SummaryPeriod(day.minus(2, DAY), day.plus(2, DAY), 5, 28), SummaryPeriod(day.plus(26, DAY), null, null, null)),
            facts.periods)
        assertEquals(listOf(0L, 1, 2, 26, 27).map { day.plus(it, DAY) }, facts.days.map { it.date })
        assertTrue(facts.days.all { it.periodDay })
    }

    @Test fun loggedDaysInRangeOnlyAndEmptyEntriesLeftOut() {
        val logs = listOf(DayLog(day.plus(5, DAY), mood = Mood.GOOD), DayLog(day.plus(6, DAY)), DayLog(day.minus(1, DAY), mood = Mood.LOW))
        val facts = summary(emptyList(), logs, day, day.plus(10, DAY))
        assertEquals(listOf(SummaryDay(day.plus(5, DAY), false, logs[0])), facts.days)
        assertTrue(facts.periods.isEmpty())
    }
}
