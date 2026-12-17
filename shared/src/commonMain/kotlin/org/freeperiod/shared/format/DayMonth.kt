package org.freeperiod.shared.format

import kotlinx.datetime.LocalDate

/**
 * Day and month: English puts the month first ("Apr 28"), German writes "28. Apr.", Portuguese and Spanish
 * "28 de abr.", the other languages day first ("28 avr.").
 */
fun dayMonthPattern(language: String, long: Boolean = false): String {
    val month = if (long) "MMMM" else "MMM"
    return when (language) {
        "en" -> "$month d"
        "de" -> "d. $month"
        "pt", "es" -> "d 'de' $month"
        else -> "d $month"
    }
}

/** Day and month in the app's short order, such as "Apr 28" or "28. Apr.". */
fun Formats.dayMonth(date: LocalDate): String = pattern(date, dayMonthPattern(language))

/** The year only for dates outside the current year. */
private fun yearSuffix(date: LocalDate, today: LocalDate, language: String): String = when {
    date.year == today.year -> ""
    language == "en" -> ", yyyy"
    language in setOf("pt", "es") -> " 'de' yyyy"
    else -> " yyyy"
}

private fun sameMonth(a: LocalDate, b: LocalDate) = a.year == b.year && a.month == b.month

/** Compact ranges; years appear only for noncurrent years. */
fun Formats.predictionRange(start: LocalDate, end: LocalDate, today: LocalDate): String {
    fun format(date: LocalDate) = pattern(date, dayMonthPattern(language) + yearSuffix(date, today, language))
    if (sameMonth(start, end)) {
        if (language == "en") return "${pattern(start, "MMM")} ${start.dayOfMonth}–${end.dayOfMonth}" +
            if (start.year == today.year) "" else ", ${start.year}"
        return "${start.dayOfMonth}${if (language == "de") "." else ""}–${format(end)}"
    }
    return "${format(start)} – ${format(end)}"
}

/** A date for screen readers and messages: full month name, the year only outside the current year. */
fun Formats.spokenDate(date: LocalDate, today: LocalDate): String =
    pattern(date, (if (language == "en") "d MMMM" else dayMonthPattern(language, long = true)) +
        if (date.year == today.year) "" else if (language in setOf("pt", "es")) " 'de' yyyy" else " yyyy")
