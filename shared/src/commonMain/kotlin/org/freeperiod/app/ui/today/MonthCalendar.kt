package org.freeperiod.app.ui.today

import org.freeperiod.shared.resources.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import org.freeperiod.shared.stringResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import org.freeperiod.app.plusMonths
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import org.freeperiod.app.ui.theme.LocalDaylight
import org.freeperiod.shared.format.Formats
import org.freeperiod.shared.format.WeekdayStyle
import org.freeperiod.shared.format.monthYear
import org.freeperiod.shared.format.plusDays
import org.freeperiod.shared.format.rememberFormats

/** Months the Today calendar can scroll through: two years back, one year ahead. */
fun calendarMonths(current: YearMonth): List<YearMonth> = (-24L..12L).map { current.plusMonths(it) }

/** One scrollable row: a month title or one week of that month (days of other months stay empty). */
private sealed interface CalendarRow {
    val month: YearMonth
    data class Title(override val month: YearMonth) : CalendarRow
    data class Week(override val month: YearMonth, val index: Int) : CalendarRow
}

private fun calendarRows(months: List<YearMonth>, formats: Formats): List<CalendarRow> = months.flatMap { month ->
    val offset = (month.atDay(1).dayOfWeek.isoDayNumber - formats.firstDayOfWeek.isoDayNumber + 7) % 7
    listOf(CalendarRow.Title(month)) + (0 until (offset + month.lengthOfMonth() + 6) / 7).map { CalendarRow.Week(month, it) }
}

/**
 * Free vertical scrolling through months ("scroll instead of click, no snapping to whole
 * months"). A fling settles so that a row (week or month title) sits at the top edge. Opens on [month].
 */
/** Weekday header, a month title and three week rows: below this the Today screen scrolls instead. */
@Composable
fun calendarMinHeight(): Dp {
    val density = LocalDensity.current
    val cell = maxOf(48.dp, 40.dp * density.fontScale)
    val titleHeight = with(density) { maxOf(48.dp, MaterialTheme.typography.titleLarge.lineHeight.toDp() + 16.dp) }
    return 12.dp + cell + titleHeight + cell * 3
}

@Composable
fun MonthCalendar(
    month: YearMonth,
    days: Map<LocalDate, DayMarks>,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    formats: Formats = rememberFormats(),
    scheduledBreak: Boolean = false,
    /** Changes when the calendar should scroll back to today, or to [jumpMonth]. */
    jump: Int = 0,
    jumpMonth: YearMonth? = null,
    /** Edit mode: a tap marks or unmarks the day (the labels for screen readers say so). */
    editing: Boolean = false,
    /** Hold a past day or today and drag: the days from the first to the last one held become period days. */
    onMarkRange: ((LocalDate, LocalDate) -> Unit)? = null,
) {
    val t = LocalDaylight.current
    // Future days have nothing to log yet, so they don't open.
    val today = days.entries.firstOrNull { it.value.today }?.key
    val anchor = remember { month }
    val first = days.keys.minOrNull()
    val last = days.keys.maxOrNull()
    val months = remember(first, last) {
        if (first == null || last == null) calendarMonths(anchor)
        else generateSequence(first.yearMonth) { it.plusMonths(1) }.takeWhile { it <= last.yearMonth }.toList()
    }
    val rows = remember(months, formats) { calendarRows(months, formats) }
    val titleIndex = { shown: YearMonth -> rows.indexOfFirst { it is CalendarRow.Title && it.month == shown } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = titleIndex(anchor).coerceAtLeast(0))
    val latestChange by rememberUpdatedState(onMonthChange)
    LaunchedEffect(list, rows) {
        snapshotFlow { rows.getOrNull(list.firstVisibleItemIndex)?.month }.distinctUntilChanged().collect { it?.let(latestChange) }
    }
    val scope = rememberCoroutineScope()
    var handledJump by rememberSaveable { mutableIntStateOf(jump) }
    LaunchedEffect(jump) {
        if (jump == handledJump) return@LaunchedEffect
        handledJump = jump
        jumpMonth?.let { list.animateScrollToItem(titleIndex(it).coerceAtLeast(0)); return@LaunchedEffect }
        val now = today ?: return@LaunchedEffect
        val month = now.yearMonth
        val week = rows.indexOfFirst { it is CalendarRow.Week && it.month == month &&
            now.dayOfMonth in weekDays(month, it.index, formats) }
        // The month title stays in view unless today is far down; then two weeks before today.
        list.animateScrollToItem(maxOf(titleIndex(month), week - 2).coerceAtLeast(0))
    }
    val previous = stringResource(Res.string.previous_month)
    val next = stringResource(Res.string.next_month)
    val density = LocalDensity.current
    val cell = maxOf(48.dp, 40.dp * density.fontScale)
    val titleHeight = with(density) { maxOf(48.dp, MaterialTheme.typography.titleLarge.lineHeight.toDp() + 16.dp) }
    val firstDay = formats.firstDayOfWeek
    // Days under a hold-and-drag, shown filled until it is released.
    var dragFrom by remember { mutableStateOf<LocalDate?>(null) }
    var dragTo by remember { mutableStateOf<LocalDate?>(null) }
    val haptic = LocalHapticFeedback.current
    val markRange by rememberUpdatedState(onMarkRange)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drag = if (onMarkRange == null) Modifier else Modifier.pointerInput(rows, today, rtl) {
        /** The day under [position] in the list, or null for titles and empty cells. */
        fun dateAt(position: Offset): LocalDate? {
            val item = list.layoutInfo.visibleItemsInfo.firstOrNull { position.y.toInt() in it.offset until it.offset + it.size }
            val row = rows.getOrNull(item?.index ?: return null) as? CalendarRow.Week ?: return null
            val column = (position.x / (size.width / 7f)).toInt().coerceIn(0, 6)
            val shown = if (rtl) 6 - column else column
            return weekDays(row.month, row.index, formats).first.plus(shown).takeIf { it in 1..row.month.lengthOfMonth() }
                ?.let { row.month.atDay(it) }
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val start = dateAt(held.position)?.takeIf { today == null || it <= today } ?: return@awaitEachGesture
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            dragFrom = start
            dragTo = start
            // From here on the drag is ours: no scrolling, and no tap on the day under the finger.
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == held.id }
                event.changes.forEach { it.consume() }
                if (change == null || !change.pressed) break
                dateAt(change.position)?.let { dragTo = if (today != null && it > today) today else it }
            }
            val last = dragTo ?: start
            dragFrom = null
            dragTo = null
            markRange?.invoke(start, last)
        }
    }
    val dragged = dragFrom?.let { from -> dragTo?.let { to -> minOf(from, to)..maxOf(from, to) } }
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val day = firstDay.plusDays(index)
                Text(formats.weekday(day, WeekdayStyle.SHORT),
                    Modifier.weight(1f).padding(vertical = 4.dp).clearAndSetSemantics {
                        contentDescription = formats.weekday(day, WeekdayStyle.FULL)
                    }, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = t.muted)
            }
        }
        HorizontalDivider(color = t.line)
        LazyColumn(Modifier.fillMaxWidth().weight(1f).then(drag).semantics {
            customActions = listOf(
                CustomAccessibilityAction(previous) {
                    val shown = rows.getOrNull(list.firstVisibleItemIndex)?.month ?: anchor
                    scope.launch { list.animateScrollToItem(titleIndex(shown.minusMonths(1)).coerceAtLeast(0)) }; true
                },
                CustomAccessibilityAction(next) {
                    val shown = rows.getOrNull(list.firstVisibleItemIndex)?.month ?: anchor
                    scope.launch { titleIndex(shown.plusMonths(1)).takeIf { it >= 0 }?.let { list.animateScrollToItem(it) } }; true
                })
        }, state = list, flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start)) {
            items(rows.size, key = { rows[it].toString() }) { index ->
                when (val row = rows[index]) {
                    is CalendarRow.Title -> Text(formats.monthYear(row.month.atDay(1)),
                        Modifier.fillMaxWidth().height(titleHeight).wrapContentHeight(Alignment.Bottom)
                            .padding(start = 8.dp, bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    is CalendarRow.Week -> WeekRow(row, days, formats, scheduledBreak, onDayClick, cell, today, editing, dragged)
                }
            }
        }
    }
}

/** Days of [month] in its week row [index]. */
private fun weekDays(month: YearMonth, index: Int, formats: Formats): IntRange {
    val offset = (month.atDay(1).dayOfWeek.isoDayNumber - formats.firstDayOfWeek.isoDayNumber + 7) % 7
    return (index * 7 - offset + 1)..(index * 7 - offset + 7)
}

@Composable
private fun WeekRow(row: CalendarRow.Week, days: Map<LocalDate, DayMarks>, formats: Formats, scheduledBreak: Boolean,
    onDayClick: (LocalDate) -> Unit, cell: androidx.compose.ui.unit.Dp, today: LocalDate?,
    editing: Boolean, dragged: ClosedRange<LocalDate>?) {
    val month = row.month
    val offset = (month.atDay(1).dayOfWeek.isoDayNumber - formats.firstDayOfWeek.isoDayNumber + 7) % 7
    Row(Modifier.fillMaxWidth()) {
        repeat(7) { column ->
            val number = row.index * 7 + column - offset + 1
            if (number in 1..month.lengthOfMonth()) {
                val date = month.atDay(number)
                val marks = days[date] ?: DayMarks(false, false, false, false)
                val open = today == null || date <= today
                CalendarDay(date, if (dragged?.contains(date) == true) marks.copy(period = true) else marks, formats,
                    { onDayClick(date) }.takeIf { open }, editing, Modifier.weight(1f), scheduledBreak)
            } else Spacer(Modifier.weight(1f).height(cell))
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, marks: DayMarks, formats: Formats, onClick: (() -> Unit)?, editing: Boolean,
    modifier: Modifier, scheduledBreak: Boolean) {
    val t = LocalDaylight.current
    val colors = remember(t) { todayFillColors(t) }
    val fill by animateColorAsState(if (marks.period) colors.fill else t.background, tween(160), label = "periodFill")
    val numberColor by animateColorAsState(if (marks.period) colors.onFill else t.ink, tween(160), label = "dayText")
    val cellHeight = maxOf(48.dp, 40.dp * LocalDensity.current.fontScale)
    val radius = maxOf(16.dp, 12.dp * LocalDensity.current.fontScale)
    val description = buildList {
        add(formats.pattern(date, "d MMMM yyyy"))
        if (marks.period) add(stringResource(Res.string.calendar_period))
        if (marks.predicted) add(stringResource(if (scheduledBreak) Res.string.calendar_scheduled_break else Res.string.calendar_predicted))
        if (marks.possible) add(stringResource(Res.string.calendar_possible))
        if (marks.higherChance) add(stringResource(Res.string.calendar_pregnancy_chance))
        if (marks.logged) add(stringResource(Res.string.calendar_logged))
        if (marks.today) add(stringResource(Res.string.calendar_today))
    }.joinToString(", ")
    val label = stringResource(when {
        !editing -> Res.string.open_day
        marks.period -> Res.string.unmark_period_day
        else -> Res.string.mark_period_day
    })
    val clicks = if (onClick == null) Modifier else Modifier.clickable(onClickLabel = label, onClick = onClick)
    Box(modifier.height(cellHeight).then(clicks)
        .semantics(mergeDescendants = true) { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2 - 2.dp.toPx())
            val r = radius.toPx()
            drawCircle(fill, r, center)
            if (marks.period) colors.edge?.let { drawCircle(it, r, center, style = Stroke(1.dp.toPx())) }
            if (marks.predicted) drawCircle(t.predicted, r + if (marks.period) 3.dp.toPx() else 0f, center,
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
            // 30-60 % chance of a period day: same ring, fainter and sparser.
            if (marks.possible) drawCircle(t.predicted.copy(alpha = 0.55f), r, center,
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 4.dp.toPx()))))
            if (marks.today) {
                drawCircle(t.accent.todayRing, r + 2.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            }
            if (marks.higherChance) {
                val y = center.y + r - 4.dp.toPx()
                // The most likely of these days gets a longer, bolder tick.
                val half = if (marks.peak) 5.dp.toPx() else 3.dp.toPx()
                drawLine(if (marks.period) colors.onFill else if (marks.peak) t.ink else t.muted,
                    Offset(center.x - half, y), Offset(center.x + half, y),
                    strokeWidth = if (marks.peak) 3.5.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round)
            }
            if (marks.logged) drawCircle(t.ink, 2.dp.toPx(), Offset(center.x, size.height - 3.dp.toPx()))
        }
        Text(date.dayOfMonth.toString(), modifier = Modifier.offset(y = (-2).dp).clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (marks.today) FontWeight.Medium else FontWeight.Normal, color = numberColor)
    }
}
