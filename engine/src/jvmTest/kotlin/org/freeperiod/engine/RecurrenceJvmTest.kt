package org.freeperiod.engine

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RecurrenceJvmTest {
    @Test fun dayIntervalsKeepTheirRemainderAcrossWideEpochDays() {
        val recurrence = Recurrence.EveryNDays(3, LocalDate(-6_000_000, 1, 1))
        // 15,000 Gregorian blocks exceed the range of an Int epoch day.
        assertEquals(LocalDate(0, 1, 4), recurrence.nextDate(LocalDate(0, 1, 2), true))
    }
}
