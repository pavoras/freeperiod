package org.freeperiod.app.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
class TodayPolishTest {
    @get:Rule val compose = createComposeRule()
    @Test fun germanLightLabelsFit() = verify(false, 1f)
    @Test fun germanDarkLabelsFit() = verify(true, 1f)
    @Test fun germanLargeLightLabelsFit() = verify(false, 1.5f)
    @Test fun germanLargeDarkLabelsFit() = verify(true, 1.5f)
    @Test fun germanLargeEndLabelFits() = verify(false, 1.5f, "ongoing", "Periode beendet")

    private fun verify(dark: Boolean, scale: Float, scenario: String = "regular", primary: String = "Periode begonnen") {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                FreePeriodTheme(darkTheme = dark) {
                    Column {
                        TodayCard(todayFixture(scenario), {}, {}, {}, {}, Modifier.width(336.dp))
                        TodayActionBar(todayFixture(scenario), {}, {}, {}, Modifier.width(360.dp).padding(horizontal = 12.dp))
                    }
                }
            }
        }
        compose.waitForIdle()
        // The buttons sit only in the bar at the bottom, no longer in the card.
        compose.onAllNodesWithText(primary, useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithText("Heute eintragen").assertDoesNotExist()
        for (label in listOf(primary, "Perioden bearbeiten")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val intrinsics = layout.multiParagraph.intrinsics
            val lineHeight = layout.getLineBottom(0) - layout.getLineTop(0)
            val shown = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().size
            // One line at normal size; with large text a long label may take a second line, but no word is broken or cut.
            if (scale == 1f) assertTrue("$label $shown", shown.width >= intrinsics.maxIntrinsicWidth - 1)
            else assertTrue("$label $shown", shown.width >= intrinsics.minIntrinsicWidth - 1)
            assertTrue("$label $shown", shown.height <= lineHeight * (if (scale == 1f) 1 else 2) + 1)
        }
    }
}
