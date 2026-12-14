package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RecurrenceTest {
    private fun d(value: String) = LocalDate.parse(value)
    private val anchor = d("2026-01-31")

    @Test fun persistedSubtypeJson() {
        val cases = listOf(
            Recurrence.Daily to """{"type":"org.freeperiod.engine.Recurrence.Daily"}""",
            Recurrence.EveryNDays(3, anchor) to
                """{"type":"org.freeperiod.engine.Recurrence.EveryNDays","n":3,"anchor":"2026-01-31"}""",
            Recurrence.Weekly(DayOfWeek.MONDAY) to
                """{"type":"org.freeperiod.engine.Recurrence.Weekly","day":"MONDAY"}""",
            Recurrence.MonthlyOnDay(31) to """{"type":"org.freeperiod.engine.Recurrence.MonthlyOnDay","day":31}""",
            Recurrence.EveryNMonths(3, anchor) to
                """{"type":"org.freeperiod.engine.Recurrence.EveryNMonths","n":3,"anchor":"2026-01-31"}""",
            Recurrence.Once(anchor) to """{"type":"org.freeperiod.engine.Recurrence.Once","date":"2026-01-31"}""",
        )
        cases.forEach { (recurrence, expected) ->
            assertEquals(expected, Json.encodeToString<Recurrence>(recurrence))
        }
    }

    @Test fun dailyInclusiveAndExclusive() {
        assertEquals(anchor, Recurrence.Daily.nextDate(anchor, true))
        assertEquals(anchor.plus(1, DAY), Recurrence.Daily.nextDate(anchor, false))
    }

    @Test fun everyThreeDaysAndFutureAnchor() {
        val recurrence = Recurrence.EveryNDays(3, anchor)
        assertEquals(anchor, recurrence.nextDate(anchor.minus(10, DAY), false))
        assertEquals(anchor.plus(3, DAY), recurrence.nextDate(anchor, false))
        assertEquals(anchor.plus(3, DAY), recurrence.nextDate(anchor.plus(3, DAY), true))
        assertEquals(anchor.plus(6, DAY), recurrence.nextDate(anchor.plus(3, DAY), false))
    }

    @Test fun weeklyMonday() {
        val recurrence = Recurrence.Weekly(DayOfWeek.MONDAY)
        assertEquals(d("2026-02-02"), recurrence.nextDate(anchor, true))
        assertEquals(d("2026-02-09"), recurrence.nextDate(d("2026-02-02"), false))
        assertEquals(d("2026-02-02"), recurrence.nextDate(d("2026-02-02"), true))
    }

    @Test fun monthlyDay31ClampsWithoutDrift() {
        val recurrence = Recurrence.MonthlyOnDay(31)
        assertEquals(d("2026-02-28"), recurrence.nextDate(anchor, false))
        assertEquals(d("2024-02-29"), recurrence.nextDate(d("2024-02-01"), true))
        assertEquals(d("2026-03-31"), recurrence.nextDate(d("2026-02-28"), false))
    }

    @Test fun everyThreeMonthsKeepsAnchor() {
        val recurrence = Recurrence.EveryNMonths(3, anchor)
        assertEquals(anchor, recurrence.nextDate(anchor.minus(1, DAY), false))
        assertEquals(d("2026-04-30"), recurrence.nextDate(anchor, false))
        assertEquals(d("2026-04-30"), recurrence.nextDate(d("2026-04-30"), true))
        assertEquals(d("2026-07-31"), recurrence.nextDate(d("2026-04-30"), false))
        assertEquals(d("2026-10-31"), recurrence.nextDate(d("2026-07-31"), false))
        assertEquals(d("2050-01-31"), recurrence.nextDate(d("2049-12-31"), false))
    }

    @Test fun yearlyRecurrenceClampsLeapDayAndReturnsToIt() {
        val recurrence = Recurrence.EveryNMonths(12, d("2024-02-29"))
        assertEquals(d("2025-02-28"), recurrence.nextDate(d("2025-02-28"), true))
        assertEquals(d("2026-02-28"), recurrence.nextDate(d("2025-02-28"), false))
        assertEquals(d("2028-02-29"), recurrence.nextDate(d("2027-02-28"), false))
    }

    @Test fun dayIntervalsCrossAShortMonthAndLeapDay() {
        val recurrence = Recurrence.EveryNDays(2, d("2024-02-27"))
        assertEquals(d("2024-02-29"), recurrence.nextDate(d("2024-02-28"), true))
        assertEquals(d("2024-03-02"), recurrence.nextDate(d("2024-02-29"), false))
    }

    @Test fun dayIntervalsKeepTheirRemainderAcrossWideEpochDays() {
        val recurrence = Recurrence.EveryNDays(3, LocalDate(-6_000_000, 1, 1))
        // 15,000 Gregorian blocks of 146,097 days put Jan 1 of year zero on the same interval.
        assertEquals(d("0000-01-04"), recurrence.nextDate(d("0000-01-02"), true))
    }

    @Test fun oncePastReturnsNull() {
        val recurrence = Recurrence.Once(anchor)
        assertEquals(anchor, recurrence.nextDate(anchor, true))
        assertEquals(anchor, recurrence.nextDate(anchor.minus(1, DAY), false))
        assertNull(recurrence.nextDate(anchor, false))
    }

    @Test fun validatesBounds() {
        listOf(0, 1000).forEach { n ->
            assertThrows(IllegalArgumentException::class.java) { Recurrence.EveryNDays(n, anchor) }
            assertThrows(IllegalArgumentException::class.java) { Recurrence.EveryNMonths(n, anchor) }
        }
        listOf(0, 32).forEach { n -> assertThrows(IllegalArgumentException::class.java) { Recurrence.MonthlyOnDay(n) } }
        Recurrence.EveryNDays(999, anchor)
        Recurrence.EveryNMonths(999, anchor)
    }
}
