package org.freeperiod.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.app.data.Repository
import org.freeperiod.app.ui.day.*
import org.freeperiod.app.currentDate
import org.freeperiod.app.daysBetween
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

data class HistoryUiState(
    val today: LocalDate,
    val phase: LifePhase = LifePhase.REGULAR,
    val fullMonthsSinceLastEnd: Int? = null,
    val monthlySymptoms: Map<YearMonth, Map<Symptom, Int>> = emptyMap(),
    val longCycleHintIds: Set<Long> = emptySet(),
    val cycles: List<Cycle> = emptyList(),
    val cycleLength: Double? = null,
    val periodLength: Double? = null,
    val eligibleCycles: Int = 0,
    val completedPeriods: Int = 0,
    val symptomCounts: Map<Symptom, Int> = emptyMap(),
    val symptomCycles: Int = 0,
    val loading: Boolean = true,
    val writing: Boolean = false,
    val error: Boolean = false,
    val overrides: List<UiOverride> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val customCategories: List<CustomCategory> = emptyList(),
    val ownSymptomCounts: Map<Long, Int> = emptyMap(),
    val monthlyOwnSymptoms: Map<YearMonth, Map<Long, Int>> = emptyMap(),
    /** Last [CHART_DAYS] days: one chart per shown category with the chart switched on and entries, and the period days. */
    val charts: List<HistoryChart> = emptyList(),
    val recentPeriodDays: Set<LocalDate> = emptySet(),
    /** The diary: every day with an entry up to today, newest first. */
    val diary: List<DiaryDay> = emptyList(),
    val situation: Situation = Situation(),
)

/** A day in the diary list and whether it lies inside a logged period. */
data class DiaryDay(val log: DayLog, val periodDay: Boolean)

/**
 * A category over time. [levels]: its items from low (index 0, bottom row) to high, in the order the user set;
 * [values] are indexes into it. For a counted category [levels] is null and [values] are the counts per day.
 */
data class HistoryChart(val category: EntryCategory, val levels: List<EntryItem>?, val values: Map<LocalDate, Int>)

/** Charts in day-entry order; a hidden category has none, a hidden item only gets a row while it is in range. */
private fun charts(data: BackupData, days: List<SummaryDay>, today: LocalDate): List<HistoryChart> {
    val entry = dayEntryState(data, today, today).copy(log = DayLog(today))
    return entryCategories(entry).filter { it.charted(data.overrides) }.mapNotNull { category ->
        val items = entry.entryItems(category, includeHidden = true)
        val chart = if (category.counted()) HistoryChart(category, null, days.associate { day ->
            day.date to items.sumOf { item -> item.tag?.takeIf { it.id in day.log.tagIds }?.let { day.log.tagCounts[it.id] ?: 1 } ?: 0 }
        }.filterValues { it > 0 }) else {
            val picked = days.mapNotNull { day -> items.firstOrNull { day.log.has(it) }?.let { day.date to it } }.toMap()
            val levels = items.filter { !it.hidden || it in picked.values }
            HistoryChart(category, levels, picked.mapValues { levels.indexOf(it.value) })
        }
        chart.takeIf { it.values.isNotEmpty() }
    }
}

internal fun historyState(data: BackupData, today: LocalDate): HistoryUiState {
    val periods = data.periods.filter { it.start <= today }
    val started = periods.sortedBy { it.start }
    val cycles = PeriodRules.cycles(periods)
    val eligible = cycles.filter { it.eligible }
    val lengths = periods.mapNotNull { period ->
        period.end?.let { Math.toIntExact(daysBetween(period.start, it) + 1) }
    }
    val window = cycles.takeLast(3)
    val symptomCategories = data.customCategories.filter { it.builtInField() == "symptoms" }.map { it.id }.toSet()
    val ownSymptoms = data.tags.filter { it.categoryId in symptomCategories }.map { it.id }.toSet()
    fun ownCounts(logs: List<DayLog>) = logs.flatMap { it.tagIds.intersect(ownSymptoms) }.groupingBy { it }.eachCount()
    val recent = summary(periods, data.dayLogs, today.minus(CHART_DAYS - 1L, DAY), today).days
    return HistoryUiState(today = today, phase = data.situation.phase,
        fullMonthsSinceLastEnd = fullMonthsSinceLastPeriodEnded(periods, today),
        monthlySymptoms = data.dayLogs.filter { it.date <= today }.groupBy { YearMonth.from(it.date.toJavaLocalDate()) }.mapValues { (_, logs) ->
            logs.flatMap { it.symptoms }.groupingBy { it }.eachCount()
        }, longCycleHintIds = longCycleHints(cycles) - data.hintDismissals, cycles = cycles,
        cycleLength = eligible.takeIf { it.isNotEmpty() }?.let { Stats.median(it.map { cycle -> cycle.length }) },
        periodLength = lengths.takeIf { it.isNotEmpty() }?.let(Stats::median),
        eligibleCycles = eligible.size, completedPeriods = lengths.size,
        symptomCounts = if (window.isEmpty()) emptyMap() else Stats.symptomCounts(data.dayLogs, window.first().start, window.last().nextStart),
        symptomCycles = window.size, loading = false, overrides = data.overrides, tags = data.tags, customCategories = data.customCategories,
        ownSymptomCounts = if (window.isEmpty()) emptyMap() else ownCounts(data.dayLogs.filter { it.date >= window.first().start && it.date < window.last().nextStart }),
        monthlyOwnSymptoms = data.dayLogs.filter { it.date <= today }.groupBy { YearMonth.from(it.date.toJavaLocalDate()) }.mapValues { (_, logs) -> ownCounts(logs) },
        charts = charts(data, recent, today),
        recentPeriodDays = recent.filter { it.periodDay }.map { it.date }.toSet(),
        diary = data.dayLogs.filter { it.date <= today && !it.isEmpty() }.sortedByDescending { it.date }.map { log ->
            DiaryDay(log, PeriodRules.periodOn(started, log.date, today) != null)
        }, situation = data.situation)
}

class HistoryViewModel(private val repository: Repository, private val clock: () -> LocalDate = { currentDate() }) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryUiState(today = clock()))
    val state = mutableState.asStateFlow()
    private var pending: Job? = null

    init {
        viewModelScope.launch {
            merge(repository.periods.map { Unit }, repository.dayLogs.map { Unit }, repository.situation.map { Unit }, repository.hintDismissals.map { Unit }, repository.overrides.map { Unit }, repository.tags.map { Unit },
                repository.customCategories.map { Unit }).collect { refresh().join() }
        }
    }

    fun refresh(): Job = enqueue { reload() }
    fun onResume(): Job = refresh()

    fun setCycleIncluded(id: Long, included: Boolean): Job = enqueue {
        mutableState.update { it.copy(writing = true, error = false) }
        val period = requireNotNull(repository.snapshot().periods.find { it.id == id })
        repository.updatePeriod(period.copy(cycleUse = if (included) CycleUse.INCLUDE else CycleUse.EXCLUDE)).getOrThrow()
        reload()
    }

    fun dismissLongCycleHint(id: Long): Job = enqueue { repository.dismissLongCycleHint(id); reload() }

    private suspend fun reload() { mutableState.value = historyState(repository.snapshot(), clock()) }

    private fun enqueue(action: suspend () -> Unit): Job {
        val previous = pending
        return viewModelScope.launch {
            previous?.join()
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, error = true) }
            } finally {
                mutableState.update { it.copy(writing = false) }
            }
        }.also { pending = it }
    }
}

internal fun excludedCyclesInRange(cycles: List<Cycle>, visibleIds: Set<Long>): List<Cycle> =
    cycles.filter { !it.eligible && it.startPeriodId in visibleIds }
