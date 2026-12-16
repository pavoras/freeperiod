package org.freeperiod.shared.format

import androidx.compose.runtime.Composable
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber

/** Localized date styles of the platform (java.time FormatStyle / NSDateFormatterStyle). */
enum class DateStyle { MEDIUM, FULL }

/** Weekday name widths: SHORT is the abbreviation used in a date, SHORT_STANDALONE the one used on its own. */
enum class WeekdayStyle { SHORT, SHORT_STANDALONE, FULL }

/**
 * Locale-aware formatting of dates, times and numbers for one locale. Patterns use the CLDR/ICU letters that both
 * java.time and NSDateFormatter understand ("d MMMM yyyy", "LLLL yyyy", quoted literals).
 */
interface Formats {
    /** The locale's language code as the platform reports it, for the app's own day/month order. */
    val language: String

    /** The first day of the week in the locale's calendar. */
    val firstDayOfWeek: DayOfWeek

    fun pattern(date: LocalDate, pattern: String): String

    /** The locale's best pattern for the given skeleton, such as "EEEMMMd". */
    fun skeleton(date: LocalDate, skeleton: String): String

    fun date(date: LocalDate, style: DateStyle): String

    /** A time of day in the locale's short style. */
    fun time(time: LocalTime): String

    fun weekday(day: DayOfWeek, style: WeekdayStyle): String

    /** The full month name as used on its own, with a capital first letter (a calendar title). */
    fun monthName(month: Month): String

    /** A decimal number with at most one fraction digit. */
    fun decimal(value: Double): String
}

/** Formats for the locale of the current UI. */
@Composable
expect fun rememberFormats(): Formats

/** "LLLL yyyy": the month of [date] with its year, as in calendar titles. */
fun Formats.monthYear(date: LocalDate): String = pattern(date, "LLLL yyyy")

/** The weekday [days] after [this] (wrapping around the week). */
fun DayOfWeek.plusDays(days: Int): DayOfWeek = DayOfWeek((isoDayNumber - 1 + days).mod(7) + 1)
