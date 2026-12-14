package org.freeperiod.app.ui.onboarding

import android.os.Bundle
import android.os.Parcel
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.app.data.DatabaseTest
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.daysBetween
import org.freeperiod.engine.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingViewModelTest : DatabaseTest() {
    @get:Rule val temporary = TemporaryFolder()
    private val models = ViewModelStore()
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsStore
    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "settings.preferences_pb") })
    }
    @After fun cleanup() = runBlocking { models.clear(); scope.coroutineContext[Job]!!.cancelAndJoin(); Dispatchers.resetMain() }
    private fun model(handle: SavedStateHandle = SavedStateHandle()) = OnboardingViewModel(repository, settings, { today }, handle).also { models.put("onboarding", it) }
    @Suppress("DEPRECATION")
    @Test fun onboardingStateSurvivesRecreation() = runTest {
        val handle = SavedStateHandle()
        val vm = model(handle)
        vm.setPhase(LifePhase.PERIMENOPAUSE); vm.setMethod(Method.PILL_COMBINED)
        vm.setPillRhythm("24", "4"); vm.setPackStart("2026-04-01")
        vm.markRange(today.minus(8, DAY), today.minus(4, DAY))
        vm.setTypicalLength("29"); vm.setPeriodReminder(true)
        vm.next(); vm.next()
        val parcel = Parcel.obtain()
        val restored: Bundle = try {
            parcel.writeBundle(requireNotNull(handle.get<Bundle>("draft")))
            parcel.setDataPosition(0)
            requireNotNull(parcel.readBundle(javaClass.classLoader))
        } finally { parcel.recycle() }
        models.clear()
        val recreated = model(SavedStateHandle(mapOf("draft" to restored)))
        assertEquals(vm.state.value.copy(busy = false, message = null), recreated.state.value)
        assertFalse(recreated.state.value.unknown)
    }
    @Test fun tapToggleSplitsBlock() = runTest {
        val vm = model()
        vm.markRange(today.minus(6, DAY), today.minus(2, DAY))
        vm.toggleDay(today.minus(4, DAY))
        val lengths = vm.state.value.draftPeriods.map { (daysBetween(it.start, requireNotNull(it.end)) + 1).toInt() }
        assertEquals(listOf(2, 2), lengths)
    }
    @Test fun importedPeriodsShowAndStayAsTheyAre() = runTest {
        // An import from another app saves periods while setup is open.
        repository.addPeriods(listOf(Period(0, today.minus(10, DAY), today.minus(6, DAY))))
        val vm = model()
        vm.state.first { it.existingPeriods.isNotEmpty() }
        assertTrue(vm.state.value.saved(today.minus(8, DAY)))
        assertFalse(vm.state.value.saved(today.minus(5, DAY)))
        vm.toggleDay(today.minus(8, DAY))
        assertTrue(vm.state.value.selectedDays.isEmpty())
        // A range across the saved period stays one drafted period; it overlaps and is skipped with the usual notice.
        vm.markRange(today.minus(7, DAY), today.minus(4, DAY))
        assertEquals(4, vm.state.value.selectedDays.size)
        // A day marked before the import can still be unmarked.
        vm.toggleDay(today.minus(7, DAY))
        assertEquals(3, vm.state.value.selectedDays.size)
        vm.setUnknown(true)
        vm.finish().join()
        assertEquals(1, vm.state.value.skippedPeriods)
        assertEquals(listOf(today.minus(10, DAY)), repository.snapshot().periods.map { it.start })
    }
    @Test fun dragAcrossMonths() = runTest {
        val vm = model()
        vm.markRange(LocalDate(2026, 3, 29), LocalDate(2026, 4, 3))
        assertEquals(6, vm.state.value.selectedDays.size)
        assertEquals(LocalDate(2026, 3, 29), vm.state.value.draftPeriods.single().start)
        assertEquals(LocalDate(2026, 4, 3), vm.state.value.draftPeriods.single().end)
    }
    @Test fun stillOngoingCreatesOpenPeriod() = runTest {
        val vm = model(); vm.markRange(today.minus(2, DAY), today)
        vm.finish().join()
        assertFalse(settings.settings.first().onboardingDone)
        assertTrue(vm.state.value.askOngoing)
        vm.setOngoing(true); vm.finish().join()
        assertNull(repository.snapshot().periods.single().end)
        assertTrue(settings.settings.first().onboardingDone)
    }
    @Test fun overlapMergesNotDuplicates() = runTest {
        repository.addPeriod(today.minus(8, DAY), today.minus(4, DAY)).getOrThrow()
        val vm = model(); vm.markRange(today.minus(6, DAY), today.minus(2, DAY))
        vm.finish().join()
        assertEquals(1, repository.snapshot().periods.size)
        assertEquals(1, vm.state.value.skippedPeriods)
        assertFalse(settings.settings.first().onboardingDone)
        vm.finish().join()
        assertTrue(settings.settings.first().onboardingDone)
        assertEquals(1, repository.snapshot().periods.size)
    }
    @Test fun ongoingAnswerSurvivesMidnight() = runTest {
        var date = today
        val vm = OnboardingViewModel(repository, settings, { date }, SavedStateHandle()).also { models.put("onboarding", it) }
        vm.markRange(today.minus(2, DAY), today); vm.setOngoing(true)
        date = today.plus(1, DAY)
        vm.onResume().join(); vm.finish().join()
        assertNull(repository.snapshot().periods.single().end)
    }
    @Test fun trackingChoicesBecomeDayEntrySettings() = runTest {
        val vm = model()
        assertTrue("mood" in vm.state.value.tracked)
        assertFalse("appetite" in vm.state.value.tracked)
        vm.setTracked("appetite", true)
        vm.setTracked("sex", false)
        vm.finish().join()
        val overrides = repository.snapshot().overrides.associate { it.key to it.hidden }
        assertEquals(mapOf("category:appetite" to false, "category:sex" to true), overrides)
    }

    @Test fun cycleLengthHiddenWithEligibleCycle() = runTest {
        val vm = model()
        vm.markRange(today.minus(35, DAY), today.minus(31, DAY))
        vm.markRange(today.minus(7, DAY), today.minus(3, DAY))
        assertTrue(vm.state.value.hideCycleLength)
        repeat(4) { vm.next() }
        assertEquals(5, vm.state.value.page)
    }
    @Test fun unknownIsNotPreselectedAndInvalidLengthNeverCommits() = runTest {
        val vm = model()
        assertFalse(vm.state.value.unknown)
        vm.markRange(today.minus(8, DAY), today.minus(4, DAY))
        vm.setTypicalLength("14"); vm.finish().join()
        assertTrue(repository.snapshot().periods.isEmpty())
        assertFalse(settings.settings.first().onboardingDone)
    }
    @Test fun allStepsAreSkippableAndRemindersStayOff() = runTest {
        val vm = model()
        repeat(7) { vm.skip().join() }
        assertTrue(settings.settings.first().onboardingDone)
        assertTrue(repository.snapshot().periods.isEmpty())
        assertTrue(repository.snapshot().reminders.none { it.enabled })
        assertTrue(repository.snapshot().situation.fertileWindowEnabled)
    }
    @Test fun backupImportFinishesWithoutOverwritingRestoredSettings() = runTest {
        val vm = model()
        vm.setPhase(LifePhase.REGULAR)
        repository.updateSituation(Situation(LifePhase.MENOPAUSE))
        repository.updateDomainSettings(org.freeperiod.engine.backup.BackupSettings(31, true))
        val restored = repository.snapshot()
        vm.finishRestoredBackup().join()
        assertEquals(restored, repository.snapshot())
        assertTrue(settings.settings.first().onboardingDone)
    }
}
