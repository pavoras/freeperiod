@file:kotlinx.serialization.UseSerializers(LocalDateSerializer::class)

package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DateTimeUnit.Companion.MONTH
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Calendar recurrence, independent of local notification time and time zone.
 * Subtype serial names are part of the backup format.
 */
@Serializable
sealed interface Recurrence {
    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.Daily")
    data object Daily : Recurrence

    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.EveryNDays")
    data class EveryNDays(val n: Int, val anchor: LocalDate) : Recurrence {
        init { require(n in 1..999) { "Day interval must be in 1..999" } }
    }
    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.Weekly")
    data class Weekly(val day: DayOfWeek) : Recurrence

    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.MonthlyOnDay")
    data class MonthlyOnDay(val day: Int) : Recurrence {
        init { require(day in 1..31) { "Month day must be in 1..31" } }
    }

    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.EveryNMonths")
    data class EveryNMonths(val n: Int, val anchor: LocalDate) : Recurrence {
        init { require(n in 1..999) { "Month interval must be in 1..999" } }
    }

    @Serializable
    @SerialName("org.freeperiod.engine.Recurrence.Once")
    data class Once(val date: LocalDate) : Recurrence
}

/** First occurrence at/after the threshold; month intervals always derive from the anchor. */
fun Recurrence.nextDate(after: LocalDate, inclusive: Boolean): LocalDate? {
    val threshold = if (inclusive) after else after.plus(1, DAY)
    return when (this) {
        Recurrence.Daily -> threshold
        is Recurrence.EveryNDays -> {
            if (threshold <= anchor) anchor else {
                val elapsed = daysBetween(anchor, threshold)
                anchor.plus(((elapsed + n - 1) / n) * n, DAY)
            }
        }
        is Recurrence.Weekly -> threshold.plus((day.isoDayNumber - threshold.dayOfWeek.isoDayNumber + 7) % 7, DAY)
        is Recurrence.MonthlyOnDay -> {
            val january = LocalDate(threshold.year, 1, day)
            val candidate = january.plus(threshold.monthNumber - 1, MONTH)
            if (candidate >= threshold) candidate else january.plus(threshold.monthNumber, MONTH)
        }
        is Recurrence.EveryNMonths -> {
            if (threshold <= anchor) anchor else {
                val k = calendarMonthsBetween(anchor, threshold) / n
                val candidate = anchor.plus(k * n, MONTH)
                if (candidate >= threshold) candidate else anchor.plus((k + 1) * n, MONTH)
            }
        }
        is Recurrence.Once -> date.takeIf { it >= threshold }
    }
}
