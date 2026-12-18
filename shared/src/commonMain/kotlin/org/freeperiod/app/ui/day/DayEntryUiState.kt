package org.freeperiod.app.ui.day

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.freeperiod.app.data.PeriodValidationException
import org.freeperiod.app.currentDate
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

enum class DayEntryError { OVERLAP, END_BEFORE_START, START_IN_FUTURE, END_IN_FUTURE, TAG_NAME, STORAGE }

sealed interface DayEntryEvent {
    data class Cleared(val previous: DayLog) : DayEntryEvent
    data object SuggestPeriodStart : DayEntryEvent
    /** A period day was marked or unmarked ([change] null: a change was undone). */
    data class PeriodChanged(val change: PeriodChange?, val canUndo: Boolean) : DayEntryEvent
    /** A new period that started at least the usual length ago: ask for its end, from [start] to [latest] (today or before a later period). */
    data class AskPeriodEnd(val start: LocalDate, val latest: LocalDate) : DayEntryEvent
}

data class DayEntryUiState(
    val date: LocalDate,
    val today: LocalDate,
    val log: DayLog = DayLog(date),
    val tags: List<Tag> = emptyList(),
    val loading: Boolean = true,
    val error: DayEntryError? = null,
    val situation: Situation = Situation(),
    val customCategories: List<CustomCategory> = emptyList(),
    val overrides: List<UiOverride> = emptyList(),
    /** Inside a logged period (also its ongoing days up to today). */
    val periodDay: Boolean = false,
    /** Days with an entry and period days within a week either side, for the week strip. */
    val entryDays: Set<LocalDate> = emptySet(),
    val periodDays: Set<LocalDate> = emptySet(),
) {
    val readOnly: Boolean get() = date > today
}

fun dayEntryState(data: BackupData, date: LocalDate, today: LocalDate): DayEntryUiState {
    val started = data.periods.filter { it.start <= today }.sortedBy { it.start }
    val near = (-7L..7L).map { date.plus(it, DAY) }
    return DayEntryUiState(
        date, today, log = data.dayLogs.find { it.date == date } ?: DayLog(date), tags = data.tags,
        loading = false,
        situation = data.situation, customCategories = data.customCategories, overrides = data.overrides,
        periodDay = PeriodRules.periodOn(started, date, today) != null,
        entryDays = data.dayLogs.filter { !it.isEmpty() && it.date in near }.map { it.date }.toSet(),
        periodDays = near.filter { PeriodRules.periodOn(started, it, today) != null }.toSet(),
    )
}
