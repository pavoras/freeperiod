package org.freeperiod.app.reminders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.LifePhase
import org.freeperiod.engine.Period
import org.freeperiod.engine.PredictionSettings
import org.freeperiod.engine.PredictionState
import org.freeperiod.engine.Recurrence
import org.freeperiod.engine.Reminder
import org.freeperiod.engine.ReminderKind
import org.freeperiod.engine.Situation
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings
import org.freeperiod.engine.predict

class ReminderPlanTest {
    private val evening = LocalTime(20, 0)
    private val periods = listOf(
        Period(1, LocalDate(2026, 1, 1), LocalDate(2026, 1, 5)),
        Period(2, LocalDate(2026, 1, 29), LocalDate(2026, 2, 2)),
        Period(3, LocalDate(2026, 2, 26), LocalDate(2026, 3, 2)),
    )

    private fun data(vararg reminders: Reminder, paused: Boolean = false, situation: Situation = Situation()) =
        BackupData(periods = periods, dayLogs = emptyList(), tags = emptyList(), settings = BackupSettings(28, paused),
            situation = situation, reminders = reminders.toList())

    private fun daily(id: Long = 1, time: LocalTime = evening, recurrence: Recurrence = Recurrence.Daily, enabled: Boolean = true) =
        Reminder(id, ReminderKind.DAILY_LOG, null, recurrence, time, enabled)

    private fun period(daysBefore: Int = 2) = Reminder(7, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(9, 0), true, daysBefore)

    @Test
    fun dailyStartsTodayUntilItsTimeHasPassed() {
        val before = plannedReminders(data(daily()), LocalDateTime(2026, 3, 5, 19, 59))
        assertEquals(LocalDate(2026, 3, 5), before.first().date)
        val after = plannedReminders(data(daily()), LocalDateTime(2026, 3, 5, 20, 0))
        assertEquals(LocalDate(2026, 3, 6), after.first().date)
        assertEquals("reminder:1:${LocalDate(2026, 3, 6).toEpochDays()}", after.first().identifier)
    }

    @Test
    fun neverMoreThanTheLimitSoonestFirstAcrossReminders() {
        val plan = plannedReminders(data(daily(1, LocalTime(8, 0)), daily(2, LocalTime(21, 0))), LocalDateTime(2026, 3, 5, 12, 0))
        assertEquals(PLANNED_REMINDERS_MAX, plan.size)
        assertEquals(listOf(2L, 1L, 2L), plan.take(3).map { it.reminder.id })
        assertTrue(plan.zipWithNext().all { (a, b) -> a.at <= b.at })
        assertEquals(LocalDate(2026, 3, 5).plus(30, DAY), plan.last().date)
    }

    @Test
    fun monthEndDaysFollowTheRecurrence() {
        val plan = plannedReminders(data(daily(recurrence = Recurrence.MonthlyOnDay(31))), LocalDateTime(2026, 1, 31, 21, 0), limit = 3)
        assertEquals(listOf(LocalDate(2026, 2, 28), LocalDate(2026, 3, 31), LocalDate(2026, 4, 30)), plan.map { it.date })
    }

    @Test
    fun pastOneTimeAndDisabledRemindersAreLeftOut() {
        val plan = plannedReminders(data(daily(1, recurrence = Recurrence.Once(LocalDate(2026, 3, 1))), daily(2, enabled = false)),
            LocalDateTime(2026, 3, 5, 12, 0))
        assertEquals(emptyList(), plan)
    }

    @Test
    fun periodReminderComesDaysBeforeTheEarliestPredictedDay() {
        val now = LocalDateTime(2026, 3, 5, 12, 0)
        val earliest = (predict(periods, PredictionSettings(28, false), Situation(), now.date) as PredictionState.Range).earliest
        val plan = plannedReminders(data(period(3)), now)
        assertEquals(listOf(PlannedReminder(period(3), earliest.minus(3, DAY), 3)), plan)
    }

    @Test
    fun periodReminderPausesWithPredictions() {
        val now = LocalDateTime(2026, 3, 5, 12, 0)
        assertEquals(emptyList(), plannedReminders(data(period(), paused = true), now))
        assertEquals(emptyList(), plannedReminders(data(period(), situation = Situation(phase = LifePhase.PREGNANT)), now))
    }

    @Test
    fun periodReminderWhoseDayHasPassedIsNotScheduled() {
        val now = LocalDateTime(2026, 3, 5, 12, 0)
        val earliest = (predict(periods, PredictionSettings(28, false), Situation(), now.date) as PredictionState.Range).earliest
        val tooEarly = earliest.minus(1, DAY).let { LocalDateTime(it, LocalTime(10, 0)) }
        assertEquals(emptyList(), plannedReminders(data(period(1)), tooEarly))
    }
}
