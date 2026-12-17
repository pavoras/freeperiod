package org.freeperiod.app.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class CycleRingTest {
    @get:Rule val compose = createComposeRule()

    // Crash up to 1.6.3: with large text or a short screen the ring area can be smaller than the ring's
    // margins; measuring the sentence then asked for a negative width.
    @Test fun tinyRingAreaLaysOutWithoutCrash() {
        compose.setContent { FreePeriodTheme {
            Box(Modifier.size(320.dp, 40.dp)) { CycleRingPage(todayFixture("regular"), {}, {}, {}, {}) }
        } }
        compose.waitForIdle()
        compose.onRoot().assertExists()
    }
}
