package org.freeperiod.app.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.freeperiod.engine.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class SituationScreenTest {
    @get:Rule val compose = createComposeRule()
    @Test fun estimateSwitchCanBeReenabledAndIsHiddenForIncompatibleSituations() {
        val situation = mutableStateOf(Situation())
        val label = "Show days with a higher chance of pregnancy"
        compose.setContent { FreePeriodTheme {
            SituationScreen(situation.value, LocalDate(2026, 4, 12), { situation.value = it }, {}, {})
        } }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
            .performScrollToNode(hasContentDescription(label))
        compose.onNodeWithContentDescription(label).assertIsOn().performClick()
        compose.waitForIdle()
        assertFalse(situation.value.fertileWindowEnabled)
        compose.onNodeWithContentDescription(label).assertIsOff().performClick()
        compose.waitForIdle()
        assertTrue(situation.value.fertileWindowEnabled)
        compose.runOnIdle { situation.value = situation.value.copy(method = Method.IUD_HORMONAL) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
        compose.runOnIdle { situation.value = situation.value.copy(method = Method.NONE, phase = LifePhase.PREGNANT) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
    }

    @Test fun methodOffersReminderWithoutEnablingIt() {
        val situation = mutableStateOf(Situation())
        var draft: Reminder? = null
        compose.setContent { FreePeriodTheme {
            SituationScreen(situation.value, LocalDate(2026, 4, 12), { situation.value = it }, {}, { draft = it })
        } }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText("Method"))
        compose.onNodeWithText("Method").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Mini-pill").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Add a method reminder?").assertExists()
        assertNull(draft)
        compose.onNodeWithText("Add reminder").performClick()
        compose.waitForIdle()
        assertFalse(requireNotNull(draft).enabled)
        assertEquals(Recurrence.Daily, draft!!.recurrence)
    }

    private fun history(cycle: Long, today: LocalDate) = BackupData(
        periods = (0..3).map { i -> today.minus(7 + i * cycle, DateTimeUnit.DAY).let { Period(i + 1L, it, it.plus(4, DateTimeUnit.DAY)) } },
        dayLogs = emptyList(), tags = emptyList(), settings = BackupSettings(null, false))

    @Test fun shortCycleHintOnlyWhenTheSwitchIsOnAndTheCyclesAreTooShort() {
        val today = LocalDate(2026, 4, 12)
        assertTrue(pregnancyChanceHiddenByShortCycles(history(16, today), Situation(), today))
        assertTrue(pregnancyChanceHiddenByShortCycles(history(20, today), Situation(), today))
        assertFalse(pregnancyChanceHiddenByShortCycles(history(21, today), Situation(), today))
        assertFalse(pregnancyChanceHiddenByShortCycles(history(28, today), Situation(), today))
        assertFalse(pregnancyChanceHiddenByShortCycles(history(16, today), Situation(fertileWindowEnabled = false), today))
        assertFalse(pregnancyChanceHiddenByShortCycles(history(16, today), Situation(method = Method.PILL_PROGESTIN), today))
        val paused = history(16, today).let { it.copy(settings = it.settings.copy(predictionsPaused = true)) }
        assertFalse(pregnancyChanceHiddenByShortCycles(paused, Situation(), today))
    }

    @Test fun shortCycleHintIsShownUnderTheSwitch() {
        val hint = "Hidden for now: your cycles are too short for a calendar estimate."
        val short = mutableStateOf(true)
        compose.setContent { FreePeriodTheme {
            SituationScreen(Situation(), LocalDate(2026, 4, 12), {}, {}, {}, shortCycles = short.value)
        } }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText(hint))
        compose.onNodeWithText(hint).assertExists()
        compose.runOnIdle { short.value = false }
        compose.waitForIdle()
        compose.onNodeWithText(hint).assertDoesNotExist()
    }
}
