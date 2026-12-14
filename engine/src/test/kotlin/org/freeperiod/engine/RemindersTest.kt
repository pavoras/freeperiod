package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.*
import org.junit.Test

class RemindersTest {
    @Test fun persistedTimesKeepOptionalSecondsAndGroupedFractionDigits() {
        val json = kotlinx.serialization.json.Json
        listOf("08:15", "08:15:01", "08:15:00.001", "08:15:00.000001", "08:15:00.000000001").forEach {
            val encoded = "\"$it\""
            val time = json.decodeFromString(LocalTimeSerializer, encoded)
            assertEquals(encoded, json.encodeToString(LocalTimeSerializer, time))
        }
        assertEquals(json.decodeFromString(LocalTimeSerializer, "\"08:15:01\""),
            json.decodeFromString(LocalTimeSerializer, "\"08:15:01.\""))
    }

    private val earliest = LocalDate(2026, 4, 22)
    private val state = PredictionState.Range(earliest, earliest.plus(2, DAY), Basis.HISTORY, 3, 5, 26)

    @Test fun reminderFiresTwoDaysBefore() {
        assertTrue(periodReminderDue(state, 1, 2, earliest.minus(2, DAY), null))
        assertFalse(periodReminderDue(state, 1, 2, earliest.minus(3, DAY), null))
        assertFalse(periodReminderDue(state, 1, 2, earliest.plus(1, DAY), null))
    }

    @Test fun reminderNotRepeatedForSameRange() {
        assertFalse(periodReminderDue(state, 1, 2, earliest.minus(2, DAY), 1))
        assertTrue(periodReminderDue(state, 2, 2, earliest.minus(2, DAY), 1))
        assertFalse(periodReminderDue(state, null, 2, earliest.minus(2, DAY), null))
    }

    @Test fun reminderCatchesUpIfMissedDay() {
        assertTrue(periodReminderDue(state, 1, 2, earliest.minus(1, DAY), null))
        assertTrue(periodReminderDue(state, 1, 2, earliest, null))
    }

    @Test fun noReminderWhenPausedOrVaries() {
        listOf(PredictionState.Paused, PredictionState.Varies(25, 60, 4, 26), PredictionState.NoData,
            PredictionState.NeedMoreData(26), PredictionState.RangePassed(earliest, 1, 26)).forEach {
            assertFalse(periodReminderDue(it, 1, 2, earliest.minus(2, DAY), null))
        }
    }

    @Test fun zeroDaysBeforeFiresOnlyAtEarliest() {
        assertFalse(periodReminderDue(state, 1, 0, earliest.minus(1, DAY), null))
        assertTrue(periodReminderDue(state, 1, 0, earliest, null))
        assertFalse(periodReminderDue(state, 1, -1, earliest, null))
    }
}
