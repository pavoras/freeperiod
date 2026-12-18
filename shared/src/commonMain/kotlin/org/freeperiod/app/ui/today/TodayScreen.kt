package org.freeperiod.app.ui.today

import org.freeperiod.shared.format.rememberFormats
import org.freeperiod.shared.format.spokenDate
import org.freeperiod.shared.resources.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.painterResource
import org.freeperiod.shared.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import org.freeperiod.app.plusMonths
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.testTag
import org.freeperiod.engine.PeriodChange
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.components.FpCard
import org.freeperiod.app.ui.components.FpButton
import androidx.compose.ui.graphics.Color
import org.freeperiod.app.ui.components.MedicalDisclaimer
import org.freeperiod.app.ui.theme.LocalDaylight
import org.freeperiod.app.ui.theme.FpShapes
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import org.freeperiod.engine.PeriodError
import org.freeperiod.engine.PredictionState

/** Everything on Today beyond the basic buttons, in one bundle so the screen keeps a short signature. */
class TodayHandlers(
    /** Calendar edit mode on or off. */
    val onEditing: (Boolean) -> Unit = {},
    /** Edit mode: marks or unmarks a day. */
    val onToggleDay: (LocalDate) -> Unit = {},
    /** Hold and drag over days (the same day twice for a single held day). */
    val onMarkRange: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onUndoEdit: () -> Unit = {},
    /** The last day of the period from "Is your period over?". */
    val onPickEnd: (LocalDate) -> Unit = {},
    val onCancelEndPick: () -> Unit = {},
    val onFoldCard: (Boolean) -> Unit = {},
    val onAnswer: (HomeQuestion, Boolean) -> Unit = { _, _ -> },
    val onTipsSeen: () -> Unit = {},
    val onEndSavedShown: () -> Unit = {},
    val onYearView: (Boolean) -> Unit = {},
    val onOpenMonth: (YearMonth) -> Unit = {},
)

@Composable
fun TodayScreen(state: TodayUiState, onStartPeriod: () -> Unit, onConfirmEnd: (LocalDate) -> Unit,
    onDayClick: (LocalDate) -> Unit, onPausePredictions: () -> Unit, onMonthChange: (YearMonth) -> Unit,
    onDismissError: () -> Unit, modifier: Modifier = Modifier,
    onUndoEnd: ((PeriodEndReceipt) -> Unit)? = null, onRingChange: (Boolean) -> Unit = {}, onJumpToToday: () -> Unit = {},
    handlers: TodayHandlers = TodayHandlers()) {
    val t = LocalDaylight.current
    var disclaimer by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val formats = rememberFormats()
    val haptic = LocalHapticFeedback.current
    var seenStart by remember { mutableStateOf(state.startedPeriodId) }
    val receipt = state.endSaved
    val savedText = receipt?.let { stringResource(Res.string.period_end_saved, formats.spokenDate(it.after.end!!, state.today)) }
    val undoText = stringResource(Res.string.undo)
    val undo by rememberUpdatedState(onUndoEnd)
    val latest by rememberUpdatedState(state)
    LaunchedEffect(state.startedPeriodId) {
        if (state.startedPeriodId != null && state.startedPeriodId != seenStart) {
            seenStart = state.startedPeriodId
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    LaunchedEffect(receipt) {
        if (receipt == null) snackbar.currentSnackbarData?.let { if ((it.visuals as? TodaySnack)?.endSaved == true) it.dismiss() }
        // Once per saved end: not again each time Today opens.
        else if (!latest.endSavedShown) {
            handlers.onEndSavedShown()
            if (snackbar.showSnackbar(TodaySnack(requireNotNull(savedText), if (undo != null) undoText else null, endSaved = true))
                == SnackbarResult.ActionPerformed) undo?.invoke(receipt)
        }
    }
    // Outside edit mode a period edit (hold and drag, "Period started") gets a snackbar with Undo; in edit mode the bar shows it.
    val notice = state.notice
    val noticeText = notice?.let { stringResource(editNoticeText(it.change)) }
    LaunchedEffect(notice?.serial) {
        if (notice == null || latest.editing || noticeText == null) return@LaunchedEffect
        if (snackbar.showSnackbar(TodaySnack(noticeText, undoText.takeIf { notice.canUndo }, endSaved = false))
            == SnackbarResult.ActionPerformed) handlers.onUndoEdit()
    }
    // In edit mode a tap marks or unmarks the day; after "Is your period over?" it is the last day.
    val dayClick: (LocalDate) -> Unit = when {
        state.endPick != null -> handlers.onPickEnd
        state.editing -> handlers.onToggleDay
        else -> onDayClick
    }
    val markDay: (LocalDate) -> Unit = { day ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        handlers.onMarkRange(day, day)
    }
    Scaffold(modifier, containerColor = t.background, contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(Modifier.padding(12.dp), containerColor = t.accent.container, contentColor = t.accent.onContainer) {
                    Column {
                        Text(data.visuals.message)
                        val endSaved = (data.visuals as? TodaySnack)?.endSaved == true
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            if (data.visuals.actionLabel != null)
                                TextButton(onClick = data::performAction, enabled = !state.writing) { Text(undoText, color = t.accent.onContainer) }
                            if (endSaved) TextButton(onClick = {
                                data.dismiss()
                                latest.endSaved?.after?.end?.let(onDayClick)
                            }) { Text(stringResource(Res.string.edit_period_end), color = t.accent.onContainer) }
                            TextButton(onClick = data::dismiss) { Text(stringResource(Res.string.dismiss), color = t.accent.onContainer) }
                        }
                    }
                }
            }
        }) { padding ->
        // Calendar and cycle ring side by side: swipe, or tap the dots. The last view stays.
        val pager = rememberPagerState(if (state.ring) 1 else 0) { 2 }
        val scope = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().padding(padding).padding(bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                // The name never wraps.
                Row(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.wordmark_name), style = MaterialTheme.typography.headlineSmall, softWrap = false)
                    Text(stringResource(Res.string.wordmark_stop), Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.headlineSmall, color = t.accent.accent, softWrap = false)
                }
                // Month or whole year; only for the calendar.
                // A labelled switch, so it is clear what it does.
                // With very large text only the icon is left, so the name still fits next to the pencil.
                val iconOnly = LocalDensity.current.fontScale > 1.5f
                val yearLabel = stringResource(if (state.yearView) Res.string.view_month else Res.string.view_year)
                if (!state.loading && pager.currentPage == 0 && !state.editing) OutlinedButton(onClick = { handlers.onYearView(!state.yearView) },
                    Modifier.padding(start = 8.dp).heightIn(min = 44.dp).then(
                        if (iconOnly) Modifier.semantics { contentDescription = yearLabel } else Modifier),
                    border = BorderStroke(1.dp, t.line), contentPadding = PaddingValues(horizontal = if (iconOnly) 12.dp else 16.dp)) {
                    Icon(painterResource(if (state.yearView) Res.drawable.ic_fp_today else Res.drawable.ic_fp_year), null,
                        Modifier.size(22.dp), tint = t.muted)
                    if (!iconOnly) {
                        Spacer(Modifier.width(8.dp))
                        Text(yearLabel, style = MaterialTheme.typography.labelLarge, color = t.ink)
                    }
                } else Spacer(Modifier.width(12.dp))
            }
            if (state.loading) CircularProgressIndicator(Modifier.padding(24.dp))
            else {
                val ring by rememberUpdatedState(state.ring)
                val ringChange by rememberUpdatedState(onRingChange)
                LaunchedEffect(pager) {
                    snapshotFlow { pager.settledPage }.collect { page -> if ((page == 1) != ring) ringChange(page == 1) }
                }
                LaunchedEffect(state.ring) {
                    val target = if (state.ring) 1 else 0
                    if (pager.settledPage != target && !pager.isScrollInProgress) pager.scrollToPage(target)
                }
                // With large text the card starts folded, so the calendar stays in sight; it opens for this visit on request.
                val large = LocalDensity.current.fontScale >= 1.3f
                var openedLarge by rememberSaveable { mutableStateOf(false) }
                val folded = state.cardFolded || (large && !openedLarge)
                val onAnswer = handlers.onAnswer
                var year by rememberSaveable { mutableIntStateOf(state.month.year) }
                LaunchedEffect(state.editing) { if (state.editing && pager.currentPage != 0) pager.scrollToPage(0) }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }, userScrollEnabled = !state.editing) { page ->
                    // One screen: only the calendar scrolls and the legend always stays visible (see OneScreenColumn).
                    if (page == 0) OneScreenColumn(calendarMinHeight(), modifier = Modifier.fillMaxSize(), top = {
                        when {
                            // The year gets the whole room: no card at all.
                            state.yearView -> Unit
                            folded -> FoldedCard(state, onStartPeriod, onConfirmEnd, { onDayClick(state.today) }, onPausePredictions,
                                { openedLarge = true; handlers.onFoldCard(false) }, Modifier.padding(horizontal = 12.dp), onAnswer)
                            else -> TodayCard(state, onStartPeriod, onConfirmEnd, { onDayClick(state.today) }, onPausePredictions,
                                Modifier.padding(horizontal = 12.dp), onJumpToToday, onFold = { openedLarge = false; handlers.onFoldCard(true) },
                                onAnswer = onAnswer)
                        }
                    }, flex = {
                        if (state.yearView) YearCalendar(year, state.days, { year = it }, handlers.onOpenMonth,
                            Modifier.padding(horizontal = 12.dp))
                        else MonthCalendar(state.month, state.days, onMonthChange, dayClick, Modifier.padding(horizontal = 12.dp),
                            scheduledBreak = state.prediction is PredictionState.ScheduledBreak, jump = state.todayJump,
                            jumpMonth = state.jumpMonth, editing = state.editing,
                            onMarkRange = handlers.onMarkRange.takeIf { !state.editing && state.endPick == null && !state.writing })
                    }, bottom = {})
                    else CycleRingPage(state, onStartPeriod, onConfirmEnd, dayClick, onPausePredictions,
                        onShowToday = { scope.launch { pager.animateScrollToPage(0) }; onJumpToToday() }, onDayLongClick = markDay)
                }
                // The year view starts at the year of the month on screen.
                LaunchedEffect(state.yearView) { if (state.yearView) year = state.month.year }
                // Edit mode and the end pick take the place of the dots and the legend, so the card above stays put.
                if (state.editing || state.endPick != null) EditBar(state, handlers, Modifier.padding(horizontal = 12.dp))
                else ViewDots(pager.currentPage, Modifier.padding(vertical = 4.dp)) { page -> scope.launch { pager.animateScrollToPage(page) } }
                if (!state.editing && state.endPick == null) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = t.line)
                if (!state.editing && state.endPick == null) TodayLegend(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    scheduledBreak = state.prediction is PredictionState.ScheduledBreak,
                    higherChance = state.fertileWindow != null,
                    possible = state.prediction is PredictionState.Range,
                    onEstimateInfo = { disclaimer = true })
                // Thumb reach: the two period buttons sit at the bottom, under the calendar and its legend.
                if (state.endPick == null && !state.yearView) TodayActionBar(state, onStartPeriod, onConfirmEnd, handlers.onEditing,
                    Modifier.padding(horizontal = 12.dp))
            }
            state.error?.let { error ->
                val message = when (error.periodError) {
                    PeriodError.OVERLAP -> Res.string.error_period_overlap
                    PeriodError.END_BEFORE_START -> Res.string.error_period_end_before_start
                    PeriodError.START_IN_FUTURE -> Res.string.error_period_start_future
                    PeriodError.END_IN_FUTURE -> Res.string.error_period_end_future
                    null -> Res.string.error_storage
                }
                Text(stringResource(message), Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onDismissError, modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(Res.string.dismiss)) }
            }
        }
    }
    if (disclaimer) AlertDialog(onDismissRequest = { disclaimer = false }, containerColor = t.surface, textContentColor = t.ink,
        text = { MedicalDisclaimer(Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { disclaimer = false }) { Text(stringResource(Res.string.got_it)) } })
    if (state.showTips && !state.loading) TipsDialog(handlers.onTipsSeen)
}

/** A snackbar on Today: a saved end (with "Edit end") or a period edit. */
private class TodaySnack(override val message: String, override val actionLabel: String?, val endSaved: Boolean) : SnackbarVisuals {
    override val withDismissAction = true
    override val duration = SnackbarDuration.Long
}

private fun editNoticeText(change: PeriodChange?) = when (change) {
    null -> Res.string.edit_undone
    PeriodChange.FILLED -> Res.string.edit_filled
    PeriodChange.SHORTENED, PeriodChange.REMOVED -> Res.string.edit_unmarked
    else -> Res.string.edit_marked
}

/** Below the calendar in edit mode (or while the last day of a period is picked): what a tap does or did, Undo, and the way out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditBar(state: TodayUiState, handlers: TodayHandlers, modifier: Modifier) {
    val t = LocalDaylight.current
    val notice = state.notice
    FpCard(modifier.fillMaxWidth().testTag("edit-bar")) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Text(when {
                state.endPick != null -> stringResource(Res.string.pick_end_day)
                notice != null -> stringResource(editNoticeText(notice.change))
                else -> stringResource(Res.string.edit_hint)
            }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (state.endPick != null) TextButton(onClick = handlers.onCancelEndPick) {
                    Text(stringResource(Res.string.cancel), color = t.muted)
                } else {
                    TextButton(onClick = handlers.onUndoEdit, enabled = notice?.canUndo == true && !state.writing) {
                        Text(stringResource(Res.string.undo))
                    }
                }
            }
        }
    }
}

/**
 * The fixed bar at the bottom of Today: "Period started" (in a period "Period ended") and "Edit periods"
 * (in edit mode "Done"). Tapping today in the calendar opens the diary for today.
 */
@Composable
private fun TodayActionBar(state: TodayUiState, onStartPeriod: () -> Unit, onConfirmEnd: (LocalDate) -> Unit,
    onEditing: (Boolean) -> Unit, modifier: Modifier) {
    val t = LocalDaylight.current
    val fill = remember(t) { todayFillColors(t) }
    val style = MaterialTheme.typography.labelMedium
    val periodLabel = stringResource(if (state.ongoingPeriodId == null) Res.string.period_started else Res.string.period_ended)
    val editLabel = stringResource(if (state.editing) Res.string.edit_done else Res.string.edit_periods)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val pad = 12.dp
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 4.dp).testTag("action-bar")) {
        val gap = 8.dp
        val inner = (maxWidth - gap) / 2 - pad * 2 - 2.dp
        fun widest() = with(density) {
            maxOf(measurer.measure(periodLabel, style, softWrap = false).size.width,
                measurer.measure(editLabel, style, softWrap = false).size.width).toDp()
        }
        // The icons only while both labels still fit on one line next to them; long words (German, large text) wrap.
        val icons = widest() + 24.dp <= inner
        val content = PaddingValues(horizontal = pad, vertical = 8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            FpButton({ state.periodEndForToday?.let(onConfirmEnd) ?: onStartPeriod() }, Modifier.weight(1f),
                enabled = !state.writing && !state.editing, border = fill.edge?.let { BorderStroke(1.dp, it) },
                colors = ButtonDefaults.buttonColors(containerColor = fill.fill, contentColor = fill.onFill), contentPadding = content) {
                if (icons) {
                    Icon(painterResource(Res.drawable.ic_item_drop), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(periodLabel, style = style, maxLines = 2, textAlign = TextAlign.Center)
            }
            OutlinedButton({ onEditing(!state.editing) }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit-periods"),
                shape = FpShapes.button, enabled = !state.writing || state.editing,
                border = BorderStroke(1.dp, if (state.editing) t.accent.container else t.control),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (state.editing) t.accent.container else Color.Transparent,
                    contentColor = if (state.editing) t.accent.onContainer else t.ink), contentPadding = content) {
                if (icons) {
                    Icon(painterResource(if (state.editing) Res.drawable.ic_item_check else Res.drawable.ic_item_pencil), null,
                        Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(editLabel, style = style, maxLines = 2, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The cycle card folded up: only its buttons (and the question, if any), so the calendar gets the screen. */
@Composable
private fun FoldedCard(state: TodayUiState, onStartPeriod: () -> Unit, onConfirmEnd: (LocalDate) -> Unit, onLogToday: () -> Unit,
    onPausePredictions: () -> Unit, onUnfold: (() -> Unit)?, modifier: Modifier, onAnswer: (HomeQuestion, Boolean) -> Unit) {
    FpCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (onUnfold == null) 12.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.question?.let { QuestionLine(it) }
            TodayPrimaryActions(state, onStartPeriod, onConfirmEnd, onLogToday, onPausePredictions, onAnswer = onAnswer, main = false)
            onUnfold?.let { FoldHandle(folded = true, it) }
        }
    }
}

/** A chevron across the bottom of the card: up folds the card away, down brings it back. */
@Composable
fun FoldHandle(folded: Boolean, onClick: () -> Unit) {
    val t = LocalDaylight.current
    val label = stringResource(if (folded) Res.string.card_unfold else Res.string.card_fold)
    // The whole width is the tap target, so it is easy to hit without a tall row.
    Box(Modifier.fillMaxWidth().height(36.dp).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(if (folded) Res.drawable.ic_fp_down else Res.drawable.ic_fp_up), null, tint = t.muted)
    }
}

/** A few lines once, after setup: what is not obvious on first sight. */
@Composable
private fun TipsDialog(onDone: () -> Unit) {
    val t = LocalDaylight.current
    AlertDialog(onDismissRequest = onDone, containerColor = t.surface, textContentColor = t.ink,
        title = { Text(stringResource(Res.string.tips_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(Res.string.tips_swipe, Res.string.tips_long_press, Res.string.tips_fold, Res.string.tips_tabs, Res.string.tips_retap).forEach {
                    Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(Res.string.got_it)) } })
}

/** Two dots under the views: where you are, and a tap target for those who don't swipe. */
@Composable
private fun ViewDots(page: Int, modifier: Modifier = Modifier, onPage: (Int) -> Unit) {
    val t = LocalDaylight.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        listOf(Res.string.home_view_calendar, Res.string.home_view_ring).forEachIndexed { index, label ->
            val name = stringResource(label)
            Canvas(Modifier.size(width = 44.dp, height = 32.dp)
                .selectable(page == index, role = Role.Tab, onClick = { onPage(index) })
                .semantics { contentDescription = name }) {
                val width = if (page == index) 16.dp.toPx() else 6.dp.toPx()
                val height = 6.dp.toPx()
                drawRoundRect(if (page == index) t.accent.periodBorder else t.line, Offset(center.x - width / 2, center.y - height / 2),
                    Size(width, height), CornerRadius(height / 2))
            }
        }
    }
}
