package org.freeperiod.app.ui.onboarding

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.savedstate.SavedState
import androidx.savedstate.read
import androidx.savedstate.savedState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.ui.day.EntryCategory
import org.freeperiod.app.ui.day.builtInCategories
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import org.freeperiod.engine.*

class OnboardingViewModel(private val repository: Repository, private val settings: SettingsStore,
    private val clock: () -> LocalDate, private val savedState: SavedStateHandle) : ViewModel() {
    constructor(repository: Repository, settings: SettingsStore, clock: () -> LocalDate) : this(repository, settings, clock, SavedStateHandle())
    private val mutableState = MutableStateFlow(restoreOnboarding(savedState.get<SavedState>("draft"), clock()))
    val state = mutableState.asStateFlow()
    init { viewModelScope.launch { repository.periods.collect { periods -> change { it.copy(existingPeriods = periods) } } } }
    private fun change(transform: (OnboardingUiState) -> OnboardingUiState) {
        mutableState.update(transform)
        savedState["draft"] = state.value.savedDraft()
    }
    /** A full restore already contains situation, cycle settings and reminders. */
    fun finishRestoredBackup(): Job = viewModelScope.launch {
        try { settings.update { it.copy(onboardingDone = true) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { change { it.copy(message = Res.string.onboarding_save_error) } }
    }
    fun setPhase(value: LifePhase) = change { it.copy(phase = value) }
    fun setMethod(value: Method) = change { it.copy(method = value, methodReminder = if (it.method == value) it.methodReminder else null) }
    fun setPillRhythm(active: String, rest: String) = change { it.copy(pillActive = active, pillBreak = rest) }
    fun setPackStart(value: String) = change { it.copy(packStart = value) }
    fun setTypicalLength(value: String) = change { it.copy(typicalLength = value, unknown = false) }
    fun setUnknown(value: Boolean) = change { it.copy(unknown = value) }
    fun setPeriodReminder(value: Boolean) = change { it.copy(periodReminder = value) }
    fun setDailyReminder(value: Boolean) = change { it.copy(dailyReminder = value) }
    fun setMethodReminder(value: Reminder?) = change { it.copy(methodReminder = value) }
    fun setTracked(key: String, on: Boolean) = change { it.copy(tracked = if (on) it.tracked + key else it.tracked - key) }
    fun dismissOngoingQuestion() = change { it.copy(askOngoing = false) }
    fun setOngoing(value: Boolean) = change { it.copy(ongoing = value, askOngoing = false) }
    fun setRangeMode(value: Boolean) = change { it.copy(rangeMode = value, rangeStart = null) }
    fun toggleDay(date: LocalDate) {
        if (date > clock() || state.value.periodsCommitted || (state.value.saved(date) && date !in state.value.selectedDays)) return
        val current = state.value
        if (current.rangeMode) {
            val start = current.rangeStart
            if (start == null) change { it.copy(rangeStart = date) }
            else { markRange(start, date); change { it.copy(rangeStart = null) } }
        } else change { it.copy(selectedDays = if (date in it.selectedDays) it.selectedDays - date else it.selectedDays + date,
            ongoing = if (date == it.today) null else it.ongoing) }
    }
    fun markRange(from: LocalDate, to: LocalDate) {
        if (state.value.periodsCommitted) return
        val first = minOf(from, to)
        val last = minOf(maxOf(from, to), clock())
        if (first > last) return
        val days = generateSequence(first) { it.plus(1, DAY) }.takeWhile { it <= last }.toSet()
        change { it.copy(selectedDays = it.selectedDays + days, ongoing = if (it.today in days) null else it.ongoing) }
    }
    fun systemSettingsUnavailable() = change { it.copy(message = Res.string.settings_external_error) }
    fun next() {
        val current = state.value
        if (current.page == 2 && !current.validPill) return
        if (current.page == 3 && current.today in current.selectedDays && current.ongoing == null) {
            change { it.copy(askOngoing = true) }; return
        }
        if (current.page == 4 && !current.unknown && current.typicalLength.toIntOrNull() !in 15..90) return
        val page = if (current.page == 3 && current.hideCycleLength) 5 else (current.page + 1).coerceAtMost(6)
        change { it.copy(page = page, message = null) }
    }
    fun back() = change { it.copy(page = if (it.page == 5 && it.hideCycleLength) 3 else (it.page - 1).coerceAtLeast(0), message = null) }
    fun onResume(): Job = viewModelScope.launch { change { it.copy(today = clock()) } }
    fun skip(): Job {
        when (state.value.page) {
            2 -> if (!state.value.validPill) change { it.copy(pillActive = "", pillBreak = "", packStart = "") }
            3 -> if (!state.value.periodsCommitted) change { it.copy(selectedDays = emptySet(), ongoing = null, rangeStart = null) }
            4 -> change { it.copy(unknown = true) }
            6 -> { change { it.copy(periodReminder = false, dailyReminder = false, methodReminder = null) }; return finish() }
        }
        next()
        return viewModelScope.launch { }
    }
    fun finish(): Job = viewModelScope.launch {
        if (state.value.busy) return@launch
        val draft = state.value.copy(today = clock())
        if (!draft.valid) { change { it.copy(message = Res.string.onboarding_data_error) }; return@launch }
        if (draft.today in draft.selectedDays && draft.ongoing == null) {
            change { it.copy(askOngoing = true) }; return@launch
        }
        change { it.copy(busy = true, message = null) }
        try {
            if (!draft.periodsCommitted) {
                val skipped = repository.addPeriods(draft.draftPeriods)
                change { it.copy(periodsCommitted = true, skippedPeriods = skipped.size) }
                if (skipped.isNotEmpty()) { change { it.copy(page = 6) }; return@launch }
            }
            repository.updateSituation(draft.situation)
            // Only choices that differ from the defaults are stored, like a change in Customize day entry.
            val overrides = repository.snapshot().overrides
            onboardingCategories.filter { (it.key !in draft.tracked) != it.defaultHidden }.forEach { category ->
                val key = "category:${category.key}"
                repository.setUiOverride((overrides.find { it.key == key } ?: UiOverride(key, false, category.order))
                    .copy(hidden = category.key !in draft.tracked))
            }
            if (!draft.hideCycleLength) repository.updateDomainSettings(repository.snapshot().settings.copy(
                typicalCycleLength = if (draft.unknown || draft.typicalLength.isBlank()) null else draft.typicalLength.toInt()))
            settings.migrateReminders(repository)
            val reminders = repository.snapshot().reminders
            listOf(ReminderKind.PERIOD_DUE to draft.periodReminder, ReminderKind.DAILY_LOG to draft.dailyReminder).forEach { (kind, enabled) ->
                val existing = reminders.firstOrNull { it.kind == kind }
                repository.saveReminder(existing?.copy(enabled = enabled) ?: Reminder(0, kind, null, Recurrence.Daily,
                    LocalTime(20, 0), enabled, if (kind == ReminderKind.PERIOD_DUE) 2 else null))
            }
            draft.methodReminder?.let { reminder ->
                val existing = reminders.find { it.kind == reminder.kind && it.recurrence == reminder.recurrence && it.time == reminder.time }
                repository.saveReminder(reminder.copy(id = existing?.id ?: 0))
            }
            settings.update { it.copy(onboardingDone = true) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { change { it.copy(message = Res.string.onboarding_save_error) } }
        finally { change { it.copy(busy = false) } }
    }
}
// The keys and value types are the ones the Android Bundle draft has always used, so a draft saved before an
// update restores after it.
private fun OnboardingUiState.savedDraft() = savedState {
    putInt("page", page); putLongArray("days", selectedDays.map { it.toEpochDay() }.toLongArray())
    putString("phase", phase.name); putString("method", method.name)
    putString("active", pillActive); putString("break", pillBreak); putString("pack", packStart)
    putString("length", typicalLength); putBoolean("unknown", unknown)
    putBoolean("periodReminder", periodReminder); putBoolean("dailyReminder", dailyReminder)
    methodReminder?.let { putString("methodReminder", Json.encodeToString(it)) } ?: putNull("methodReminder")
    ongoing?.let { putBoolean("ongoing", it) }; putBoolean("askOngoing", askOngoing)
    putBoolean("rangeMode", rangeMode); rangeStart?.let { putLong("rangeStart", it.toEpochDay()) }
    putBoolean("committed", periodsCommitted); putInt("skipped", skippedPeriods)
    putStringArray("tracked", tracked.toTypedArray())
}
private fun restoreOnboarding(draft: SavedState?, today: LocalDate): OnboardingUiState {
    if (draft == null) return OnboardingUiState(today = today)
    return draft.read {
        OnboardingUiState(page = getIntOrNull("page") ?: 0, today = today,
            selectedDays = (getLongArrayOrNull("days") ?: longArrayOf()).map(::dateFromEpochDay).toSet(),
            phase = LifePhase.valueOf(getStringOrNull("phase") ?: LifePhase.REGULAR.name),
            method = Method.valueOf(getStringOrNull("method") ?: Method.NONE.name),
            pillActive = getStringOrNull("active").orEmpty(), pillBreak = getStringOrNull("break").orEmpty(), packStart = getStringOrNull("pack").orEmpty(),
            typicalLength = getStringOrNull("length").orEmpty(), unknown = getBooleanOrNull("unknown") ?: false,
            periodReminder = getBooleanOrNull("periodReminder") ?: false, dailyReminder = getBooleanOrNull("dailyReminder") ?: false,
            methodReminder = getStringOrNull("methodReminder")?.let { Json.decodeFromString<Reminder>(it) },
            ongoing = if (contains("ongoing")) getBooleanOrNull("ongoing") else null, askOngoing = getBooleanOrNull("askOngoing") ?: false,
            rangeMode = getBooleanOrNull("rangeMode") ?: false, rangeStart = if (contains("rangeStart")) getLongOrNull("rangeStart")?.let(::dateFromEpochDay) else null,
            periodsCommitted = getBooleanOrNull("committed") ?: false, skippedPeriods = getIntOrNull("skipped") ?: 0,
            tracked = getStringArrayOrNull("tracked")?.toSet() ?: OnboardingUiState(today = today).tracked)
    }
}
