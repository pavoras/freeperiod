package org.freeperiod.app.ui.today

import org.freeperiod.shared.format.AndroidFormats
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class MonthCalendarTest {
    @get:Rule val compose = createComposeRule()

    @Test fun independentFlagsAreDescribedAndDayIsClickable() {
        val date = LocalDate(2026, 4, 12)
        var selected: LocalDate? = null
        compose.setContent {
            FreePeriodTheme {
                MonthCalendar(date.yearMonth, mapOf(date to DayMarks(true, true, true, true, higherChance = true)),
                    {}, { selected = it }, formats = AndroidFormats(Locale.US))
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("12 April 2026, period day, period likely, higher chance of pregnancy, calendar estimate, logged, today")
            .assertHasClickAction().performClick()
        assertEquals(date, selected)
    }

    @Test fun jumpScrollsBackToToday() {
        val today = LocalDate(2026, 4, 12)
        val days = calendarMonths(today.yearMonth).flatMap { month -> (1..month.lengthOfMonth()).map { month.atDay(it) } }
            .associateWith { DayMarks(false, false, false, it == today) }
        var jump by androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent { FreePeriodTheme { MonthCalendar(today.yearMonth.minusMonths(5), days, {}, {}, formats = AndroidFormats(Locale.US), jump = jump) } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("12 April 2026, today").assertDoesNotExist()
        jump = 1
        compose.waitForIdle()
        compose.onNodeWithContentDescription("12 April 2026, today").assertIsDisplayed()
    }

    @Test fun usWeekStartsOnSunday() = assertFirstWeekday(Locale.US, "Sunday", "Monday")
    @Test fun germanWeekStartsOnMonday() = assertFirstWeekday(Locale.GERMANY, "Montag", "Dienstag")

    @OptIn(ExperimentalTestApi::class)
    @Test fun scrollingChangesMonth() {
        val month = YearMonth(2026, 4)
        val selected = mutableListOf<YearMonth>()
        compose.setContent {
            FreePeriodTheme { MonthCalendar(month, emptyMap(), { selected.add(it) }, {}, formats = AndroidFormats(Locale.US)) }
        }
        compose.waitForIdle()
        val calendar = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
        calendar.performCustomAccessibilityActionWithLabel("Previous month")
        compose.waitForIdle()
        compose.onNodeWithText("March 2026").assertIsDisplayed()
        calendar.performCustomAccessibilityActionWithLabel("Next month")
        compose.waitForIdle()
        assertEquals(listOf(month, month.minusMonths(1), month), selected)
    }

    private fun assertFirstWeekday(locale: Locale, first: String, second: String) {
        compose.setContent {
            FreePeriodTheme { MonthCalendar(YearMonth(2026, 4), emptyMap(), {}, {}, formats = AndroidFormats(locale)) }
        }
        compose.waitForIdle()
        val left = compose.onNodeWithContentDescription(first).fetchSemanticsNode().boundsInRoot.left
        val next = compose.onNodeWithContentDescription(second).fetchSemanticsNode().boundsInRoot.left
        assertTrue(left < next)
    }
}
