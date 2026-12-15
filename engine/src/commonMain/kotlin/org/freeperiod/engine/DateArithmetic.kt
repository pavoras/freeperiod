package org.freeperiod.engine

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
internal fun systemDate(): LocalDate =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

// Each 400-year Gregorian block has the same leap days. Keep the epoch day wide
// even for years outside the range of an Int epoch day.
internal fun LocalDate.epochDay(): Long {
    if (year in -5_000_000..5_000_000) return toEpochDays().toLong()
    return (year / 400) * 146_097L + LocalDate(year % 400, monthNumber, dayOfMonth).toEpochDays()
}

internal fun daysBetween(start: LocalDate, end: LocalDate): Long = end.epochDay() - start.epochDay()

internal fun calendarMonthsBetween(start: LocalDate, end: LocalDate): Long =
    (end.year.toLong() - start.year) * 12 + end.monthNumber - start.monthNumber

internal fun Long.toIntExact(): Int {
    val result = toInt()
    if (result.toLong() != this) throw ArithmeticException("integer overflow")
    return result
}
