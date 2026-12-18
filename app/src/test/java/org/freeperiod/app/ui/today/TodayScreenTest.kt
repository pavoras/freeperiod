package org.freeperiod.app.ui.today

import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.freeperiod.engine.Period
import org.freeperiod.engine.PeriodChange
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class TodayScreenTest {
    @get:Rule val compose = createComposeRule()
    private val initial = todayFixture("ongoing")
    private val before = Period(4, LocalDate(2026, 4, 10), null)
    private val receipt = PeriodEndReceipt(before, before.copy(end = LocalDate(2026, 4, 11)))

    @Test fun estimateInfoOpensSharedDisclaimerAndCanBeDismissed() {
        compose.setContent { FreePeriodTheme {
            TodayScreen(todayFixture("fertile"), {}, {}, {}, {}, {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("About this calendar estimate").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Not a medical device").assertIsDisplayed()
        compose.onNodeWithText("Free\u2060Period is not a medical device.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Got it").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Not a medical device").assertDoesNotExist()
    }

    @Test fun swipingSwitchesToTheRingAndTheDotsSwitchBack() {
        var ring: Boolean? = null
        compose.setContent { FreePeriodTheme { TodayScreen(todayFixture("regular"), {}, {}, {}, {}, {}, {}, onRingChange = { ring = it }) } }
        compose.waitForIdle()
        compose.onNodeWithText("Next period likely", substring = true).assertDoesNotExist()
        // Over the calendar, which scrolls vertically: a horizontal swipe still changes the view.
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("Next period likely", substring = true).assertIsDisplayed()
        assertEquals(true, ring)
        compose.onNodeWithContentDescription("Calendar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Next period likely", substring = true).assertDoesNotExist()
    }

    @Test fun theBigNumberAndTheRingNumberBringBackToday() {
        var jumps = 0
        compose.setContent { FreePeriodTheme { TodayScreen(todayFixture("regular"), {}, {}, {}, {}, {}, {}, onJumpToToday = { jumps++ }) } }
        compose.waitForIdle()
        compose.onNodeWithText("Cycle day").performClick()
        assertEquals(1, jumps)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher("jump to today") {
            it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == "Show today in the calendar"
        }).performClick()
        compose.waitForIdle()
        assertEquals(2, jumps)
        compose.onNodeWithText("Next period likely", substring = true).assertDoesNotExist()
    }

    @Test fun windowIsExplainedInTheLegendNotInTheCard() {
        val state = todayFixture("fertile", LocalDate(2026, 4, 6))
        compose.setContent { FreePeriodTheme { TodayScreen(state, {}, {}, {}, {}, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Higher chance of pregnancy: ", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Higher chance of pregnancy").assertIsDisplayed()
        compose.onNodeWithContentDescription("About this calendar estimate").assertIsDisplayed()
    }

    @Test fun cardLeavesTheRangeToTheTimelineAndTheBasisToHistory() {
        compose.setContent { FreePeriodTheme { TodayScreen(todayFixture("regular"), {}, {}, {}, {}, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Next period likely", substring = true).assertDoesNotExist()
        compose.onNodeWithText("based on your last", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Likely").assertIsDisplayed()
    }

    @Test fun endingSavesImmediatelyThenUndoUsesTheSavedReceipt() {
        val state = mutableStateOf(initial)
        var ended: LocalDate? = null
        var undone: PeriodEndReceipt? = null
        compose.setContent { FreePeriodTheme {
            TodayScreen(state.value, {}, {
                ended = it
                state.value = state.value.copy(ongoingPeriodId = null, periodEndForToday = null, endSaved = receipt)
            }, {}, {}, {}, {}, onUndoEnd = { undone = it })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Period ended").performClick()
        compose.waitForIdle()
        assertEquals(receipt.after.end, ended)
        compose.onNodeWithText("Saved: last bleeding day 11 April").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(receipt, undone)
    }

    @Test fun endingAgainAfterUndoShowsANewSnackbar() {
        val state = mutableStateOf(initial.copy(endSaved = receipt))
        compose.setContent { FreePeriodTheme {
            TodayScreen(state.value, {}, {}, {}, {}, {}, {}, onUndoEnd = {
                state.value = state.value.copy(endSaved = null)
            })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        compose.runOnIdle { state.value = state.value.copy(endSaved = receipt) }
        compose.waitForIdle()
        compose.onNodeWithText("Undo").assertExists()
    }

    @Test fun aSavedNoticeAlreadyShownDoesNotComeBack() {
        compose.setContent { FreePeriodTheme {
            TodayScreen(initial.copy(endSaved = receipt, endSavedShown = true), {}, {}, {}, {}, {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test fun editOpensTheSavedBleedingDay() {
        var selected: LocalDate? = null
        compose.setContent { FreePeriodTheme {
            TodayScreen(initial.copy(endSaved = receipt), {}, {}, { selected = it }, {}, {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Edit").performClick()
        compose.waitForIdle()
        assertEquals(receipt.after.end, selected)
    }

    @Test fun aSuccessfulStartProducesExactlyOneHaptic() {
        val state = mutableStateOf(todayFixture("regular"))
        var haptics = 0
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { haptics++ }
        }
        compose.setContent { CompositionLocalProvider(LocalHapticFeedback provides feedback) {
            FreePeriodTheme {
                TodayScreen(state.value, { state.value = state.value.copy(startedPeriodId = 42) }, {}, {}, {}, {}, {})
            }
        } }
        compose.waitForIdle()
        assertEquals(0, haptics)
        compose.onNodeWithText("Period started").performClick()
        compose.waitForIdle()
        assertEquals(1, haptics)
        compose.runOnIdle { state.value = state.value.copy(writing = true) }
        compose.waitForIdle()
        assertEquals(1, haptics)
    }

    @Test fun thePencilTurnsOnEditModeWhereTapsMarkDaysInsteadOfOpeningThem() {
        val state = mutableStateOf(todayFixture("regular"))
        val opened = mutableListOf<LocalDate>()
        val toggled = mutableListOf<LocalDate>()
        var undos = 0
        compose.setContent { FreePeriodTheme {
            TodayScreen(state.value, {}, {}, { opened += it }, {}, {}, {}, handlers = TodayHandlers(
                onEditing = { state.value = state.value.copy(editing = it, notice = null) },
                onToggleDay = { toggled += it }, onUndoEdit = { undos++ }))
        } }
        compose.waitForIdle()
        val day = SemanticsMatcher("8 April") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("8 April 2026") } == true }
        compose.onNode(day).performClick()
        assertEquals(listOf(LocalDate(2026, 4, 8)), opened)
        compose.onNodeWithTag("edit-bar").assertDoesNotExist()

        compose.onNodeWithTag("edit-periods").assertContentDescriptionEquals("Edit period days").performClick()
        compose.onNodeWithTag("edit-bar").assertIsDisplayed()
        compose.onNodeWithText("Tap days to mark or unmark your period.").assertExists()
        val label = compose.onNode(day).fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertTrue(label, label == "Mark as period day" || label == "Remove period day")
        compose.onNode(day).performClick()
        assertEquals(listOf(LocalDate(2026, 4, 8)), toggled)
        assertEquals(1, opened.size)

        state.value = state.value.copy(notice = EditNotice(1, PeriodChange.FILLED, canUndo = true))
        compose.waitForIdle()
        compose.onNodeWithText("Days in between filled in.").assertExists()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(1, undos)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("edit-bar").assertDoesNotExist()
        assertFalse(state.value.editing)
    }

    @Test fun aChangeOutsideEditModeOffersUndoInASnackbar() {
        val state = mutableStateOf(todayFixture("regular"))
        var undos = 0
        compose.setContent { FreePeriodTheme {
            TodayScreen(state.value, {}, {}, {}, {}, {}, {}, handlers = TodayHandlers(onUndoEdit = { undos++ }))
        } }
        compose.waitForIdle()
        state.value = state.value.copy(notice = EditNotice(1, PeriodChange.NEW, canUndo = true))
        compose.waitForIdle()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(1, undos)
    }
}
