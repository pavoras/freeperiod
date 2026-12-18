package org.freeperiod.app.ui.today

import org.freeperiod.shared.format.Formats
import org.freeperiod.shared.format.predictionRange
import org.freeperiod.shared.format.rememberFormats
import org.freeperiod.shared.format.spokenDate
import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import org.freeperiod.shared.stringResource
import org.jetbrains.compose.resources.painterResource
import org.freeperiod.shared.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.components.FpButton
import org.freeperiod.app.ui.components.FpCard
import org.freeperiod.app.ui.theme.DmSans
import org.freeperiod.app.ui.theme.LocalDaylight
import org.freeperiod.engine.*

@Composable
fun TodayCard(state: TodayUiState, onStartPeriod: () -> Unit, onConfirmEnd: (LocalDate) -> Unit,
    onLogToday: () -> Unit, onPausePredictions: () -> Unit, modifier: Modifier = Modifier, onJumpToToday: () -> Unit = {},
    onFold: (() -> Unit)? = null, onAnswer: ((HomeQuestion, Boolean) -> Unit)? = null) {
    val formats = rememberFormats()
    val prediction = state.prediction
    val t = LocalDaylight.current
    val large = LocalDensity.current.fontScale >= 1.3f
    val (label, number, packDay) = cycleHeadline(state)
    val stackTimeline = large || (number ?: 0) >= 100
    val numeral: @Composable () -> Unit = {
        if (number != null) Column(Modifier.clickable(onClickLabel = stringResource(Res.string.jump_to_today), onClick = onJumpToToday)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                Text(number.toString(), Modifier.alignByBaseline(), style = NUMERAL_STYLE())
                Text(stringResource(Res.string.wordmark_stop), Modifier.alignByBaseline().clearAndSetSemantics {},
                    style = NUMERAL_STYLE().copy(fontFamily = DmSans), color = t.accent.accent)
            }
        }
    }
    FpCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (onFold == null) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (number == null && prediction is PredictionState.NoData) EmptyCycleHeader(label)
            if (number != null) {
                if (stackTimeline) {
                    numeral()
                    state.timeline?.let { CycleTimelineView(it, Modifier.fillMaxWidth(), pack = packDay != null) }
                } else Row(Modifier.fillMaxWidth().heightIn(min = HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.widthIn(min = 84.dp)) { numeral() }
                    state.timeline?.let { CycleTimelineView(it, Modifier.weight(1f), pack = packDay != null) }
                }
            }
            // A predicted range is already on the timeline (and in the calendar), so the card shows no text for it.
            val rangeOnTimeline = prediction is PredictionState.Range && state.timeline != null
            val hints = todayHints(state)
            val question = state.question.takeIf { onAnswer != null }
            if (!rangeOnTimeline || hints.isNotEmpty() || question != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!rangeOnTimeline) Text(predictionText(prediction, state.today, formats), style = MaterialTheme.typography.bodyLarge)
                // The question sits under the message it follows from; "Pick a day" below answers it.
                question?.let { QuestionLine(it) }
                hints.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = t.muted) }
            }
            TodayPrimaryActions(state, onStartPeriod, onConfirmEnd, onLogToday, onPausePredictions, onAnswer = onAnswer, main = false)
            onFold?.let { Box(Modifier.offset(y = (-8).dp)) { FoldHandle(folded = false, it) } }
        }
    }
}

/** The big number on Today: smaller than a display headline, so more of the calendar fits. */
@Composable
private fun NUMERAL_STYLE() = MaterialTheme.typography.displaySmall

/** Fixed header height (number and timeline), so the card keeps its size while period days change. */
private val HEADER_HEIGHT = 72.dp

/** The big number on Today (pack day, period day or cycle day) with its label; no number in menopause. */
data class CycleHeadline(val label: String, val number: Int?, val packDay: Int?)

@Composable
fun cycleHeadline(state: TodayUiState): CycleHeadline {
    val prediction = state.prediction
    val packDay = when (prediction) {
        is PredictionState.ScheduledBreak -> prediction.packDay
        is PredictionState.ContinuousPill -> prediction.packDay
        else -> null
    }
    val number = if (prediction is PredictionState.Menopause) null else packDay ?: state.periodDay ?: state.cycleDay
    val label = when {
        packDay != null -> stringResource(Res.string.pack_day_label, packDay)
        state.periodDay != null -> stringResource(Res.string.period_day_label, state.periodDay)
        else -> stringResource(Res.string.cycle_day_label)
    }
    return CycleHeadline(label, number, packDay)
}

fun todayHints(state: TodayUiState): List<StringResource> = listOfNotNull(
    Res.string.today_welcome_hint.takeIf { state.prediction is PredictionState.NoData },
    Res.string.today_perimenopause.takeIf { state.situation.phase == LifePhase.PERIMENOPAUSE },
    Res.string.today_irregular_method.takeIf { state.situation.method == Method.PILL_PROGESTIN && state.prediction is PredictionState.Range })

/** Asked when the period goes on, or stays away, clearly longer than usual. */
@Composable
fun QuestionLine(question: HomeQuestion) {
    Text(stringResource(if (question == HomeQuestion.PERIOD_OVER) Res.string.question_period_over else Res.string.question_period_started),
        style = MaterialTheme.typography.bodyLarge)
}

/**
 * Period started/ended and Log today (with [main]; on Today these sit in the bottom action bar instead), "Pick a day"
 * for an open question, plus pausing predictions after a missed range: the same on card and ring.
 * With an open question (and [onAnswer]) the first button picks the day in the calendar instead; a missing start
 * can also be put off with Not yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayPrimaryActions(state: TodayUiState, onStartPeriod: () -> Unit, onConfirmEnd: (LocalDate) -> Unit,
    onLogToday: () -> Unit, onPausePredictions: () -> Unit, stacked: Boolean = false,
    onAnswer: ((HomeQuestion, Boolean) -> Unit)? = null, main: Boolean = true) {
    val question = state.question.takeIf { onAnswer != null }
    // Nothing left to show: no empty row (and no gap) in the card.
    if (!main && question == null && state.prediction !is PredictionState.RangePassed) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Without the main buttons (they sit in the action bar at the bottom) only an open question keeps "Pick a day" here.
        if (!main && question != null) TodayActions(stringResource(Res.string.pick_day), null, !state.writing,
            { onAnswer?.invoke(question, true) }, {}, stacked)
        if (main) TodayActions(stringResource(when {
            question != null -> Res.string.pick_day
            state.ongoingPeriodId == null -> Res.string.period_started
            else -> Res.string.period_ended
        }), stringResource(Res.string.log_today), !state.writing, {
            if (question != null) onAnswer?.invoke(question, true)
            else state.periodEndForToday?.let(onConfirmEnd) ?: onStartPeriod()
        }, onLogToday, stacked)
        val notYet = question == HomeQuestion.PERIOD_STARTED
        val pause = state.prediction is PredictionState.RangePassed
        // Slim padding, so both fit in one row (also in German).
        val pad = PaddingValues(horizontal = 8.dp)
        if (notYet || pause) FlowRow(Modifier.offset(x = (-8).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (notYet) TextButton(onClick = { onAnswer?.invoke(HomeQuestion.PERIOD_STARTED, false) }, enabled = !state.writing,
                contentPadding = pad) {
                Text(stringResource(Res.string.question_not_yet))
            }
            if (pause) TextButton(onClick = onPausePredictions, enabled = !state.writing, contentPadding = pad) {
                Text(stringResource(Res.string.pause_predictions))
            }
        }
    }
}

@Composable
private fun TodayActions(primaryLabel: String, secondaryLabel: String?, enabled: Boolean,
    onPrimary: () -> Unit, onSecondary: () -> Unit, stacked: Boolean = false) {
    val tokens = LocalDaylight.current
    val colors = remember(tokens) { todayFillColors(tokens) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // One step below the usual button text, so the card stays small; the touch height stays 48 dp.
    val style = MaterialTheme.typography.labelMedium
    val primaryTextWidth = measurer.measure(AnnotatedString(primaryLabel), style, softWrap = false).size.width
    val secondaryTextWidth = measurer.measure(AnnotatedString(secondaryLabel ?: ""), style, softWrap = false).size.width
    // Slim side padding, so both buttons fit side by side in a row also in German.
    val primaryContent = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    val primaryPadding = 24.dp
    val secondaryPadding = PaddingValues(horizontal = 4.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val secondaryWidth = maxOf(48.dp, with(density) { secondaryTextWidth.toDp() } + 8.dp)
        val fitsSideBySide = with(density) { primaryTextWidth.toDp() } + primaryPadding + 4.dp + secondaryWidth <= maxWidth
        val primary: @Composable (Modifier) -> Unit = { modifier ->
            FpButton(onPrimary, modifier, enabled, border = null,
                colors = ButtonDefaults.buttonColors(containerColor = colors.fill, contentColor = colors.onFill), contentPadding = primaryContent) {
                Text(primaryLabel, Modifier.fillMaxWidth(), style = style, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
            }
        }
        val secondary: @Composable (Modifier) -> Unit = { modifier ->
            if (secondaryLabel != null) TextButton(onSecondary, modifier.heightIn(min = 48.dp), contentPadding = secondaryPadding) {
                Text(secondaryLabel, Modifier.fillMaxWidth(), style = style, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
            }
        }
        if (secondaryLabel == null) primary(Modifier.fillMaxWidth())
        else if (fitsSideBySide && !stacked) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            primary(Modifier.weight(1f))
            secondary(Modifier.width(secondaryWidth))
        } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            primary(Modifier.fillMaxWidth())
            secondary(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun predictionText(prediction: PredictionState, today: LocalDate, formats: Formats): String = when (prediction) {
    PredictionState.NoData -> stringResource(Res.string.today_welcome)
    is PredictionState.NeedMoreData -> stringResource(Res.string.today_need_more)
    is PredictionState.Range -> stringResource(Res.string.today_range, formats.predictionRange(prediction.earliest, prediction.latest, today))
    is PredictionState.Varies -> stringResource(Res.string.today_varies, prediction.minLength, prediction.maxLength)
    is PredictionState.RangePassed -> pluralStringResource(Res.plurals.today_range_passed, prediction.daysPassed, prediction.daysPassed)
    PredictionState.Paused -> stringResource(Res.string.today_paused)
    is PredictionState.ScheduledBreak -> stringResource(Res.string.today_scheduled_break, formats.predictionRange(prediction.range.start, prediction.range.endInclusive, today))
    is PredictionState.ContinuousPill -> stringResource(Res.string.today_continuous_pill)
    PredictionState.NeedsPillRhythm -> stringResource(Res.string.today_needs_pill_rhythm)
    is PredictionState.Menopause -> prediction.fullMonthsSinceLastEnd?.let { pluralStringResource(Res.plurals.today_menopause_months, it, it) }
        ?: prediction.lastEnd?.let { stringResource(Res.string.today_last_period_end, formats.spokenDate(it, today)) }
        ?: stringResource(Res.string.today_menopause_no_period)
}

/** Same shape as the cycle header before the first period, so the calendar does not jump after the first entry. */
@Composable
private fun EmptyCycleHeader(label: String) {
    val t = LocalDaylight.current
    Row(Modifier.fillMaxWidth().heightIn(min = HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.widthIn(min = 84.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                Text(stringResource(Res.string.wordmark_stop), Modifier.alignByBaseline().clearAndSetSemantics {},
                    style = NUMERAL_STYLE().copy(fontFamily = DmSans), color = t.accent.accent)
            }
        }
        Canvas(Modifier.weight(1f).height(16.dp).clearAndSetSemantics {}) {
            val y = size.height / 2
            drawLine(t.line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width - 8.dp.toPx(), y),
                strokeWidth = 2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
            drawCircle(t.line, radius = 6.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width - 6.dp.toPx(), y),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}
