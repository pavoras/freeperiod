package org.freeperiod.app.ui.day

import org.freeperiod.shared.format.rememberFormats
import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import org.freeperiod.shared.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.painterResource
import org.freeperiod.shared.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.app.toEpochDay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import org.freeperiod.engine.*

data class DayEntryActions(
    val flow: (FlowLevel?) -> Unit = {},
    val mood: (Mood?) -> Unit = {},
    val pain: (Pain?) -> Unit = {},
    val sex: (Sex?) -> Unit = {},
    val discharge: (Discharge?) -> Unit = {},
    val note: (String) -> Unit = {},
    val symptom: (Symptom) -> Unit = {},
    val tag: (Long) -> Unit = {},
    val addTag: (String) -> Unit = {},
    val renameTag: (Long, String) -> Unit = { _, _ -> },
    val archiveTag: (Long) -> Unit = {},
    /** The "Period on this day" switch. */
    val periodDay: (Boolean) -> Unit = {},
    /** The end picked for a new period that still goes on. */
    val periodEnd: (LocalDate) -> Unit = {},
    val undoPeriod: () -> Unit = {},
    val clear: () -> Unit = {},
    val undo: (DayLog) -> Unit = {},
    val ovulationTest: (OvulationTest?) -> Unit = {},
    /** How many times an item was logged (0 removes it). */
    val count: (Long, Int) -> Unit = { _, _ -> },
    /** New own item for a built-in field or an own category, logged once on this day: field, category id, name, icon, category name. */
    val addItem: (String?, Long?, String, String, String) -> Unit = { _, _, _, _, _ -> },
    /** Pick-one scale without own items (appetite, sex drive): field and item name, null clears it. */
    val level: (String, String?) -> Unit = { _, _ -> },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayEntrySheet(
    state: DayEntryUiState,
    actions: DayEntryActions,
    onDateChange: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    events: Flow<DayEntryEvent> = emptyFlow(),
    /** Opens Customize day entry; null hides the link (previews). */
    onCustomize: (() -> Unit)? = null,
    /** False when a caller hosts the sheet itself (to slide days in sideways inside one sheet). */
    inSheet: Boolean = true,
) {
    val formats = rememberFormats()
    val dateText = formats.skeleton(state.date, "EEEMMMd")
    var sexOpen by rememberSaveable(state.date.toEpochDay()) { mutableStateOf(false) }
    var dischargeOpen by rememberSaveable(state.date.toEpochDay()) { mutableStateOf(false) }
    var tagsOpen by rememberSaveable(state.date.toEpochDay()) { mutableStateOf(false) }
    var noteOpen by rememberSaveable(state.date.toEpochDay()) { mutableStateOf(false) }
    var focusNote by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val noteFocus = remember { FocusRequester() }
    var customOpen by rememberSaveable(state.date.toEpochDay()) { mutableStateOf("") }
    var moreSymptoms by rememberSaveable(state.date.toEpochDay()) { mutableStateOf(false) }
    val tones = LocalDaylight.current
    val editable = !state.readOnly && !state.loading
    var askEnd by remember(state.date) { mutableStateOf<DayEntryEvent.AskPeriodEnd?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val clearedMessage = stringResource(Res.string.day_cleared)
    val undoLabel = stringResource(Res.string.undo)
    val suggestionMessage = stringResource(Res.string.mark_period_start)
    val startLabel = stringResource(Res.string.mark_start)
    var note by remember(state.date) { mutableStateOf(state.log.note.orEmpty()) }
    var noteDirty by remember(state.date) { mutableStateOf(false) }
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(state.log.note) {
        if (!noteDirty) note = state.log.note.orEmpty()
        else if (note == state.log.note.orEmpty()) noteDirty = false
    }
    val periodTexts = mapOf(null to stringResource(Res.string.edit_undone), PeriodChange.FILLED to stringResource(Res.string.edit_filled),
        PeriodChange.SHORTENED to stringResource(Res.string.edit_unmarked), PeriodChange.REMOVED to stringResource(Res.string.edit_unmarked))
    val markedText = stringResource(Res.string.edit_marked)
    val endSavedText = stringResource(Res.string.period_end_set)
    var endJustSet by remember { mutableStateOf(false) }
    fun requestStart() {
        if (!latestState.readOnly && !latestState.loading) actions.periodDay(true)
    }
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is DayEntryEvent.Cleared -> {
                    if (snackbar.showSnackbar(clearedMessage, undoLabel, withDismissAction = true) == SnackbarResult.ActionPerformed) {
                        note = event.previous.note.orEmpty()
                        noteDirty = true
                        actions.undo(event.previous)
                    }
                }
                DayEntryEvent.SuggestPeriodStart -> {
                    if (snackbar.showSnackbar(suggestionMessage, startLabel, withDismissAction = true) == SnackbarResult.ActionPerformed) requestStart()
                }
                is DayEntryEvent.AskPeriodEnd -> askEnd = event
                // Every period change can be taken back; after a fill-in, the first Undo removes only the filled days.
                is DayEntryEvent.PeriodChanged -> {
                    val message = if (endJustSet && event.change == PeriodChange.SHORTENED) endSavedText
                        else periodTexts[event.change] ?: markedText
                    endJustSet = false
                    if (snackbar.showSnackbar(message, undoLabel.takeIf { event.canUndo }, withDismissAction = true,
                            duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) actions.undoPeriod()
                }
            }
        }
    }
    val body: @Composable () -> Unit = {
        Scaffold(containerColor = tones.surface, snackbarHost = { SnackbarHost(snackbar) }, modifier = Modifier.fillMaxHeight()) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(), state = list,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.day_entry), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = tones.muted)
                        // Where the categories come from, one tap away from where they are used.
                        if (onCustomize != null) TextButton(onClick = onCustomize, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(painterResource(Res.drawable.ic_fp_settings), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.customize_categories), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(dateText, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                        IconButton(onClick = { onDateChange(state.date.minus(1, DAY)) }) {
                            Icon(painterResource(Res.drawable.ic_fp_previous), stringResource(Res.string.previous_day))
                        }
                        IconButton(onClick = { onDateChange(state.date.plus(1, DAY)) }, enabled = state.date < state.today) {
                            Icon(painterResource(Res.drawable.ic_fp_next), stringResource(Res.string.next_day))
                        }
                        IconButton(onClick = LocalSheetClose.current ?: onDismiss) {
                            Icon(painterResource(Res.drawable.ic_fp_close), stringResource(Res.string.close))
                        }
                    }
                    WeekStrip(state.date, state.today, state.entryDays, state.periodDays, onDateChange)
                    if (state.readOnly) Text(stringResource(Res.string.day_read_only), style = MaterialTheme.typography.bodyMedium)
                    else Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.ic_item_check), null, Modifier.size(14.dp), tint = tones.muted)
                        Text(stringResource(Res.string.day_saved_automatically), style = MaterialTheme.typography.labelSmall, color = tones.muted)
                    }
                }
                if (state.loading) item { CircularProgressIndicator() }
                state.error?.let { error ->
                    item { Text(stringResource(errorLabel(error)), color = MaterialTheme.colorScheme.error) }
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    PeriodBlock(state.periodDay, editable, actions.periodDay)
                    Spacer(Modifier.height(8.dp))
                }
                entryCategories(state).forEach { category ->
                    item(key = category.key) {
                        when (category.key) {
                            "mood", "flow", "pain" -> EntryChoices(category, state, actions, editable)
                            "symptoms" -> {
                                EntryChoices(category, state, actions, editable, moreSymptoms = moreSymptoms,
                                    onMore = { moreSymptoms = !moreSymptoms })
                            }
                            "sex", "discharge", "appetite", "libido" -> {
                                val appearance = category.appearance(state)
                                val summary = state.entryItems(category).filter { state.selected(it) }.map { it.appearance(state).label }
                                    .joinToString().ifBlank { stringResource(Res.string.entry_none) }
                                val open = when (category.key) { "sex" -> sexOpen; "discharge" -> dischargeOpen; else -> category.key in customOpen.split(',') }
                                FpSectionRow(appearance.headerIcon, appearance.label, summary, open) {
                                    when (category.key) {
                                        "sex" -> sexOpen = !sexOpen
                                        "discharge" -> dischargeOpen = !dischargeOpen
                                        else -> { val keys = customOpen.split(',').filter { it.isNotBlank() }.toSet()
                                            customOpen = (if (open) keys - category.key else keys + category.key).joinToString(",") }
                                    }
                                }
                                if (open) EntryChoices(category, state, actions, editable, showTitle = false)
                            }
                            "note" -> {
                                val appearance = category.appearance(state)
                                FpSectionRow(appearance.headerIcon, appearance.label, notePreview(note).ifBlank { stringResource(Res.string.entry_none) }, noteOpen) { noteOpen = !noteOpen; focusNote = noteOpen }
                                if (noteOpen) TextField(value = note, onValueChange = {
                                    if (it.length <= 2000 || it.length < note.length) { note = it; noteDirty = true; actions.note(it) }
                                }, placeholder = { Text(stringResource(Res.string.entry_note_placeholder)) }, enabled = editable,
                                    modifier = Modifier.fillMaxWidth().focusRequester(noteFocus).testTag("entry-note"), minLines = 3, shape = FpShapes.button,
                                    colors = TextFieldDefaults.colors(focusedContainerColor = tones.accent.container, unfocusedContainerColor = tones.accent.container,
                                        focusedTextColor = tones.accent.onContainer, unfocusedTextColor = tones.accent.onContainer,
                                        focusedPlaceholderColor = tones.accent.onContainer, unfocusedPlaceholderColor = tones.accent.onContainer))
                                // Opening the note: type right away. Focus scrolls only as far as needed, so the field
                                // ends up just above the keyboard wherever the note sits in the list (no jump to the top).
                                if (noteOpen) LaunchedEffect(focusNote) {
                                    if (!focusNote) return@LaunchedEffect
                                    noteFocus.requestFocus()
                                    focusNote = false
                                }
                            }
                            "ovulation_test" -> EntryChoices(category, state, actions, editable)
                            else -> if (category.counted()) {
                                val open = category.key in customOpen.split(',')
                                CountedEntry(category, state, actions, editable, open) {
                                    val keys = customOpen.split(',').filter { it.isNotBlank() }.toSet()
                                    customOpen = (if (open) keys - category.key else keys + category.key).joinToString(",")
                                }
                            } else {
                                val items = state.entryItems(category)
                                val tags = items.mapNotNull { it.tag }
                                val open = if (category.key == "tags") tagsOpen else category.key in customOpen.split(',')
                                val appearance = category.appearance(state)
                                FpSectionRow(appearance.headerIcon, appearance.label,
                                    items.filter { state.selected(it) }.map { it.appearance(state).label }.joinToString()
                                        .ifBlank { stringResource(Res.string.entry_none) }, open) {
                                    if (category.key == "tags") tagsOpen = !tagsOpen
                                    else { val keys = customOpen.split(',').filter { it.isNotBlank() }.toSet()
                                        customOpen = (if (open) keys - category.key else keys + category.key).joinToString(",") }
                                }
                                if (open) {
                                    if (category.key == "tags") TagEntry(state.copy(tags = tags), actions, editable)
                                    else EntryChoices(category, state, actions, editable, showTitle = false)
                                }
                            }
                        }
                    }
                }
                item {
                    TextButton(onClick = { note = ""; noteDirty = true; actions.clear() },
                        enabled = editable && !state.log.isEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.clear_day))
                    }
                }
            }
        }
    }
    if (inSheet) DayEntrySheetFrame(onDismiss, body) else body()
    // Swiping the question away keeps the period going.
    askEnd?.let { ask ->
        PeriodEndSheet(ask.start, ask.latest, ongoing = ask.latest >= state.today, onDismiss = { askEnd = null }) { end ->
            askEnd = null
            endJustSet = true
            actions.periodEnd(end)
        }
    }
}

/**
 * The full-height sheet around a day entry. It closes with the X, the back gesture, or by dragging down from its
 * upper part (the handle and the header, [startsSheetDrag]); a drag that starts lower always scrolls the entry and
 * never closes it, also when the entry is scrolled to the top. Every answer is already saved.
 *
 * Every way out is one animation of [SHEET_CLOSE_MILLIS]: [onDismiss] runs at its start (the page behind fades
 * in meanwhile), the scrim fades as the sheet slides, and the sheet leaves at once when it is off screen, so
 * the screen below takes taps right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEntrySheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close: () -> Unit = remember {
        {
            if (!closing) {
                closing = true
                dismiss()
                scope.launch {
                    // Already hidden by the sheet itself: nothing left to slide.
                    if (sheetState.isVisible) {
                        val height = (coordinates?.findRootCoordinates()?.size?.height ?: 0).toFloat()
                        drag.animateTo(max(height, drag.value), tween(SHEET_CLOSE_MILLIS, easing = FastOutLinearInEasing))
                    }
                    gone = true
                }
            }
        }
    }
    if (gone) return
    val height = (coordinates?.findRootCoordinates()?.size?.height ?: 0).toFloat()
    val shown = if (height > 0f) (1f - drag.value / height).coerceIn(0f, 1f) else 1f
    ModalBottomSheet(onDismissRequest = close,
        modifier = Modifier.fillMaxHeight().graphicsLayer { translationY = drag.value }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val coords = coordinates ?: return@awaitEachGesture
                    if (closing) return@awaitEachGesture
                    val screen = coords.findRootCoordinates().size.height.toFloat()
                    val startY = coords.localToWindow(down.position).y
                    if (!startsSheetDrag(startY, screen)) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val tracker = VelocityTracker()
                    var lastY = startY
                    var started = false
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val window = coords.localToWindow(change.position)
                        if (!started) {
                            val dy = window.y - startY
                            // Upwards or sideways: leave it to the content (scrolling, the week strip).
                            if (dy < -slop || abs(change.position.x - down.position.x) > slop && abs(dy) < slop) return@awaitEachGesture
                            if (dy <= slop) continue
                            started = true
                        }
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, window)
                        val step = window.y - lastY
                        lastY = window.y
                        scope.launch { drag.snapTo(max(0f, drag.value + step)) }
                    }
                    if (!started) return@awaitEachGesture
                    val velocity = tracker.calculateVelocity().y
                    if (dismissesSheet(drag.value, size.height.toFloat(), velocity)) close()
                    else scope.launch { drag.animateTo(0f) }
                }
            },
        sheetState = sheetState,
        // Only the own drag above closes the sheet; the inner scroll never pulls it down.
        sheetGesturesEnabled = false,
        containerColor = LocalDaylight.current.surface,
        // The scrim fades together with the slide, not after it.
        scrimColor = BottomSheetDefaults.ScrimColor.let { it.copy(alpha = it.alpha * shown) },
        dragHandle = { BottomSheetDefaults.DragHandle() }) {
        // Back slides the sheet out like the X, instead of the sheet's own hide followed by the page change.
        BackHandler(enabled = !closing) { close() }
        CompositionLocalProvider(LocalSheetClose provides close) { content() }
    }
}

/** Closes the surrounding [DayEntrySheetFrame] with its slide; null outside one. */
val LocalSheetClose = staticCompositionLocalOf<(() -> Unit)?> { null }

/** How long a day entry takes to slide out; the page behind it fades in over the same time. */
const val SHEET_CLOSE_MILLIS = 250

/** A downward drag closes the day entry only when it starts in the upper quarter of the screen. */
fun startsSheetDrag(startY: Float, screenHeight: Float): Boolean = startY <= screenHeight * SHEET_DRAG_AREA

/** Closes when pulled down a quarter of the sheet, or flung down. */
fun dismissesSheet(offset: Float, sheetHeight: Float, velocity: Float): Boolean =
    offset > sheetHeight * 0.25f || velocity > 1500f && offset > 0f

private const val SHEET_DRAG_AREA = 0.25f

/**
 * As many columns as fit without breaking a word inside: the longest word (or soft-hyphen part) of any
 * label decides. Large fonts and long German words get fewer, wider chips instead of broken letters.
 */
@Composable
private fun <T> ChoiceGrid(values: List<T>, labels: List<String>, maxColumns: Int, inlineIcon: Boolean = false,
    style: TextStyle = MaterialTheme.typography.labelMedium, chipPadding: Dp = 6.dp, content: @Composable (T) -> Unit) {
    // A category can have no visible items (all switched off, or an own category without items yet): show nothing.
    if (values.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val measured = style.copy(fontWeight = FontWeight.Medium)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val parts = labels.flatMap { it.split(' ') }.flatMap { word ->
            word.split('­').let { pieces -> pieces.mapIndexed { i, piece -> if (i < pieces.lastIndex) "$piece-" else piece } }
        }
        val longest = parts.maxOfOrNull { measurer.measure(it, measured, softWrap = false).size.width } ?: 0
        val gap = 4.dp
        val needed = with(LocalDensity.current) { longest.toDp() } + chipPadding * 2 + 4.dp + if (inlineIcon) 24.dp else 0.dp // padding, borders and icon
        val columns = ((maxWidth + gap) / (needed + gap)).toInt().coerceIn(1, maxOf(1, maxColumns))
        // Balance the rows (5 items in 4 columns become 3 + 2, not 4 + 1); a single row fills the width.
        val rows = (values.size + columns - 1) / columns
        val balanced = if (rows > 1) (values.size + rows - 1) / rows else minOf(columns, values.size)
        ChoiceRows(values, balanced, content)
    }
}

@Composable
private fun <T> ChoiceRows(values: List<T>, columns: Int, content: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
        values.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                row.forEach { value -> Box(Modifier.weight(1f).fillMaxHeight()) { content(value) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun EntryChoices(category: EntryCategory, state: DayEntryUiState, actions: DayEntryActions, enabled: Boolean,
    showTitle: Boolean = true, moreSymptoms: Boolean = true, onMore: (() -> Unit)? = null) {
    if (showTitle) {
        val appearance = category.appearance(state)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            appearance.headerIcon?.let { Icon(painterResource(it), null, Modifier.size(20.dp)) }
            Text(appearance.label, style = MaterialTheme.typography.titleMedium)
        }
    }
    val symptoms = state.visibleSymptoms(moreSymptoms).map { it.name }.toSet()
    val items = state.entryItems(category).filter { category.key != "symptoms" || it.tag != null || it.name in symptoms }
    val appearances = items.map { it.appearance(state) }
    // Plain choices stay text-only unless the user picked an icon; one repeated icon adds nothing. Flow and pain
    // show their level as a glyph (a filling period dot, rising bars), unless the user picked an icon.
    val levels = category.key in setOf("flow", "pain")
    val iconFields = setOf("mood", "symptoms", "flow", "pain")
    val ownIcon = items.map { item -> item.tag != null || state.overrides.any { it.key == item.key && it.iconKey != null } }
    val showIcon = items.mapIndexed { i, _ -> category.key in iconFields || ownIcon[i] }
    val moreLabel = stringResource(if (moreSymptoms) Res.string.entry_less else Res.string.entry_more)
    // No bleeding is the usual answer outside a period: shown as chosen until something else is picked (nothing is saved).
    val impliedNone = category.key == "flow" && state.log.flow == null && !state.periodDay && !state.readOnly
    val values = if (onMore != null) items + null else items
    val labels = appearances.map { it.label } + if (onMore != null) listOf(moreLabel) else emptyList()
    val labelStyle = if (levels) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
    val chipPadding = if (levels) 0.dp else 6.dp
    ChoiceGrid(values, labels, if (category.key == "symptoms") 4 else 5, inlineIcon = category.key !in iconFields && showIcon.any { it },
        style = labelStyle, chipPadding = chipPadding) { item ->
        if (item == null) FpChip(moreSymptoms, { onMore?.invoke() }, moreLabel, Modifier.fillMaxWidth(), stacked = true,
            icon = { Icon(painterResource(Res.drawable.ic_fp_more), null, Modifier.size(20.dp)) })
        else {
            val appearance = appearances[items.indexOf(item)]
            val selected = state.selected(item)
            FpChip(selected || impliedNone && item.tag == null && item.name == FlowLevel.NONE.name, { item.tag?.let { actions.tag(it.id) } ?: run {
                val name = item.name.takeUnless { selected && category.key !in configurableChoiceFields }
                when (category.key) {
                    "mood" -> actions.mood(name?.let(Mood::valueOf))
                    "flow" -> actions.flow(name?.let(FlowLevel::valueOf))
                    "pain" -> actions.pain(name?.let(Pain::valueOf))
                    "sex" -> actions.sex(name?.let(Sex::valueOf))
                    "discharge" -> actions.discharge(name?.let(Discharge::valueOf))
                    "ovulation_test" -> actions.ovulationTest(name?.let(OvulationTest::valueOf))
                    "appetite", "libido" -> actions.level(category.key, name)
                    "symptoms" -> actions.symptom(Symptom.valueOf(requireNotNull(item.name)))
                }
            } }, appearance.label, Modifier.fillMaxWidth().fillMaxHeight(), enabled,
                stacked = category.key in iconFields, labelStyle = labelStyle, horizontalPadding = chipPadding,
                icon = if (!showIcon[items.indexOf(item)]) null
                else if (levels && !ownIcon[items.indexOf(item)]) { {
                    if (category.key == "flow") FlowGlyph(FlowLevel.valueOf(requireNotNull(item.name)), Modifier.testTag("entry-icon-${item.key}"))
                    else PainGlyph(Pain.valueOf(requireNotNull(item.name)), Modifier.testTag("entry-icon-${item.key}"))
                } }
                else { { Icon(painterResource(appearance.icon), null,
                    Modifier.size(if (category.key == "mood") 27.dp else 20.dp)
                        .testTag(if (category.key == "mood" && item.tag == null) "mood-icon-${item.name}" else "entry-icon-${item.key}")) } })
        }
    }
}

fun notePreview(note: String): String = note.trim().split(Regex("\\s+")).take(7).joinToString(" ")

fun errorLabel(error: DayEntryError): StringResource = when (error) {
    DayEntryError.OVERLAP -> Res.string.day_overlap
    DayEntryError.END_BEFORE_START -> Res.string.error_period_end_before_start
    DayEntryError.START_IN_FUTURE -> Res.string.error_period_start_future
    DayEntryError.END_IN_FUTURE -> Res.string.error_period_end_future
    DayEntryError.TAG_NAME -> Res.string.tag_name_error
    DayEntryError.STORAGE -> Res.string.error_storage
}
