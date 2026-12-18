package org.freeperiod.app.ui.day

import androidx.compose.runtime.mutableStateOf
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.freeperiod.app.R
import org.freeperiod.engine.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class DayEntrySheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun setHostTheme() { compose.activity.setTheme(R.style.Theme_FreePeriod) }
    private val today = LocalDate(2026, 4, 12)

    @Test fun allDischargeChoicesShowAndTappingASelectedValueAfterSwitchingPicksOne() {
        val state = mutableStateOf(DayEntryUiState(today, today, loading = false,
            log = DayLog(today, discharge = setOf(Discharge.CREAMY, Discharge.UNUSUAL)),
            customCategories = listOf(CustomCategory(1, "Discharge", "builtin:discharge", 0, false, singleChoice = true)),
            overrides = listOf(UiOverride("category:discharge", false, -1))))
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(state.value, DayEntryActions(discharge = { value ->
                val current = state.value
                state.value = current.copy(log = EntrySelection.builtIn(current.log, "discharge", value?.name,
                    current.tags, current.customCategories))
            }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Discharge").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Creamy") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("Unusual").assertIsSelected()
        compose.onNode(hasText("Creamy") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Creamy") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("Unusual").assertIsNotSelected()
        assertEquals(setOf(Discharge.CREAMY), state.value.log.discharge)
    }

    @Test fun customCategoryShowsInEntry() {
        val category = CustomCategory(5, "Movement", "energetic", -1, false)
        var selected: Long? = null
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, tags = listOf(Tag(7, "Walk", categoryId = 5, iconKey = "energetic")),
                loading = false, customCategories = listOf(category)), DayEntryActions(tag = { selected = it }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Movement").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Walk").performClick()
        assertEquals(7L, selected)
    }

    @Test fun ttcOffersOvulationTestAndRegularDoesNot() {
        val state = mutableStateOf(DayEntryUiState(today, today, loading = false,
            situation = Situation(phase = LifePhase.TRYING_TO_CONCEIVE),
            overrides = listOf(UiOverride("category:ovulation_test", false, -1))))
        var selected: OvulationTest? = null
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(state.value, DayEntryActions(ovulationTest = { selected = it }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Positive").performClick()
        assertEquals(OvulationTest.POSITIVE, selected)
        state.value = state.value.copy(situation = Situation(), overrides = emptyList())
        compose.waitForIdle()
        compose.onNodeWithText("Ovulation test").assertDoesNotExist()
    }

    @Test fun futureChipsAreDisabledAndOverlapIsText() {
        val state = DayEntryUiState(today.plus(1, DAY), today, loading = false, error = DayEntryError.OVERLAP)
        compose.setContent { FreePeriodTheme { DayEntrySheet(state, DayEntryActions(), {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Light").assertIsNotEnabled()
        compose.onNodeWithText("This overlaps another period.").assertExists()
    }

    @Test fun flowChipHasLabelAndCallsAction() {
        var selected: FlowLevel? = null
        compose.setContent {
            FreePeriodTheme {
                DayEntrySheet(DayEntryUiState(today, today, loading = false),
                    DayEntryActions(flow = { selected = it }), {}, {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Light").performClick()
        assertEquals(FlowLevel.LIGHT, selected)
    }

    @Test fun emptyDayOutsideAPeriodShowsNoBleedingWithoutSavingIt() {
        var selected: FlowLevel? = FlowLevel.HEAVY
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false), DayEntryActions(flow = { selected = it }), {}, {})
        } }
        compose.waitForIdle()
        val none = compose.onAllNodes(hasText("None") and isSelectable())[0]
        none.assertIsSelected()
        assertEquals(FlowLevel.HEAVY, selected)
        // Tapping it stores the answer instead of clearing it.
        none.performClick()
        assertEquals(FlowLevel.NONE, selected)
    }

    @Test fun oneSwitchMarksAndUnmarksThePeriodDay() {
        val values = mutableListOf<Boolean>()
        val state = mutableStateOf(DayEntryUiState(today, today, loading = false))
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(state.value, DayEntryActions(periodDay = { values += it; state.value = state.value.copy(periodDay = it) }), {}, {})
        } }
        compose.waitForIdle()
        val switch = compose.onNode(hasText("Period on this day") and isToggleable())
        switch.assertIsOff()
        // The old pair of switches is gone.
        compose.onNodeWithText("Period started on this day").assertDoesNotExist()
        compose.onNodeWithText("Period ended on this day").assertDoesNotExist()
        switch.performClick()
        switch.assertIsOn()
        switch.performClick()
        assertEquals(listOf(true, false), values)
    }

    @Test fun periodSwitchIsDisabledOnAFutureDay() {
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today.plus(1, DAY), today, loading = false), DayEntryActions(), {}, {})
        } }
        compose.waitForIdle()
        compose.onNode(hasText("Period on this day") and isToggleable()).assertIsNotEnabled()
    }

    @Test fun periodDayHasNoPreselectedBleeding() {
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false, periodDay = true), DayEntryActions(), {}, {})
        } }
        compose.waitForIdle()
        compose.onAllNodes(hasText("None") and isSelectable())[0].assertIsNotSelected()
    }

    @Test fun customizeCategoriesIsOneTapAway() {
        var opened = 0
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false), DayEntryActions(), {}, {}, onCustomize = { opened++ })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Customize categories").performClick()
        assertEquals(1, opened)
    }

    @Test fun appetiteAndSexDriveAreCollapsibleChoicesOnceShown() {
        var level: Pair<String, String?>? = null
        val shown = listOf(UiOverride("category:appetite", false, 4), UiOverride("category:libido", false, 6))
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false, overrides = shown),
                DayEntryActions(level = { field, name -> level = field to name }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Appetite"))
        compose.onNode(hasText("Appetite")).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("A lot") and isSelectable())
        compose.onNode(hasText("A lot") and isSelectable()).performClick()
        assertEquals("appetite" to "HIGH", level)
        compose.onNode(hasText("Appetite")).performClick()
        compose.onAllNodes(hasText("A lot") and isSelectable()).assertCountEquals(0)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sex drive"))
        compose.onNode(hasText("Sex drive")).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("High") and isSelectable())
        compose.onNode(hasText("High") and isSelectable()).performClick()
        assertEquals("libido" to "HIGH", level)
    }

    @Test fun noteAutosavesAndPreviews() {
        var saved = ""
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false),
                DayEntryActions(note = { saved = it }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText("Note"))
        compose.onNodeWithText("Note").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("entry-note").performTextInput("A calm day with time outside and friends")
        compose.waitForIdle()
        assertEquals("A calm day with time outside and friends", saved)
        compose.onNodeWithText("Note").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("entry-note").assertDoesNotExist()
        compose.onNodeWithText("A calm day with time outside and").assertExists()
    }

    @Test fun openingTheNoteFocusesItWithoutJumpingToTheEnd() {
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false), DayEntryActions(), {}, {})
        } }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText("Note"))
        compose.onNodeWithText("Note").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("entry-note").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithText("Note").assertIsDisplayed()
    }

    @Test fun selectedMoodHasSelectedSemanticsAndCanBeCleared() {
        val state = mutableStateOf(DayEntryUiState(today, today, log = DayLog(today, mood = Mood.GOOD), loading = false))
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(state.value, DayEntryActions(mood = {
                state.value = state.value.copy(log = state.value.log.copy(mood = it))
            }), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Good").assertIsSelected().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Good").assertIsNotSelected()
    }

    @Test fun clearSnackbarUndoRestoresFullLog() {
        val log = DayLog(today, mood = Mood.GOOD, note = "Test", tagIds = setOf(1))
        val state = mutableStateOf(DayEntryUiState(today, today, log, listOf(Tag(1, "Travel")), loading = false))
        val events = Channel<DayEntryEvent>(Channel.UNLIMITED)
        val flow = events.receiveAsFlow()
        compose.setContent {
            FreePeriodTheme {
                DayEntrySheet(state.value, DayEntryActions(clear = {
                    state.value = state.value.copy(log = DayLog(today))
                    events.trySend(DayEntryEvent.Cleared(log))
                }, undo = { state.value = state.value.copy(log = it) }), {}, {}, flow)
            }
        }
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText("Clear day"))
        compose.onNodeWithText("Clear day").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(log, state.value.log)
    }

    // Crash in 1.6.0-1.6.3: an own category without items (new, or all items archived) crashed when opened.
    @Test fun ownCategoryWithoutItemsOpensWithoutCrash() {
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false,
                customCategories = listOf(CustomCategory(5, "Movement", "energetic", -1, false))), DayEntryActions(), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Movement").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Movement").assertExists()
    }

    // Crash in 1.6.0-1.6.3: a shown category whose items are all switched off crashed the whole sheet.
    @Test fun categoryWithAllItemsSwitchedOffShowsWithoutCrash() {
        val hidden = Mood.entries.map { UiOverride("item:mood:${it.name}", true, 0) }
        compose.setContent { FreePeriodTheme {
            DayEntrySheet(DayEntryUiState(today, today, loading = false, overrides = hidden), DayEntryActions(), {}, {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Mood").assertExists()
    }
}
