package org.freeperiod.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import org.freeperiod.app.plusMonths
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.freeperiod.app.data.AppSettings
import org.freeperiod.app.data.PeriodUndo
import org.freeperiod.app.data.PeriodValidationException
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.currentDate
import org.freeperiod.app.daysBetween
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

class TodayViewModel(
    private val repository: Repository,
    private val settings: SettingsStore,
    private val clock: () -> LocalDate = { currentDate() },
    private val situation: (() -> Situation)? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TodayUiState(clock()))
    private val answered = mutableSetOf<Pair<HomeQuestion, Long?>>()
    private val undo = PeriodUndo(repository)
    val state: StateFlow<TodayUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repository.periods, repository.dayLogs, repository.domainSettings, settings.settings, repository.situation) {
                    _, _, _, _, _ -> Unit
            }.collect { refresh().join() }
        }
        viewModelScope.launch {
            settings.settings.map { it.homeRing }.distinctUntilChanged().collect { ring -> mutableState.update { it.copy(ring = ring) } }
        }
        viewModelScope.launch {
            settings.settings.map { it.homeCardFolded to !it.tipsSeen }.distinctUntilChanged().collect { (folded, tips) ->
                mutableState.update { it.copy(cardFolded = folded, showTips = tips) }
            }
        }
    }

    fun foldCard(folded: Boolean): Job = viewModelScope.launch {
        mutableState.update { it.copy(cardFolded = folded) }
        settings.update { it.copy(homeCardFolded = folded) }
    }

    fun tipsSeen(): Job = viewModelScope.launch {
        mutableState.update { it.copy(showTips = false) }
        settings.update { it.copy(tipsSeen = true) }
    }

    fun endSavedShown() { mutableState.update { it.copy(endSavedShown = true) } }

    /** Calendar edit mode on or off; each visit has its own undo history. */
    fun setEditing(on: Boolean) {
        undo.clear()
        mutableState.update { it.copy(editing = on, endPick = null, notice = null, yearView = if (on) false else it.yearView) }
    }

    /** Edit mode: a tap marks or unmarks [date] (see [PeriodEdit.toggle]). */
    fun toggleDay(date: LocalDate): Job = edit { periods, today -> PeriodEdit.toggle(periods, date, today) }

    /** Hold and drag: every day from [first] to [last] becomes a period day; a single day follows the marking rules. */
    fun markRange(first: LocalDate, last: LocalDate): Job = edit { periods, today ->
        if (first == last) PeriodEdit.dayOn(periods, first, today) else PeriodEdit.markRange(periods, first, last, today)
    }

    /** Takes back the last period edit of this visit. */
    fun undoEdit(): Job = mutate {
        val undone = undo.undo()
        mutableState.update { it.copy(notice = if (undone) notice(null) else null) }
    }

    /** After "Is your period over?": the tapped day is the last day of that period. */
    fun pickEnd(date: LocalDate): Job {
        val id = mutableState.value.endPick ?: return Job().apply { complete() }
        return edit { periods, today ->
            val period = periods.find { it.id == id }
            if (period == null || date < period.start || date > today) PeriodEditResult(periods, PeriodChange.UNCHANGED, emptyList())
            else {
                val next = periods.map { if (it.id == id) it.copy(end = date) else it }
                mutableState.update { it.copy(endPick = null) }
                PeriodEditResult(next, PeriodChange.SHORTENED, listOf(PeriodStep(periods, next)))
            }
        }
    }

    fun cancelEndPick() { mutableState.update { it.copy(endPick = null, error = null) } }

    /** Yes picks the last day (or the first one); no is remembered for this period. */
    fun answer(question: HomeQuestion, yes: Boolean): Job = viewModelScope.launch {
        val id = mutableState.value.questionPeriodId ?: return@launch
        if (yes) {
            val period = repository.snapshot().periods.find { it.id == id }
            // Over: tap its last day. Started: mark the days in edit mode.
            if (question == HomeQuestion.PERIOD_STARTED) setEditing(true)
            mutableState.update {
                it.copy(question = null, endPick = if (question == HomeQuestion.PERIOD_OVER) period?.id else null)
            }
        } else {
            // Kept here too, so a refresh that read the settings before the write cannot bring the question back.
            answered += question to id
            mutableState.update { it.copy(question = null) }
            settings.update {
                if (question == HomeQuestion.PERIOD_OVER) it.copy(askedEndFor = id) else it.copy(askedStartAfter = id)
            }
        }
    }

    fun jumpToToday() { mutableState.update { it.copy(todayJump = it.todayJump + 1, jumpMonth = null, yearView = false) } }

    fun showYear(year: Boolean) { mutableState.update { it.copy(yearView = year) } }

    /** A month tapped in the year view opens in the scrolling calendar. */
    fun openMonth(month: YearMonth) {
        mutableState.update { it.copy(yearView = false, month = month, jumpMonth = month, todayJump = it.todayJump + 1) }
    }

    fun showRing(ring: Boolean): Job = viewModelScope.launch {
        mutableState.update { it.copy(ring = ring) }
        settings.update { it.copy(homeRing = ring) }
    }

    fun refresh(): Job = viewModelScope.launch {
        try {
            recompute(repository.snapshot(), settings.settings.first())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.update { it.copy(loading = false, error = TodayError()) }
        }
    }

    fun onResume(): Job = refresh()

    fun showMonth(month: YearMonth): Job {
        mutableState.update { it.copy(month = month) }
        return refresh()
    }

    /** "Period started": today is a period day that goes on (a period that ended today or yesterday goes on again). */
    fun startPeriodToday(): Job = edit(after = {
        val ongoing = repository.snapshot().periods.lastOrNull { it.end == null && it.start <= clock() }
        mutableState.update { it.copy(startedPeriodId = ongoing?.id, endSaved = null) }
    }) { periods, today -> PeriodEdit.startToday(periods, today) }

    fun confirmEnd(date: LocalDate): Job = mutate {
        val ongoing = requireNotNull(repository.snapshot().periods.lastOrNull { it.end == null && it.start <= clock() })
        // Reject a stale card after midnight instead of saving the wrong bleeding day.
        require(date == periodEndForTapToday(ongoing, clock()))
        val saved = repository.endPeriod(ongoing.id, date).getOrThrow()
        mutableState.update { it.copy(endSaved = PeriodEndReceipt(ongoing, saved), endSavedShown = false) }
    }

    fun undoPeriodEnd(receipt: PeriodEndReceipt): Job = mutate {
        val current = repository.snapshot().periods.find { it.id == receipt.after.id }
        require(current == receipt.after)
        repository.updatePeriod(receipt.before).getOrThrow()
        mutableState.update { it.copy(endSaved = null) }
    }

    fun pausePredictions(): Job = mutate {
        repository.updateDomainSettings(repository.snapshot().settings.copy(predictionsPaused = true))
    }

    fun dismissError() { mutableState.update { it.copy(error = null) } }

    /** Saves a period edit with undo and shows what it did. */
    private fun edit(after: suspend () -> Unit = {}, change: (List<Period>, LocalDate) -> PeriodEditResult): Job = mutate {
        val result = change(repository.snapshot().periods, clock())
        if (undo.save(result)) {
            after()
            mutableState.update { it.copy(notice = notice(result.change)) }
        }
    }

    private fun notice(change: PeriodChange?) = EditNotice((mutableState.value.notice?.serial ?: 0) + 1, change, undo.canUndo)

    private fun mutate(action: suspend () -> Unit): Job = viewModelScope.launch {
        if (mutableState.value.writing) return@launch
        mutableState.update { it.copy(writing = true, error = null) }
        try {
            action()
            recompute(repository.snapshot(), settings.settings.first())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            mutableState.update { it.copy(error = TodayError((failure as? PeriodValidationException)?.error)) }
        } finally {
            mutableState.update { it.copy(writing = false) }
        }
    }

    private fun recompute(data: BackupData, device: AppSettings) {
        mutableState.update { previous ->
            todayState(data, clock(), previous.month, situation?.invoke() ?: data.situation, device.askedEndFor,
                device.askedStartAfter).copy(writing = previous.writing,
                error = previous.error, endSaved = previous.endSaved, startedPeriodId = previous.startedPeriodId, ring = previous.ring,
                todayJump = previous.todayJump, endSavedShown = previous.endSavedShown, editing = previous.editing,
                endPick = previous.endPick, notice = previous.notice,
                cardFolded = previous.cardFolded, showTips = previous.showTips, yearView = previous.yearView,
                jumpMonth = previous.jumpMonth).let { next ->
                    val asked = next.question?.let { it to next.questionPeriodId }
                    if (asked != null && asked in answered) next.copy(question = null) else next
                }
        }
    }
}
