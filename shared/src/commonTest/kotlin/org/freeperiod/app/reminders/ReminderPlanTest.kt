package org.freeperiod.app.reminders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DayOfWeek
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

    private val noon = LocalDateTime(2026, 3, 5, 12, 0)
    private val earliest = (predict(periods, PredictionSettings(28, false), Situation(), noon.date) as PredictionState.Range).earliest

    @Test
    fun dailyRepeatsAsOneEntryStartingTodayUntilItsTimeHasPassed() {
        val before = plannedReminders(data(daily()), LocalDateTime(2026, 3, 5, 19, 59)).single()
        assertEquals(LocalDate(2026, 3, 5), before.date)
        assertEquals(RepeatRule.Daily, before.repeat)
        assertEquals("reminder:1:repeat", before.identifier)
        val after = plannedReminders(data(daily()), LocalDateTime(2026, 3, 5, 20, 0)).single()
        assertEquals(LocalDate(2026, 3, 6), after.date)
    }

    @Test
    fun recurrencesTheSystemCanRepeatTakeOneEntryEach() {
        val plan = plannedReminders(data(
            daily(1, recurrence = Recurrence.Weekly(DayOfWeek.MONDAY)),
            daily(2, recurrence = Recurrence.MonthlyOnDay(15)),
            daily(3, recurrence = Recurrence.EveryNDays(7, LocalDate(2026, 2, 26))),
            daily(4, recurrence = Recurrence.EveryNMonths(1, LocalDate(2026, 1, 10))),
            daily(5, recurrence = Recurrence.EveryNDays(1, LocalDate(2026, 3, 1))),
        ), noon)
        assertEquals(mapOf(
            1L to RepeatRule.Weekly(DayOfWeek.MONDAY), 2L to RepeatRule.Monthly(15), 3L to RepeatRule.Weekly(DayOfWeek.THURSDAY),
            4L to RepeatRule.Monthly(10), 5L to RepeatRule.Daily,
        ), plan.associate { it.reminder.id to it.repeat })
        assertEquals(LocalDate(2026, 3, 9), plan.first { it.reminder.id == 1L }.date)
        assertEquals(LocalDate(2026, 3, 5), plan.first { it.reminder.id == 3L }.date)
        assertEquals(LocalDate(2026, 3, 10), plan.first { it.reminder.id == 4L }.date)
    }

    @Test
    fun recurrencesThatStartLaterOrSkipMonthsAreSingleDates() {
        val later = plannedReminders(data(daily(recurrence = Recurrence.EveryNDays(1, LocalDate(2026, 3, 10)))), noon, limit = 3)
        assertEquals(listOf(LocalDate(2026, 3, 10), LocalDate(2026, 3, 11), LocalDate(2026, 3, 12)), later.map { it.date })
        assertTrue(later.all { it.repeat == null })
        val plan = plannedReminders(data(daily(recurrence = Recurrence.MonthlyOnDay(31))), LocalDateTime(2026, 1, 31, 21, 0), limit = 3)
        assertEquals(listOf(LocalDate(2026, 2, 28), LocalDate(2026, 3, 31), LocalDate(2026, 4, 30)), plan.map { it.date })
        assertEquals("reminder:1:${LocalDate(2026, 2, 28).toEpochDays()}", plan.first().identifier)
    }

    @Test
    fun neverMoreThanTheLimitSoonestFirstAcrossReminders() {
        val plan = plannedReminders(data(daily(1, LocalTime(8, 0), Recurrence.EveryNDays(2, noon.date)),
            daily(2, LocalTime(21, 0), Recurrence.EveryNDays(2, noon.date))), noon)
        assertEquals(PLANNED_REMINDERS_MAX, plan.size)
        assertEquals(listOf(2L, 1L, 2L), plan.take(3).map { it.reminder.id })
        assertTrue(plan.zipWithNext().all { (a, b) -> a.at <= b.at })
        assertEquals(noon.date.plus(60, DAY), plan.last().date)
    }

    @Test
    fun periodReminderIsNeverCrowdedOutAndDailyRemindersNeverRunOut() {
        val busy = (1L..10L).map { daily(it, recurrence = Recurrence.EveryNDays(2, noon.date)) }
        val plan = plannedReminders(data(*busy.toTypedArray(), daily(11), period(0)), noon)
        assertTrue(earliest > noon.date.plus(12, DAY))
        assertEquals(PLANNED_REMINDERS_MAX, plan.size)
        assertEquals(earliest, plan.single { it.reminder.kind == ReminderKind.PERIOD_DUE }.date)
        assertEquals(RepeatRule.Daily, plan.single { it.reminder.id == 11L }.repeat)
    }

    @Test
    fun pastOneTimeAndDisabledRemindersAreLeftOut() {
        val plan = plannedReminders(data(daily(1, recurrence = Recurrence.Once(LocalDate(2026, 3, 1))), daily(2, enabled = false)), noon)
        assertEquals(emptyList(), plan)
    }

    @Test
    fun oneTimeRemindersYearsAheadKeepTheirSlotBeyondTheHorizon() {
        val implant = LocalDate(2028, 9, 1)
        val busy = (1L..10L).map { daily(it, recurrence = Recurrence.EveryNDays(2, noon.date)) }
        val plan = plannedReminders(data(*busy.toTypedArray(), daily(11, recurrence = Recurrence.Once(implant)),
            daily(12, recurrence = Recurrence.Once(noon.date.plus(500, DAY)))), noon)
        assertEquals(PLANNED_REMINDERS_MAX, plan.size)
        assertEquals(implant, plan.single { it.reminder.id == 11L }.date)
        assertEquals(noon.date.plus(500, DAY), plan.single { it.reminder.id == 12L }.date)
        assertTrue(plan.zipWithNext().all { (a, b) -> a.at <= b.at })
    }

    @Test
    fun periodReminderComesDaysBeforeTheEarliestPredictedDay() {
        val plan = plannedReminders(data(period(3)), noon)
        assertEquals(listOf(PlannedReminder(period(3), earliest.minus(3, DAY), 3)), plan)
    }

    @Test
    fun periodReminderPausesWithPredictions() {
        assertEquals(emptyList(), plannedReminders(data(period(), paused = true), noon))
        assertEquals(emptyList(), plannedReminders(data(period(), situation = Situation(phase = LifePhase.PREGNANT)), noon))
    }

    @Test
    fun periodReminderWhoseTimeHasPassedComesAtTheNextMinuteLikeAndroid() {
        val late = LocalDateTime(earliest.minus(1, DAY), LocalTime(10, 0, 30))
        val plan = plannedReminders(data(period(3)), late).single()
        assertEquals(earliest.minus(3, DAY), plan.date)
        assertEquals(LocalDateTime(earliest.minus(1, DAY), LocalTime(10, 1)), plan.at)
        assertEquals(1, plan.days)
        assertEquals(LocalDateTime(earliest, LocalTime(0, 0)),
            plannedReminders(data(period(3)), LocalDateTime(earliest.minus(1, DAY), LocalTime(23, 59, 30))).single().at)
    }

    @Test
    fun deliveredOrTooLatePeriodRemindersAreLeftOut() {
        val late = LocalDateTime(earliest.minus(1, DAY), LocalTime(10, 0))
        assertEquals(emptyList(), plannedReminders(data(period(3)), late, delivered = mapOf(7L to earliest.minus(3, DAY))))
        assertEquals(1, plannedReminders(data(period(3)), late, delivered = mapOf(7L to earliest.minus(31, DAY))).size)
        assertEquals(emptyList(), plannedReminders(data(period(0)), LocalDateTime(earliest, LocalTime(23, 59, 30))))
    }

    @Test
    fun handedPeriodRemindersRoundTrip() {
        val handed = HandedPeriodReminder.of(plannedReminders(data(period(3), daily()), noon))
        assertEquals(listOf(HandedPeriodReminder(7, earliest.minus(3, DAY), LocalDateTime(earliest.minus(3, DAY), LocalTime(9, 0)))), handed)
        assertEquals(handed, HandedPeriodReminder.decode(HandedPeriodReminder.encode(handed) + "\nbroken line\n"))
        assertEquals(emptyList(), HandedPeriodReminder.decode(""))
    }
}
