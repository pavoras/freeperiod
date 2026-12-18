package org.freeperiod.app.ui.today

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.app.data.DatabaseTest
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.engine.PeriodChange
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayViewModelTest : DatabaseTest() {
    @Test fun windowUsesThePersistedPreferenceAndSituation() = runTest {
        repository.addPeriod(today.minus(10, DAY), today.minus(6, DAY)).getOrThrow()
        repository.updateDomainSettings(org.freeperiod.engine.backup.BackupSettings(28, false))
        val vm = viewModel()
        vm.refresh().join()
        assertNotNull(vm.state.value.fertileWindow)
        repository.updateSituation(org.freeperiod.engine.Situation(fertileWindowEnabled = false))
        vm.refresh().join()
        assertNull(vm.state.value.fertileWindow)
        assertTrue(vm.state.value.days.values.none { it.higherChance })
        repository.updateSituation(org.freeperiod.engine.Situation(phase = org.freeperiod.engine.LifePhase.PREGNANT))
        vm.refresh().join()
        assertNull(vm.state.value.fertileWindow)
        repository.updateSituation(org.freeperiod.engine.Situation())
        vm.refresh().join()
        assertNotNull(vm.state.value.fertileWindow)
    }

    @Test fun theChosenViewIsRememberedAndJumpsCount() = runTest {
        val vm = viewModel()
        vm.refresh().join()
        vm.showRing(true).join()
        assertTrue(vm.state.value.ring)
        val again = viewModel()
        again.refresh().join()
        assertTrue(again.state.value.ring)
        again.jumpToToday()
        again.refresh().join()
        assertEquals(1, again.state.value.todayJump)
        again.showRing(false).join()
        assertFalse(again.state.value.ring)
    }

    @Test fun holdAndDragMarksTheDaysAndUndoTakesThemBack() = runTest {
        val vm = viewModel()
        vm.refresh().join()
        vm.markRange(today.plus(1, DAY), today.plus(2, DAY)).join()
        assertTrue(repository.snapshot().periods.isEmpty())
        vm.markRange(today.minus(16, DAY), today.minus(20, DAY)).join()
        val saved = repository.snapshot().periods.single()
        assertEquals(today.minus(20, DAY), saved.start)
        assertEquals(today.minus(16, DAY), saved.end)
        assertEquals(PeriodChange.NEW, vm.state.value.notice?.change)
        assertEquals(true, vm.state.value.notice?.canUndo)
        vm.undoEdit().join()
        assertTrue(repository.snapshot().periods.isEmpty())
        assertNull(vm.state.value.notice?.change)
        assertEquals(false, vm.state.value.notice?.canUndo)
    }

    @Test fun aSingleHeldDayJoinsThePeriodNextToIt() = runTest {
        repository.addPeriod(today.minus(10, DAY), today.minus(8, DAY)).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.markRange(today.minus(7, DAY), today.minus(7, DAY)).join()
        assertEquals(today.minus(7, DAY), repository.snapshot().periods.single().end)
        assertEquals(PeriodChange.JOINED, vm.state.value.notice?.change)
    }

    @Test fun editModeTogglesDaysAndUndoesAFillInTwoSteps() = runTest {
        repository.addPeriod(today.minus(12, DAY), today.minus(10, DAY)).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.setEditing(true)
        assertTrue(vm.state.value.editing)
        vm.toggleDay(today.minus(5, DAY)).join()
        assertEquals(today.minus(5, DAY), repository.snapshot().periods.single().end)
        assertEquals(PeriodChange.FILLED, vm.state.value.notice?.change)
        // First Undo: only the filled days go, the tapped day stays.
        vm.undoEdit().join()
        assertEquals(listOf(today.minus(12, DAY) to today.minus(10, DAY), today.minus(5, DAY) to today.minus(5, DAY)),
            repository.snapshot().periods.map { it.start to it.end })
        vm.undoEdit().join()
        assertEquals(listOf(today.minus(12, DAY) to today.minus(10, DAY)), repository.snapshot().periods.map { it.start to it.end })
        assertEquals(false, vm.state.value.notice?.canUndo)
        // A day in the middle: the period ends the day before.
        vm.toggleDay(today.minus(11, DAY)).join()
        assertEquals(today.minus(12, DAY), repository.snapshot().periods.single().end)
        assertEquals(PeriodChange.SHORTENED, vm.state.value.notice?.change)
        vm.setEditing(false)
        assertFalse(vm.state.value.editing)
        assertNull(vm.state.value.notice)
    }

    @Test fun yesToPeriodStartedOpensEditMode() = runTest {
        listOf(150L, 122L, 94L, 66L).forEach { repository.addPeriod(today.minus(it, DAY), today.minus(it - 4, DAY)).getOrThrow() }
        val vm = viewModel()
        vm.refresh().join()
        assertEquals(HomeQuestion.PERIOD_STARTED, vm.state.value.question)
        vm.answer(HomeQuestion.PERIOD_STARTED, true).join()
        assertTrue(vm.state.value.editing)
        assertNull(vm.state.value.question)
    }

    @Test fun savedNoticeIsShownOnlyOnce() = runTest {
        repository.addPeriod(today.minus(2, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.confirmEnd(today.minus(1, DAY)).join()
        assertFalse(vm.state.value.endSavedShown)
        vm.endSavedShown()
        vm.refresh().join()
        assertNotNull(vm.state.value.endSaved)
        assertTrue(vm.state.value.endSavedShown)
    }

    @Test fun theFoldedCardIsRemembered() = runTest {
        val vm = viewModel()
        vm.refresh().join()
        vm.foldCard(true).join()
        val again = viewModel()
        again.refresh().join()
        assertTrue(again.state.value.cardFolded)
    }

    @Test fun anUnusuallyLongPeriodAsksOnceIfItIsOver() = runTest {
        listOf(90L, 62L, 34L).forEach { repository.addPeriod(today.minus(it, DAY), today.minus(it - 4, DAY)).getOrThrow() }
        repository.addPeriod(today.minus(13, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        assertEquals(HomeQuestion.PERIOD_OVER, vm.state.value.question)
        vm.answer(HomeQuestion.PERIOD_OVER, false).join()
        assertNull(vm.state.value.question)
        val again = viewModel()
        again.refresh().join()
        assertNull(again.state.value.question)
    }

    @Test fun cancellingTheEndPickBringsTheQuestionBack() = runTest {
        listOf(90L, 62L, 34L).forEach { repository.addPeriod(today.minus(it, DAY), today.minus(it - 4, DAY)).getOrThrow() }
        repository.addPeriod(today.minus(13, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.answer(HomeQuestion.PERIOD_OVER, true).join()
        assertNull(vm.state.value.question)
        vm.cancelEndPick()
        vm.refresh().join()
        assertEquals(HomeQuestion.PERIOD_OVER, vm.state.value.question)
    }

    @Test fun yesToPeriodOverPicksItsLastDay() = runTest {
        listOf(90L, 62L, 34L).forEach { repository.addPeriod(today.minus(it, DAY), today.minus(it - 4, DAY)).getOrThrow() }
        repository.addPeriod(today.minus(13, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.answer(HomeQuestion.PERIOD_OVER, true).join()
        val id = repository.snapshot().periods.single { it.start == today.minus(13, DAY) }.id
        assertEquals(id, vm.state.value.endPick)
        vm.pickEnd(today.minus(8, DAY)).join()
        assertEquals(today.minus(8, DAY), repository.snapshot().periods.single { it.id == id }.end)
        assertNull(vm.state.value.endPick)
        vm.undoEdit().join()
        assertNull(repository.snapshot().periods.single { it.id == id }.end)
    }

    @Test fun todayUsesStoredSituation() = runTest {
        repository.updateSituation(org.freeperiod.engine.Situation(phase = org.freeperiod.engine.LifePhase.MENOPAUSE))
        val vm = viewModel()
        vm.refresh().join()
        assertTrue(vm.state.value.prediction is org.freeperiod.engine.PredictionState.Menopause)
    }
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun resetMain() { models.clear(); Dispatchers.resetMain() }

    private fun viewModel(clock: () -> LocalDate = { today }) = TodayViewModel(repository,
        SettingsStore(ApplicationProvider.getApplicationContext<Context>()), clock).also { models.put("today", it) }

    @Test fun calendarMarksLikelyAndPossiblePeriodDaysForTheNextPeriods() {
        val all = todayFixture("regular").days
        // The next two periods exactly; later ones go on (August, four cycles ahead, still has some).
        assertTrue(all.any { (day, marks) -> day >= LocalDate(2026, 8, 1) && day < LocalDate(2026, 9, 1) && (marks.predicted || marks.possible) })
        val days = all.filterKeys { it < LocalDate(2026, 6, 10) }
        fun day(month: Int, day: Int) = LocalDate(2026, month, day)
        assertEquals((29..30).map { day(4, it) } + (1..3).map { day(5, it) } + (27..31).map { day(5, it) },
            days.filterValues { it.predicted }.keys.sorted())
        assertEquals(listOf(day(4, 28), day(5, 4), day(5, 26), day(6, 1)), days.filterValues { it.possible }.keys.sorted())
    }

    @Test fun todayRecomputesOnResume() = runTest {
        repository.addPeriod(today.minus(10, DAY), today.minus(6, DAY)).getOrThrow()
        var date = today
        val vm = viewModel { date }
        vm.refresh().join()
        assertEquals(11, vm.state.value.cycleDay)
        date = today.plus(1, DAY)
        vm.onResume().join()
        assertEquals(12, vm.state.value.cycleDay)
        assertTrue(vm.state.value.days[date]!!.today)
        assertFalse(vm.state.value.days[today]!!.today)
    }

    @Test fun startPeriodTodayCreatesPeriod() = runTest {
        val vm = viewModel()
        vm.startPeriodToday().join()
        assertEquals(today, repository.snapshot().periods.single().start)
        assertNull(repository.snapshot().periods.single().end)
        assertEquals(PeriodChange.NEW, vm.state.value.notice?.change)
        vm.undoEdit().join()
        assertTrue(repository.snapshot().periods.isEmpty())
    }

    @Test fun aStartedPeriodStaysOpenOnTheFollowingDaysUntilEnded() = runTest {
        var now = today
        val vm = viewModel { now }
        vm.startPeriodToday().join()
        now = today.plus(3, DAY)
        vm.refresh().join()
        val state = vm.state.value
        assertNotNull(state.ongoingPeriodId)
        assertEquals(4, state.periodDay)
        assertTrue((0..3).all { state.days[today.plus(it, DAY)]!!.period })
        assertNull(repository.snapshot().periods.single().end)
    }

    @Test fun startPeriodTodayFillsInAfterARecentStart() = runTest {
        repository.addPeriod(today.minus(4, DAY), today.minus(3, DAY)).getOrThrow()
        val vm = viewModel()
        vm.startPeriodToday().join()
        assertEquals(today.minus(4, DAY) to null, repository.snapshot().periods.single().let { it.start to it.end })
        assertEquals(PeriodChange.FILLED, vm.state.value.notice?.change)
    }

    @Test fun endTodaySavesYesterdayAndUndoReopensTheSamePeriod() = runTest {
        repository.addPeriod(today.minus(2, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        assertEquals(today.minus(1, DAY), vm.state.value.periodEndForToday)
        vm.confirmEnd(vm.state.value.periodEndForToday!!).join()
        assertEquals(today.minus(1, DAY), repository.snapshot().periods.single().end)
        val receipt = requireNotNull(vm.state.value.endSaved)
        vm.undoPeriodEnd(receipt).join()
        assertNull(repository.snapshot().periods.single().end)
        assertNull(vm.state.value.endSaved)
    }

    @Test fun startAfterEndingTodayOrYesterdayContinuesThatPeriod() = runTest {
        val vm = viewModel()
        vm.startPeriodToday().join()
        vm.confirmEnd(today).join()
        vm.startPeriodToday().join()
        assertNull(vm.state.value.error)
        assertEquals(org.freeperiod.engine.Period(repository.snapshot().periods.single().id, today, null), repository.snapshot().periods.single())
        repository.addPeriod(today.minus(40, DAY), today.minus(36, DAY)).getOrThrow()
        val earlier = repository.snapshot().periods.single { it.start == today }
        repository.updatePeriod(earlier.copy(start = today.minus(3, DAY), end = today.minus(1, DAY))).getOrThrow()
        vm.startPeriodToday().join()
        assertEquals(2, repository.snapshot().periods.size)
        assertNull(repository.snapshot().periods.single { it.start == today.minus(3, DAY) }.end)
    }

    @Test fun sameDayEndKeepsTheStartDate() = runTest {
        val vm = viewModel()
        vm.startPeriodToday().join()
        assertEquals(today, vm.state.value.periodEndForToday)
        vm.confirmEnd(today).join()
        assertEquals(today, repository.snapshot().periods.single().end)
    }

    @Test fun undoDoesNotOverwriteASubsequentEdit() = runTest {
        repository.addPeriod(today.minus(3, DAY), null).getOrThrow()
        val vm = viewModel()
        vm.refresh().join()
        vm.confirmEnd(today.minus(1, DAY)).join()
        val receipt = requireNotNull(vm.state.value.endSaved)
        repository.updatePeriod(receipt.after.copy(end = today.minus(2, DAY))).getOrThrow()
        vm.undoPeriodEnd(receipt).join()
        assertEquals(today.minus(2, DAY), repository.snapshot().periods.single().end)
        assertNotNull(vm.state.value.error)
    }

    @Test fun changingMonthPreservesIndependentMarks() = runTest {
        repository.addPeriod(today.minus(2, DAY), null).getOrThrow()
        repository.saveDayLog(org.freeperiod.engine.DayLog(today, mood = org.freeperiod.engine.Mood.GOOD))
        val vm = viewModel()
        vm.refresh().join()
        val marks = vm.state.value.days[today]!!
        assertTrue(marks.period && marks.logged && marks.today)
        vm.showMonth(YearMonth(2026, 3)).join()
        assertTrue(vm.state.value.days[LocalDate(2026, 3, 31)] != null)
        assertTrue(vm.state.value.days[today]!!.period)
        assertEquals(YearMonth(2026, 3), vm.state.value.month)
    }

    @Test fun pausePredictionsPersistsDomainSetting() = runTest {
        val vm = viewModel()
        vm.pausePredictions().join()
        assertTrue(repository.snapshot().settings.predictionsPaused)
    }
}
