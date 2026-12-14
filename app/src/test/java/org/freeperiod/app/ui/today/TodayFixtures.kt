package org.freeperiod.app.ui.today

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.*

/** Shared history keeps screenshots, layout checks and timeline checks on the same dates. */
internal fun todayFixture(scenario: String, today: LocalDate = LocalDate(2026, 4, 12)): TodayUiState {
    val latest = when (scenario) {
        "ongoing" -> LocalDate(2026, 4, 10)
        "rangePassed" -> today.minus(35, DAY)
        "menopause" -> LocalDate(2025, 9, 1)
        else -> LocalDate(2026, 4, 1)
    }
    val periods = if (scenario == "empty") emptyList() else (0..3).map { index ->
        val start = latest.minus((3 - index) * 28L, DAY)
        Period(index + 1L, start, if (scenario == "ongoing" && index == 3) null else start.plus(4, DAY))
    }
    val situation = when (scenario) {
        "scheduledBreak" -> Situation(method = Method.PILL_COMBINED, pill = PillSchedule(LocalDate(2026, 4, 1), 21, 7))
        "menopause" -> Situation(phase = LifePhase.MENOPAUSE)
        "fertile" -> Situation()
        else -> Situation(fertileWindowEnabled = false)
    }
    val data = BackupData(periods = periods, dayLogs = if (scenario == "empty") emptyList() else listOf(DayLog(today, mood = Mood.GOOD)),
        tags = emptyList(), settings = BackupSettings(null, false))
    return todayState(data, today, situation = situation)
}
