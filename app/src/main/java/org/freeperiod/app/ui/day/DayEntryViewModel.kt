package org.freeperiod.app.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.freeperiod.app.data.PeriodValidationException
import org.freeperiod.app.data.Repository
import org.freeperiod.app.currentDate
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

enum class DayEntryError { OVERLAP, END_BEFORE_START, START_IN_FUTURE, END_IN_FUTURE, TAG_NAME, STORAGE }

sealed interface DayEntryEvent {
    data class Cleared(val previous: DayLog) : DayEntryEvent
    data object SuggestPeriodStart : DayEntryEvent
}

data class DayEntryUiState(
    val date: LocalDate,
    val today: LocalDate,
    val log: DayLog = DayLog(date),
    val tags: List<Tag> = emptyList(),
    val periodStart: Boolean = false,
    val periodEnd: Boolean = false,
    val canEndPeriod: Boolean = false,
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

internal fun dayEntryState(data: BackupData, date: LocalDate, today: LocalDate): DayEntryUiState {
    val started = data.periods.filter { it.start <= today }.sortedBy { it.start }
    val near = (-7L..7L).map { date.plus(it, DAY) }
    return DayEntryUiState(
        date, today, log = data.dayLogs.find { it.date == date } ?: DayLog(date), tags = data.tags,
        periodStart = data.periods.any { it.start == date }, periodEnd = data.periods.any { it.end == date },
        canEndPeriod = data.periods.any { it.start <= date }, loading = false,
        situation = data.situation, customCategories = data.customCategories, overrides = data.overrides,
        periodDay = PeriodRules.periodOn(started, date, today) != null,
        entryDays = data.dayLogs.filter { !it.isEmpty() && it.date in near }.map { it.date }.toSet(),
        periodDays = near.filter { PeriodRules.periodOn(started, it, today) != null }.toSet(),
    )
}

class DayEntryViewModel(
    private val date: LocalDate,
    private val repository: Repository,
    private val clock: () -> LocalDate = { currentDate() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(DayEntryUiState(date, clock()))
    val state = mutableState.asStateFlow()
    private val eventChannel = Channel<DayEntryEvent>(Channel.UNLIMITED)
    val events = eventChannel.receiveAsFlow()
    private var pending: Job? = null

    init {
        viewModelScope.launch {
            merge(repository.periods.map { Unit }, repository.dayLogs.map { Unit }, repository.tags.map { Unit },
                repository.situation.map { Unit }, repository.customCategories.map { Unit }, repository.overrides.map { Unit })
                .collect { refresh().join() }
        }
    }

    fun refresh(): Job = enqueue { reload() }
    fun onResume(): Job = refresh()
    suspend fun awaitWrites() { pending?.join() }
    fun dismissError() { mutableState.update { it.copy(error = null) } }

    fun setFlow(value: FlowLevel?): Job = editLog(suggestStart = true) { it.copy(flow = value) }
    fun setMood(value: Mood?): Job = selectBuiltIn("mood", value?.name)
    fun setPain(value: Pain?): Job = selectBuiltIn("pain", value?.name)
    fun setSex(value: Sex?): Job = selectBuiltIn("sex", value?.name)
    fun setDischarge(value: Discharge?): Job = selectBuiltIn("discharge", value?.name)
    fun setLevel(field: String, name: String?): Job = selectBuiltIn(field, name)
    fun setOvulationTest(value: OvulationTest?): Job = editLog { it.copy(ovulationTest = value) }
    fun setNote(value: String): Job = editLog { it.copy(note = value.takeUnless(String::isEmpty)) }
    fun toggleSymptom(value: Symptom): Job = editLog {
        it.copy(symptoms = if (value in it.symptoms) it.symptoms - value else it.symptoms + value)
    }
    fun setCount(id: Long, times: Int): Job = editLog { EntrySelection.setCount(it, id, times) }
    fun addItem(field: String?, categoryId: Long?, name: String, icon: String, categoryName: String): Job = mutate {
        val tag = if (field != null) repository.addBuiltInItem(field, name, icon, categoryName)
            else repository.addTag(name, categoryId, icon)
        val data = repository.snapshot()
        repository.saveDayLog(EntrySelection.tag(currentLog(), tag.id, data.tags, data.customCategories))
    }
    fun toggleTag(id: Long): Job = editLogWithData { log, data -> EntrySelection.tag(log, id, data.tags, data.customCategories) }
    private fun selectBuiltIn(field: String, name: String?): Job = editLogWithData { log, data ->
        EntrySelection.builtIn(log, field, name, data.tags, data.customCategories)
    }

    fun clearDay(): Job = mutate {
        val previous = currentLog()
        repository.saveDayLog(DayLog(date))
        if (!previous.isEmpty()) eventChannel.send(DayEntryEvent.Cleared(previous))
    }

    fun undoClear(previous: DayLog): Job = mutate {
        require(previous.date == date)
        repository.saveDayLog(previous)
    }

    fun startPeriod(end: LocalDate? = null): Job = mutate { repository.addPeriod(date, end).getOrThrow() }

    fun removePeriodStart(): Job = mutate {
        repository.snapshot().periods.find { it.start == date }?.let { repository.deletePeriod(it.id) }
    }

    fun setPeriodEnd(enabled: Boolean): Job = mutate {
        val periods = repository.snapshot().periods
        if (enabled) {
            periods.filter { it.start <= date }.maxByOrNull { it.start }?.let {
                repository.endPeriod(it.id, date).getOrThrow()
            }
        } else {
            periods.find { it.end == date }?.let { repository.updatePeriod(it.copy(end = null)).getOrThrow() }
        }
    }

    fun addTag(name: String): Job = mutate {
        if (validTagName(name)) {
            val tag = repository.addTag(name)
            val log = currentLog()
            repository.saveDayLog(log.copy(tagIds = log.tagIds + tag.id))
        }
    }

    fun renameTag(id: Long, name: String): Job = mutate {
        if (validTagName(name, id)) repository.renameTag(id, name)
    }

    fun archiveTag(id: Long): Job = mutate { repository.archiveTag(id) }

    private suspend fun validTagName(name: String, id: Long? = null): Boolean {
        val valid = name.isNotBlank() && repository.snapshot().tags.none {
            it.id != id && it.name.equals(name.trim(), ignoreCase = true)
        }
        if (!valid) mutableState.update { it.copy(error = DayEntryError.TAG_NAME) }
        return valid
    }

    private fun editLog(suggestStart: Boolean = false, transform: (DayLog) -> DayLog): Job =
        editLogWithData(suggestStart) { log, _ -> transform(log) }

    private fun editLogWithData(suggestStart: Boolean = false, transform: (DayLog, BackupData) -> DayLog): Job = mutate {
        val data = repository.snapshot()
        val previous = data.dayLogs.find { it.date == date } ?: DayLog(date)
        val log = transform(previous, data)
        repository.saveDayLog(log)
        if (suggestStart && log.flow != previous.flow && PeriodRules.suggestsPeriodStart(log, data.periods, clock())) {
            eventChannel.send(DayEntryEvent.SuggestPeriodStart)
        }
    }

    private suspend fun currentLog(): DayLog = repository.snapshot().dayLogs.find { it.date == date } ?: DayLog(date)
    private suspend fun reload() {
        val error = mutableState.value.error
        mutableState.value = dayEntryState(repository.snapshot(), date, clock()).copy(error = error)
    }

    private fun mutate(action: suspend () -> Unit): Job = enqueue {
        if (date > clock()) return@enqueue
        mutableState.update { it.copy(error = null) }
        action()
        reload()
    }

    // Each tap keeps its own save, ordered before subsequent taps and observer refreshes.
    // Transformations read the persisted log so queued edits cannot overwrite newer fields.
    private fun enqueue(action: suspend () -> Unit): Job {
        val previous = pending
        return viewModelScope.launch {
            previous?.join()
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val error = when ((failure as? PeriodValidationException)?.error) {
                    PeriodError.OVERLAP -> DayEntryError.OVERLAP
                    PeriodError.END_BEFORE_START -> DayEntryError.END_BEFORE_START
                    PeriodError.START_IN_FUTURE -> DayEntryError.START_IN_FUTURE
                    PeriodError.END_IN_FUTURE -> DayEntryError.END_IN_FUTURE
                    null -> DayEntryError.STORAGE
                }
                mutableState.update { it.copy(loading = false, error = error) }
            }
        }.also { pending = it }
    }
}
