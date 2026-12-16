package org.freeperiod.app.ui.today

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.freeperiod.app.ui.theme.*
import kotlin.test.*
import kotlin.test.Test

class TodayFillTest {
    @Test fun estimateUnderlinesMeetContrastOnEmptyAndPeriodDaysInEveryAccentAndMode() {
        for (accent in Accent.entries) for (dark in listOf(false, true)) {
            val t = daylightTokens(accent, dark)
            val colors = todayFillColors(t)
            assertTrue(contrast(t.muted, t.background) >= 3.0, "$accent dark=$dark empty day")
            assertTrue(contrast(colors.onFill, colors.fill) >= 3.0, "$accent dark=$dark period day")
        }
    }
    @Test fun todayUsesTheSameAccentAsEveryScreenAndAnEdgeCarriesTheContrastWhenNeeded() {
        Accent.entries.forEach { accent ->
            listOf(false, true).forEach { dark ->
                val t = daylightTokens(accent, dark)
                val colors = todayFillColors(t)
                assertEquals(t.accent.periodFill, colors.fill, "$accent dark=$dark same accent")
                for (surface in listOf(t.background, t.surface)) {
                    val visible = contrast(colors.fill, surface) >= 3.0 || colors.edge?.let { contrast(it, surface) >= 3.0 } == true
                    assertTrue(visible, "$accent dark=$dark marker visible")
                }
                assertTrue(contrast(colors.onFill, colors.fill) >= 4.5, "$accent dark=$dark text")
            }
        }
    }
    private fun contrast(a: Color, b: Color): Float =
        (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)
}
