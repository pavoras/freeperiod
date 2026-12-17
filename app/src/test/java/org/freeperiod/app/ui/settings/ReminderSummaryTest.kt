package org.freeperiod.app.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import java.util.Locale
import kotlinx.datetime.LocalTime
import org.freeperiod.app.ui.composedText
import org.freeperiod.engine.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderSummaryTest {
    @get:Rule val compose = createComposeRule()
    private val reminder = Reminder(1, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(20, 0), false, 2)

    @Test fun periodDueShowsOffsetInsteadOfDaily() {
        assertEquals("2 days before your period · 20:00", compose.composedText(Locale.US) { reminderSummary(reminder) })
    }

    @Test fun periodDueSummaryInGerman() {
        assertEquals("2 Tage vor deiner Periode · 20:00", compose.composedText(Locale.GERMANY) { reminderSummary(reminder) })
    }
}
