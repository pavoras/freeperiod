package org.freeperiod.shared.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toJavaMonth
import kotlinx.datetime.toKotlinDayOfWeek

/** java.time and java.text formatting for one Android locale. */
data class AndroidFormats(val locale: Locale) : Formats {
    override val language: String get() = locale.language

    override val firstDayOfWeek: DayOfWeek get() = WeekFields.of(locale).firstDayOfWeek.toKotlinDayOfWeek()

    override fun pattern(date: LocalDate, pattern: String): String =
        date.toJavaLocalDate().format(DateTimeFormatter.ofPattern(pattern, locale))

    override fun skeleton(date: LocalDate, skeleton: String): String =
        pattern(date, DateFormat.getBestDateTimePattern(locale, skeleton))

    override fun date(date: LocalDate, style: DateStyle): String {
        val formatStyle = when (style) {
            DateStyle.MEDIUM -> FormatStyle.MEDIUM
            DateStyle.FULL -> FormatStyle.FULL
        }
        return date.toJavaLocalDate().format(DateTimeFormatter.ofLocalizedDate(formatStyle).withLocale(locale))
    }

    override fun time(time: LocalTime): String =
        time.toJavaLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))

    override fun weekday(day: DayOfWeek, style: WeekdayStyle): String {
        val textStyle = when (style) {
            WeekdayStyle.SHORT -> TextStyle.SHORT
            WeekdayStyle.SHORT_STANDALONE -> TextStyle.SHORT_STANDALONE
            WeekdayStyle.FULL -> TextStyle.FULL
        }
        return day.toJavaDayOfWeek().getDisplayName(textStyle, locale)
    }

    override fun monthName(month: Month): String =
        month.toJavaMonth().getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    override fun decimal(value: Double): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)
}

@Composable
actual fun rememberFormats(): Formats {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { AndroidFormats(locale) }
}
