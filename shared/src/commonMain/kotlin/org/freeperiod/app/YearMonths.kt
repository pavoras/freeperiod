package org.freeperiod.app

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.onDay
import kotlinx.datetime.plus

// Month arithmetic in the java.time.YearMonth vocabulary the UI code was written with.
fun YearMonth.plusMonths(months: Long): YearMonth = plus(months, DateTimeUnit.MONTH)
fun YearMonth.minusMonths(months: Long): YearMonth = minus(months, DateTimeUnit.MONTH)
fun YearMonth.plusMonths(months: Int): YearMonth = plus(months, DateTimeUnit.MONTH)
fun YearMonth.minusMonths(months: Int): YearMonth = minus(months, DateTimeUnit.MONTH)
fun YearMonth.atDay(day: Int): LocalDate = onDay(day)
fun YearMonth.lengthOfMonth(): Int = numberOfDays

/** Like Math.toIntExact: the value, or ArithmeticException when it does not fit in an Int. */
fun Long.toIntExact(): Int {
    if (this < Int.MIN_VALUE || this > Int.MAX_VALUE) throw ArithmeticException("integer overflow")
    return toInt()
}
