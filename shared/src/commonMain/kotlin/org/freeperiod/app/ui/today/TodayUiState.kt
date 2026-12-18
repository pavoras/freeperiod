package org.freeperiod.app.ui.today

import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth

import kotlin.math.roundToInt
import org.freeperiod.app.toIntExact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.freeperiod.app.data.AppSettings
import org.freeperiod.app.data.PeriodValidationException
import org.freeperiod.app.currentDate
import org.freeperiod.app.daysBetween
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

data class DayMarks(val period: Boolean, val predicted: Boolean, val logged: Boolean, val today: Boolean,
    val higherChance: Boolean = false, val possible: Boolean = false,
    /** The single most likely day of the higher-chance days: its tick is drawn bolder (never named or explained). */
    val peak: Boolean = false)

/**
 * What the last period edit did, for the line with Undo: [change] null means a step was undone.
 * [serial] tells repeated notices apart.
 */
data class EditNotice(val serial: Int, val change: PeriodChange?, val canUndo: Boolean)

/** A question on Today when the period goes on, or stays away, longer than usual. */
enum class HomeQuestion { PERIOD_OVER, PERIOD_STARTED }

data class TodayUiState(
    val today: LocalDate,
    val month: YearMonth = today.yearMonth,
    val prediction: PredictionState = PredictionState.NoData,
    val cycleDay: Int? = null,
    val periodEndForToday: LocalDate? = null,
    val periodDay: Int? = null,
    val timeline: CycleTimeline? = null,
    val situation: Situation = Situation(),
    val fertileWindow: ClosedRange<LocalDate>? = null,
    val endSaved: PeriodEndReceipt? = null,
    val startedPeriodId: Long? = null,
    val ongoingPeriodId: Long? = null,
    val days: Map<LocalDate, DayMarks> = emptyMap(),
    val loading: Boolean = true,
    val writing: Boolean = false,
    val error: TodayError? = null,
    /** Shows the cycle ring rather than the calendar. */
    val ring: Boolean = false,
    /** Counts requests to scroll the calendar back to today (tap on the big number or on the Today tab). */
    val todayJump: Int = 0,
    /** The saved-end snackbar for [endSaved] was already shown (not again when Today opens anew). */
    val endSavedShown: Boolean = false,
    /** Calendar edit mode: each tap marks or unmarks one day instead of opening it. */
    val editing: Boolean = false,
    /** "Is your period over?" answered yes: the next tap in the calendar is the last day of this period. */
    val endPick: Long? = null,
    val notice: EditNotice? = null,
    /** The cycle card is folded up to its buttons. */
    val cardFolded: Boolean = false,
    val question: HomeQuestion? = null,
    /** The period the question is about: the ongoing one, or the last one before the missing start. */
    val questionPeriodId: Long? = null,
    /** Show the short tour once. */
    val showTips: Boolean = false,
    /** The calendar shows the whole year instead of scrolling months. */
    val yearView: Boolean = false,
    /** Where the next calendar jump goes: this month, or today when null. */
    val jumpMonth: YearMonth? = null,
)

data class PeriodEndReceipt(val before: Period, val after: Period)

data class TodayError(val periodError: PeriodError? = null)

/** The card, timeline and calendar share one snapshot and one injected calendar date. */
fun todayState(data: BackupData, today: LocalDate, month: YearMonth = today.yearMonth,
    situation: Situation = data.situation, askedEndFor: Long? = null, askedStartAfter: Long? = null): TodayUiState {
    val periods = data.periods.filter { it.start <= today }.sortedBy { it.start }
    val prediction = predict(periods, PredictionSettings(data.settings.typicalCycleLength, data.settings.predictionsPaused), situation, today)
    val chances = periodChances(prediction)
    val breakDays = (prediction as? PredictionState.ScheduledBreak)?.range
    val window = fertileWindow(prediction, situation)
    val peak = peakDay(prediction, situation)
    val long = PeriodRules.periodUnusuallyLong(periods, today)?.takeIf { it.id != askedEndFor }
    // Only while the next period is predicted from history: not with the pill, in menopause or with predictions paused.
    val far = PeriodRules.startUnusuallyFar(periods, today)?.takeIf {
        it.id != askedStartAfter && (prediction is PredictionState.Range || prediction is PredictionState.RangePassed ||
            prediction is PredictionState.Varies)
    }
    val logged = data.dayLogs.filterNot { it.isEmpty() }.map { it.date }.toSet()
    val ongoing = periods.lastOrNull { it.end == null }
    val lengths = PeriodRules.cycles(periods).filter { it.eligible }.takeLast(6).map { it.length }
    val fallback = data.settings.typicalCycleLength ?: lengths.takeIf { it.isNotEmpty() }?.let { Stats.median(it).roundToInt() } ?: 28
    return TodayUiState(today = today, month = month, prediction = prediction,
        cycleDay = PeriodRules.cycleDay(periods, today),
        periodEndForToday = ongoing?.let { periodEndForTapToday(it, today) },
        periodDay = ongoing?.let { (daysBetween(it.start, today) + 1).toIntExact() },
        ongoingPeriodId = ongoing?.id,
        timeline = cycleTimeline(periods, prediction, situation.pill, fallback, today), situation = situation,
        fertileWindow = window,
        question = if (long != null) HomeQuestion.PERIOD_OVER else if (far != null) HomeQuestion.PERIOD_STARTED else null,
        questionPeriodId = (long ?: far)?.id,
        days = calendarMonths(today.yearMonth).flatMap { shown -> (1..shown.lengthOfMonth()).map { shown.atDay(it) } }.associate { date ->
            date to DayMarks(PeriodRules.periodOn(periods, date, today) != null,
                breakDays?.contains(date) == true || chances[date] == PeriodChance.LIKELY, date in logged, date == today,
                window?.contains(date) == true, chances[date] == PeriodChance.POSSIBLE, date == peak)
        }, loading = false)
}
