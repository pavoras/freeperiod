package org.freeperiod.app.ui.day

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.freeperiod.app.R
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class DayEntrySheetFrameTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun setHostTheme() { compose.activity.setTheme(R.style.Theme_FreePeriod) }

    private var dismissed = 0

    private fun showSheet() {
        compose.setContent { FreePeriodTheme {
            DayEntrySheetFrame({ dismissed++ }) {
                val close = LocalSheetClose.current
                LazyColumn(Modifier.testTag("entry")) {
                    item { TextButton(onClick = { close?.invoke() }, Modifier.testTag("close")) { Text("X") } }
                    items(80) { Text("Row $it", Modifier.testTag("row$it")) }
                }
            }
        } }
        compose.waitForIdle()
    }

    /** Drags down by half the screen from [startY] (window pixels) in the middle of the screen width. */
    private fun dragDownFrom(startY: Float) {
        val root = compose.onNodeWithTag("entry").fetchSemanticsNode()
        val left = root.boundsInWindow.left
        compose.onNodeWithTag("entry").performTouchInput {
            val x = width / 2f
            val y = startY - root.boundsInWindow.top
            swipe(Offset(x, y), Offset(x, y + 1200f), durationMillis = 400)
        }
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertTrue(left >= 0f)
    }

    private val screen get() = compose.activity.window.decorView.height.toFloat()

    @Test fun dragFromTheLowerPartNeverCloses() {
        showSheet()
        // The entry is at the top, yet a pull from the middle of the screen stays a scroll.
        dragDownFrom(screen * 0.5f)
        assertEquals(0, dismissed)
        compose.onNodeWithTag("row0").assertExists()
        dragDownFrom(screen * 0.3f)
        assertEquals(0, dismissed)
    }

    @Test fun dragFromTheUpperQuarterCloses() {
        showSheet()
        val top = compose.onNodeWithTag("entry").fetchSemanticsNode().boundsInWindow.top
        assertTrue("entry starts in the upper quarter", top + 20f < screen * 0.25f)
        dragDownFrom(top + 20f)
        assertEquals(1, dismissed)
        assertSheetGone()
    }

    /** The sheet (with its scrim and dialog window) is gone right after its slide, so the page below takes taps. */
    private fun assertSheetGone() {
        compose.onNodeWithTag("entry").assertDoesNotExist()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test fun closeSlidesOutInOneGoAndDismissesAtOnce() {
        compose.mainClock.autoAdvance = true
        showSheet()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("close").performClick()
        compose.mainClock.advanceTimeByFrame()
        // The page change starts with the slide, not after it.
        assertEquals(1, dismissed)
        compose.onNodeWithTag("entry").assertExists()
        compose.mainClock.advanceTimeBy(SHEET_CLOSE_MILLIS + 50L)
        compose.waitForIdle()
        assertSheetGone()
        compose.onNodeWithTag("close").assertDoesNotExist()
        assertEquals(1, dismissed)
    }

    @Test fun backClosesLikeTheX() {
        showSheet()
        androidx.test.espresso.Espresso.pressBack()
        compose.mainClock.advanceTimeBy(SHEET_CLOSE_MILLIS + 50L)
        compose.waitForIdle()
        assertEquals(1, dismissed)
        assertSheetGone()
    }

    @Test fun scrollingInsideStillWorks() {
        showSheet()
        compose.onNodeWithTag("entry").performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.4f) }
        compose.waitForIdle()
        compose.onNodeWithTag("row0").assertDoesNotExist()
        assertEquals(0, dismissed)
    }

    @Test fun dragAreaIsTheUpperQuarter() {
        assertTrue(startsSheetDrag(0f, 1000f))
        assertTrue(startsSheetDrag(250f, 1000f))
        assertFalse(startsSheetDrag(251f, 1000f))
        assertFalse(dismissesSheet(100f, 1000f, 0f))
        assertTrue(dismissesSheet(300f, 1000f, 0f))
        assertTrue(dismissesSheet(40f, 1000f, 3000f))
    }
}
