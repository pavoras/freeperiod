package org.freeperiod.app.ui.nav

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.animation.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.savedstate.read
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.shared.BackHandler
import org.freeperiod.app.ui.components.FpNavBar
import org.freeperiod.app.ui.today.TodayHandlers
import org.freeperiod.app.ui.today.TodayScreen
import org.freeperiod.app.ui.today.TodayViewModel
import org.freeperiod.app.ui.history.HistoryScreen
import org.freeperiod.app.ui.history.HistoryViewModel
import org.freeperiod.app.ui.day.DayEntryActions
import org.freeperiod.app.ui.day.DayEntrySheet
import org.freeperiod.app.ui.day.DayEntrySheetFrame
import org.freeperiod.app.ui.day.DayEntryViewModel
import org.freeperiod.app.ui.onboarding.*
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay

/** What the navigation graph needs from the platform app. */
interface AppNavPlatform {
    val repository: Repository
    val settings: SettingsStore
    val clock: () -> LocalDate

    /** Notification permission state for onboarding's reminder options. */
    @Composable fun reminderAccess(): ReminderPermission

    /** Runs after a day sheet closes; the app may ask for a store rating. */
    @Composable fun rememberAfterDayLogged(): suspend (LocalDate) -> Unit

    @Composable fun ImportRoute(onRestored: () -> Unit, onBack: () -> Unit)

    @Composable fun SettingsRoute(dayEntryOnly: Boolean, home: Int, onExit: () -> Unit)
}

/** [openSettings] opens the system notification settings; false when the system has no such screen. */
class ReminderPermission(val available: Boolean, val request: () -> Unit, val openSettings: () -> Boolean)

@Composable
fun AppNav(container: AppNavPlatform, todayViewModel: TodayViewModel, onboardingDone: Boolean) {
    val scope = rememberCoroutineScope()
    // Recreate the graph when onboarding completes, removing onboarding from back navigation.
    key(onboardingDone) {
        val navigation = rememberNavController()
        val entry by navigation.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        var settingsHome by remember { mutableIntStateOf(0) }
        var historyTop by remember { mutableIntStateOf(0) }
        Scaffold(bottomBar = {
            if (onboardingDone && route != "day/{epochDay}" && route != "settings/day-entry") {
                FpNavBar(route) { destination ->
                    // Today again while on Today: the calendar goes back to today.
                    if (destination == "today" && route == "today") return@FpNavBar todayViewModel.jumpToToday()
                    // Settings again while in Settings: back to the overview.
                    if (destination == "settings" && route == "settings") return@FpNavBar run { settingsHome++ }
                    // History again while in History: back to the top.
                    if (destination == "history" && route == "history") return@FpNavBar run { historyTop++ }
                    navigation.navigate(destination) {
                        popUpTo(navigation.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        }) { padding ->
            NavHost(navigation, startDestination = if (onboardingDone) "today" else "onboarding",
                modifier = Modifier.padding(padding)) {
                composable("onboarding") {
                    val model: OnboardingViewModel = viewModel(factory = viewModelFactory {
                        initializer { OnboardingViewModel(container.repository, container.settings, container.clock, createSavedStateHandle()) }
                    })
                    val state by model.state.collectAsStateWithLifecycle()
                    ResumeAndMidnightEffect(model::onResume)
                    val access = container.reminderAccess()
                    BackHandler(state.page > 0, onBack = model::back)
                    OnboardingScreen(state, OnboardingActions(
                        track = { key, on -> model.setTracked(key, on) },
                        importPeriods = { navigation.navigate("import") },
                        next = model::next, back = model::back, skip = { model.skip() }, finish = { model.finish() },
                        phase = model::setPhase, method = model::setMethod, pillRhythm = model::setPillRhythm, packStart = model::setPackStart,
                        day = model::toggleDay, range = model::markRange, rangeMode = model::setRangeMode, ongoing = model::setOngoing, dismissOngoing = model::dismissOngoingQuestion,
                        length = model::setTypicalLength, unknown = model::setUnknown,
                        periodReminder = { model.setPeriodReminder(it); if (it) access.request() },
                        dailyReminder = { model.setDailyReminder(it); if (it) access.request() },
                        methodReminder = { model.setMethodReminder(it); if (it?.enabled == true) access.request() },
                        systemSettings = { if (!access.openSettings()) model.systemSettingsUnavailable() }), access.available)
                }
                composable("import") { importEntry ->
                    val onboardingEntry = remember(importEntry) { navigation.getBackStackEntry("onboarding") }
                    val model: OnboardingViewModel = viewModel(viewModelStoreOwner = onboardingEntry, factory = viewModelFactory {
                        initializer { OnboardingViewModel(container.repository, container.settings, container.clock, createSavedStateHandle()) }
                    })
                    container.ImportRoute(onRestored = { model.finishRestoredBackup() }) { navigation.popBackStack() }
                }
                composable("today") {
                    val state by todayViewModel.state.collectAsStateWithLifecycle()
                    ResumeAndMidnightEffect(todayViewModel::onResume)
                    TodayScreen(state, { todayViewModel.startPeriodToday() }, { todayViewModel.confirmEnd(it) },
                        { navigation.navigate("day/${it.toEpochDay()}") }, { todayViewModel.pausePredictions() },
                        { todayViewModel.showMonth(it) }, todayViewModel::dismissError,
                        onUndoEnd = { todayViewModel.undoPeriodEnd(it) }, onRingChange = { todayViewModel.showRing(it) },
                        onJumpToToday = { todayViewModel.jumpToToday() }, handlers = remember(todayViewModel) {
                            TodayHandlers(onLongPressDay = { todayViewModel.longPressDay(it) }, onPickDay = { todayViewModel.pickDay(it) },
                                onPickSingle = { todayViewModel.pickSingle(it) }, onCancelPick = todayViewModel::cancelPick,
                                onFoldCard = { todayViewModel.foldCard(it) }, onAnswer = { question, yes -> todayViewModel.answer(question, yes) },
                                onTipsSeen = { todayViewModel.tipsSeen() }, onEndSavedShown = todayViewModel::endSavedShown,
                                onYearView = todayViewModel::showYear, onOpenMonth = todayViewModel::openMonth)
                        })
                }
                composable("history") {
                    val model: HistoryViewModel = viewModel(factory = viewModelFactory {
                        initializer { HistoryViewModel(container.repository, container.clock) }
                    })
                    val state by model.state.collectAsStateWithLifecycle()
                    ResumeAndMidnightEffect(model::onResume)
                    HistoryScreen(state, onInclude = { id, included -> model.setCycleIncluded(id, included) }, onDismissHint = { model.dismissLongCycleHint(it) },
                        onOpenDay = { navigation.navigate("day/${it.toEpochDay()}") }, top = historyTop)
                }
                composable("settings") { container.SettingsRoute(dayEntryOnly = false, home = settingsHome) {} }
                composable("settings/day-entry") { container.SettingsRoute(dayEntryOnly = true, home = 0) { navigation.popBackStack() } }
                composable("day/{epochDay}", arguments = listOf(navArgument("epochDay") { type = NavType.LongType })) { day ->
                    // One sheet stays open; the arrows slide the next or previous day in from the side they point to.
                    var shown by rememberSaveable { mutableLongStateOf(requireNotNull(day.arguments).read { getLong("epochDay") }) }
                    val dismissals = remember { mutableMapOf<Long, () -> Unit>() }
                    val afterDayLogged = container.rememberAfterDayLogged()
                    Surface(Modifier.fillMaxSize()) {
                        DayEntrySheetFrame({ dismissals[shown]?.invoke() }) {
                            AnimatedContent(shown, transitionSpec = {
                                val forward = targetState > initialState
                                (slideInHorizontally { if (forward) it else -it } togetherWith slideOutHorizontally { if (forward) -it else it })
                                    .using(SizeTransform(clip = true))
                            }, label = "day") { epochDay ->
                                val date = dateFromEpochDay(epochDay)
                                val model: DayEntryViewModel = viewModel(key = "day-$epochDay", factory = viewModelFactory {
                                    initializer { DayEntryViewModel(date, container.repository, container.clock) }
                                })
                                val state by model.state.collectAsStateWithLifecycle()
                                ResumeAndMidnightEffect(model::onResume)
                                val actions = DayEntryActions(
                                    ovulationTest = { model.setOvulationTest(it) }, flow = { model.setFlow(it) }, mood = { model.setMood(it) }, pain = { model.setPain(it) },
                                    sex = { model.setSex(it) }, discharge = { model.setDischarge(it) }, note = { model.setNote(it) },
                                    symptom = { model.toggleSymptom(it) }, tag = { model.toggleTag(it) },
                                    addTag = { model.addTag(it) }, renameTag = { id, name -> model.renameTag(id, name) },
                                    archiveTag = { model.archiveTag(it) }, startPeriod = { model.startPeriod(it) },
                                    removePeriodStart = { model.removePeriodStart() }, endPeriod = { model.setPeriodEnd(it) },
                                    clear = { model.clearDay() }, undo = { model.undoClear(it) },
                                    count = { id, times -> model.setCount(id, times) },
                                    level = { field, name -> model.setLevel(field, name) },
                                    addItem = { field, category, name, icon, categoryName -> model.addItem(field, category, name, icon, categoryName) },
                                )
                                val dismiss = { scope.launch {
                                    model.awaitWrites(); navigation.popBackStack()
                                    afterDayLogged(date)
                                }; Unit }
                                SideEffect { dismissals[epochDay] = dismiss }
                                DayEntrySheet(state, actions, onDateChange = { selected ->
                                    scope.launch { model.awaitWrites(); shown = selected.toEpochDay() }
                                }, onDismiss = dismiss, events = model.events, onCustomize = {
                                    scope.launch { model.awaitWrites(); navigation.navigate("settings/day-entry") }
                                }, inSheet = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResumeAndMidnightEffect(onResume: () -> Job) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val refresh by rememberUpdatedState(onResume)
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            refresh().join()
            while (true) {
                // Wall-clock time schedules the wake-up; each model calculates dates with
                // its injected clock, including future-day editability after midnight.
                delay(millisUntilMidnight().coerceAtLeast(1))
                refresh().join()
            }
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun millisUntilMidnight(): Long {
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now()
    val midnight = now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
    return (midnight - now).inWholeMilliseconds
}
