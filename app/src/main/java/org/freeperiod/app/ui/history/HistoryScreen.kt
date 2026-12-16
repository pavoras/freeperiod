package org.freeperiod.app.ui.history

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.LocalDate as JavaLocalDate
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.app.ui.day.*
import org.freeperiod.engine.*

@Composable
fun HistoryScreen(state: HistoryUiState, onInclude: (Long, Boolean) -> Unit, modifier: Modifier = Modifier,
    onDismissHint: (Long) -> Unit = {}, onOpenDay: (LocalDate) -> Unit = {}, top: Int = 0) {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var visibleIds by remember(state.cycles.map { it.startPeriodId }) { mutableStateOf(emptySet<Long>()) }
    var range by rememberSaveable { mutableStateOf(ChartRange.MONTH) }
    val tones = LocalDaylight.current
    // Overview and the diary side by side: swipe, or tap the switch at the top.
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val overviewList = rememberLazyListState()
    val diaryList = rememberLazyListState()
    // The History tab tapped again: the open page goes back to its top.
    var handledTop by rememberSaveable { mutableIntStateOf(top) }
    LaunchedEffect(top) {
        if (top == handledTop) return@LaunchedEffect
        handledTop = top
        (if (pager.currentPage == 1) diaryList else overviewList).animateScrollToItem(0)
    }
    Column(modifier.fillMaxSize().background(tones.background)) {
        Column(Modifier.padding(start = FpSpacing.screen, end = FpSpacing.screen, top = FpSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(FpSpacing.gap)) {
            FpTopBar(stringResource(Res.string.nav_history))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(Res.string.history_tab_overview, Res.string.history_tab_entries).forEachIndexed { page, label ->
                    FpChip(pager.currentPage == page, { scope.launch { pager.animateScrollToPage(page) } }, stringResource(label),
                        Modifier.weight(1f))
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }) { page ->
            if (page == 1) DiaryList(state, onOpenDay, contentTop = FpSpacing.section, list = diaryList)
            else HistoryOverview(state, onInclude, onDismissHint, range, { range = it }, { selectedId = it }, visibleIds, { visibleIds = it },
                overviewList)
        }
    }
    state.cycles.find { it.startPeriodId == selectedId }?.let { cycle ->
        CycleDetailsSheet(cycle, !state.writing, onInclude, { selectedId = null })
    }
}

@Composable
private fun HistoryOverview(state: HistoryUiState, onInclude: (Long, Boolean) -> Unit, onDismissHint: (Long) -> Unit,
    range: ChartRange, onRange: (ChartRange) -> Unit, onSelect: (Long) -> Unit, visibleIds: Set<Long>, onVisible: (Set<Long>) -> Unit,
    list: LazyListState) {
    val tones = LocalDaylight.current
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    LazyColumn(Modifier.fillMaxSize().testTag("history-list"), state = list,
        contentPadding = PaddingValues(FpSpacing.screen, FpSpacing.section, FpSpacing.screen, FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(FpSpacing.section)) {
        if (state.loading) item { CircularProgressIndicator() }
        else {
            if (state.phase == LifePhase.MENOPAUSE) {
                state.fullMonthsSinceLastEnd?.takeIf { state.completedPeriods > 0 }?.let { months -> item { FpPanel {
                    Text(pluralStringResource(Res.plurals.history_full_months, months, months), Modifier.padding(FpSpacing.screen), style = MaterialTheme.typography.titleMedium)
                } } }
            } else {
                if (state.completedPeriods > 0 || state.cycles.isNotEmpty()) item {
                    Text(stringResource(Res.string.history_averages), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = FpSpacing.gap))
                    FpPanel {
                        val cycle = state.cycleLength?.let(numberFormat::format) ?: stringResource(Res.string.history_no_value)
                        val period = state.periodLength?.let(numberFormat::format) ?: stringResource(Res.string.history_no_value)
                        if (LocalDensity.current.fontScale >= 1.3f) Column(Modifier.padding(FpSpacing.section), verticalArrangement = Arrangement.spacedBy(FpSpacing.gap)) {
                            AverageValue(cycle, Res.string.history_cycle_label); HorizontalDivider(color = tones.accent.periodBorder); AverageValue(period, Res.string.history_period_label)
                        } else Row(Modifier.fillMaxWidth().padding(vertical = FpSpacing.section).height(IntrinsicSize.Min)) {
                            AverageValue(cycle, Res.string.history_cycle_label, Modifier.weight(1f).padding(horizontal = FpSpacing.section))
                            VerticalDivider(color = tones.accent.periodBorder)
                            AverageValue(period, Res.string.history_period_label, Modifier.weight(1f).padding(horizontal = FpSpacing.section))
                        }
                    }
                    Column(Modifier.padding(top = 8.dp)) {
                        if (state.eligibleCycles > 0) Text(pluralStringResource(Res.plurals.basis_history, state.eligibleCycles, state.eligibleCycles), style = MaterialTheme.typography.bodySmall)
                        if (state.completedPeriods > 0) Text(pluralStringResource(Res.plurals.history_period_basis, state.completedPeriods, state.completedPeriods), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (state.cycles.isEmpty()) item { Text(stringResource(Res.string.history_empty), style = MaterialTheme.typography.bodyLarge) }
            else {
                item {
                    Text(stringResource(Res.string.history_cycles), style = MaterialTheme.typography.titleLarge)
                    CycleChart(state.cycles, onSelect, onVisible)
                }
                val excluded = excludedCyclesInRange(state.cycles, visibleIds)
                if (excluded.isNotEmpty()) item {
                    Text(stringResource(Res.string.history_visible_excluded), style = MaterialTheme.typography.titleMedium)
                    excluded.forEach { cycle ->
                        FpSwitchRow(stringResource(Res.string.history_excluded_row, cycle.start.toJavaLocalDate().format(dateFormat), cycle.length), false, !state.writing,
                            { onInclude(cycle.startPeriodId, it) }, stringResource(Res.string.history_toggle_label, cycle.start.toJavaLocalDate().format(dateFormat)))
                    }
                }
                state.cycles.filter { it.startPeriodId in state.longCycleHintIds && it.startPeriodId in visibleIds }.forEach { cycle -> item(key = "hint:${cycle.startPeriodId}") {
                    FpCard {
                        Text(stringResource(Res.string.history_long_cycle_hint), Modifier.padding(FpSpacing.section))
                        TextButton(onClick = { onDismissHint(cycle.startPeriodId) }, enabled = !state.writing) { Text(stringResource(Res.string.history_dismiss_hint)) }
                    }
                } }
            }
            if (state.charts.isNotEmpty()) {
                item { ChartRangePicker(range, onRange) }
                state.charts.forEach { chart -> item(key = "chart:${chart.category.overrideKey}") { HistoryChartFor(state, chart, range.days) } }
            }
            if (state.phase in setOf(LifePhase.PERIMENOPAUSE, LifePhase.MENOPAUSE)) item { MonthlySymptoms(state) }
            else item { SymptomFrequency(state, state.symptomCounts, state.ownSymptomCounts, pluralStringResource(Res.plurals.history_symptom_basis, state.symptomCycles, state.symptomCycles)) }
            if (state.error) item { Text(stringResource(Res.string.error_storage), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun AverageValue(value: String, label: StringResource, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(FpSpacing.compact)) {
            Text(value, style = MaterialTheme.typography.displayMedium, modifier = Modifier.alignByBaseline())
            Text(stringResource(Res.string.history_days_unit), style = MaterialTheme.typography.bodySmall, modifier = Modifier.alignByBaseline())
        }
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CycleDetailsSheet(cycle: Cycle, enabled: Boolean, onInclude: (Long, Boolean) -> Unit, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalDaylight.current.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(FpSpacing.screen), verticalArrangement = Arrangement.spacedBy(FpSpacing.section)) {
            Text(stringResource(Res.string.history_cycle_details), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.history_cycle_dates, cycle.start.toJavaLocalDate().format(date), cycle.nextStart.minus(1, DAY).toJavaLocalDate().format(date)))
            Text(stringResource(Res.string.history_cycle_days, cycle.length))
            cycle.periodLength?.let { length ->
                Text(pluralStringResource(Res.plurals.history_period_days, length, length))
                Text(stringResource(Res.string.history_period_dates, cycle.start.toJavaLocalDate().format(date), cycle.start.plus(length.toLong() - 1, DAY).toJavaLocalDate().format(date)))
            }
            cycle.ineligibleReason?.let { Text(stringResource(reasonLabel(it)), color = LocalDaylight.current.muted) }
            FpSwitchRow(stringResource(Res.string.history_use_predictions), cycle.eligible, enabled, { onInclude(cycle.startPeriodId, it) },
                stringResource(Res.string.history_toggle_label, cycle.start.toJavaLocalDate().format(date)))
            FpButton(onDismiss, Modifier.fillMaxWidth(), primary = false) { Text(stringResource(Res.string.close)) }
        }
    }
}

@Composable
private fun MonthlySymptoms(state: HistoryUiState) {
    var monthDay by rememberSaveable { mutableLongStateOf(state.today.toJavaLocalDate().withDayOfMonth(1).toEpochDay()) }
    val month = YearMonth.from(JavaLocalDate.ofEpochDay(monthDay))
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(FpSpacing.gap)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthDay = month.minusMonths(1).atDay(1).toEpochDay() }) {
                Icon(painterResource(Res.drawable.ic_fp_previous), stringResource(Res.string.history_previous_month))
            }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { monthDay = month.plusMonths(1).atDay(1).toEpochDay() }, enabled = month < YearMonth.from(state.today.toJavaLocalDate())) {
                Icon(painterResource(Res.drawable.ic_fp_next), stringResource(Res.string.history_next_month))
            }
        }
        SymptomFrequency(state, state.monthlySymptoms[month].orEmpty(), state.monthlyOwnSymptoms[month].orEmpty(), stringResource(Res.string.history_monthly_symptoms))
    }
}

/** Labels and icons follow the user's renames, so the chart speaks the same words as the day entry. */
@Composable
private fun HistoryChartFor(state: HistoryUiState, chart: HistoryChart, days: Int) {
    val category = chart.category
    val title = entryAppearance(category.overrideKey, category.label, category.icon,
        if (category.category == null) state.overrides else emptyList(), category = category.category).label
    val levels = chart.levels?.map { entryAppearance(it.key, it.label, it.icon, state.overrides, it.tag) }
    if (levels != null) LevelChart(title, levels.map { it.label to it.icon }, chart.values, state.recentPeriodDays, state.today,
        icons = category.key == "mood", days = days)
    else {
        // Counts: one row per number up to the highest; with many rows only the lowest, middle and highest are labelled.
        val most = chart.values.values.max()
        val rows = (1..most).map { n -> (if (most <= 6 || n == 1 || n == most || n == (most + 1) / 2) "$n" else "") to null }
        LevelChart(title, rows, chart.values.mapValues { it.value - 1 }, state.recentPeriodDays, state.today,
            icons = false, days = days, rowHeight = (168.dp / most).coerceAtMost(28.dp))
    }
}

@Composable
private fun SymptomFrequency(state: HistoryUiState, counts: Map<Symptom, Int>, ownCounts: Map<Long, Int>, basis: String) {
    Column(verticalArrangement = Arrangement.spacedBy(FpSpacing.gap)) {
        val entry = DayEntryUiState(state.today, state.today,
            log = DayLog(state.today, symptoms = counts.keys, tagIds = ownCounts.keys),
            tags = state.tags, customCategories = state.customCategories, overrides = state.overrides)
        val category = builtInCategories.single { it.key == "symptoms" }
        Text(category.appearance(entry).label, style = MaterialTheme.typography.titleLarge)
        Text(basis, style = MaterialTheme.typography.bodySmall, color = LocalDaylight.current.muted)
        if (counts.isEmpty() && ownCounts.isEmpty()) Text(stringResource(Res.string.history_no_symptoms))
        entry.entryItems(category).filter { entry.selected(it) }.forEach { item ->
            val count = item.tag?.let { ownCounts[it.id] } ?: counts[Symptom.valueOf(requireNotNull(item.name))]
            if (count != null) {
                val appearance = item.appearance(entry)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(appearance.icon), null, Modifier.size(20.dp))
                    Text(pluralStringResource(Res.plurals.history_symptom_count, count, count, appearance.label))
                }
            }
        }
    }
}
