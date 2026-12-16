package org.freeperiod.shared.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterFullStyle
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.languageCode
import platform.Foundation.timeZoneForSecondsFromGMT

/**
 * NSDateFormatter and NSNumberFormatter for one iOS locale. Dates are built and formatted in the Gregorian calendar at
 * GMT, so a LocalDate never shifts by the device's time zone.
 */
class IosFormats(private val locale: NSLocale) : Formats {
    private val gmt = NSTimeZone.timeZoneForSecondsFromGMT(0)
    private val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).also {
        it.locale = locale
        it.timeZone = gmt
    }

    override val language: String get() = locale.languageCode

    // NSCalendar counts weekdays from 1 = Sunday.
    override val firstDayOfWeek: DayOfWeek get() = DayOfWeek(((calendar.firstWeekday.toInt() + 5) % 7) + 1)

    private fun nsDate(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): NSDate {
        val components = NSDateComponents().apply {
            this.year = year.toLong()
            this.month = month.toLong()
            this.day = day.toLong()
            this.hour = hour.toLong()
            this.minute = minute.toLong()
        }
        return requireNotNull(calendar.dateFromComponents(components))
    }

    private fun nsDate(date: LocalDate) = nsDate(date.year, date.month.ordinal + 1, date.day)

    private fun formatter() = NSDateFormatter().also {
        it.locale = locale
        it.calendar = calendar
        it.timeZone = gmt
    }

    override fun pattern(date: LocalDate, pattern: String): String =
        formatter().also { it.dateFormat = pattern }.stringFromDate(nsDate(date))

    override fun skeleton(date: LocalDate, skeleton: String): String =
        pattern(date, NSDateFormatter.dateFormatFromTemplate(skeleton, 0u, locale) ?: skeleton)

    override fun date(date: LocalDate, style: DateStyle): String = formatter().also {
        it.dateStyle = when (style) {
            DateStyle.MEDIUM -> NSDateFormatterMediumStyle
            DateStyle.FULL -> NSDateFormatterFullStyle
        }
        it.timeStyle = NSDateFormatterNoStyle
    }.stringFromDate(nsDate(date))

    override fun time(time: LocalTime): String = formatter().also {
        it.dateStyle = NSDateFormatterNoStyle
        it.timeStyle = NSDateFormatterShortStyle
    }.stringFromDate(nsDate(2000, 1, 1, time.hour, time.minute))

    override fun weekday(day: DayOfWeek, style: WeekdayStyle): String {
        val formatter = formatter()
        val symbols = when (style) {
            WeekdayStyle.SHORT -> formatter.shortWeekdaySymbols
            WeekdayStyle.SHORT_STANDALONE -> formatter.shortStandaloneWeekdaySymbols
            WeekdayStyle.FULL -> formatter.weekdaySymbols
        }
        // The symbol lists start on Sunday.
        return symbols[day.isoDayNumber % 7] as String
    }

    override fun monthName(month: Month): String =
        (formatter().standaloneMonthSymbols[month.ordinal] as String).replaceFirstChar { it.titlecase() }

    override fun decimal(value: Double): String = NSNumberFormatter().also {
        it.locale = locale
        it.numberStyle = NSNumberFormatterDecimalStyle
        it.maximumFractionDigits = 1u
    }.stringFromNumber(NSNumber(double = value)) ?: value.toString()
}

@Composable
actual fun rememberFormats(): Formats = remember { IosFormats(NSLocale.currentLocale) }
