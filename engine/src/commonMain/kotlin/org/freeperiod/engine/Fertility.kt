package org.freeperiod.engine

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Calendar estimate only for statistical ranges with the display preference enabled in a
 * compatible situation. Estimated ovulation = middle of the predicted next-period range − 14 days;
 * the window is the five days before plus that day, widened by one day on each side when the
 * prediction spans three days or more. So it is 6–8 days, never the whole spread of a wide range
 * (Nov 1–7 used to give a 12-day window that helped nobody).
 */
fun fertileWindow(state: PredictionState, situation: Situation): ClosedRange<LocalDate>? {
    if (state !is PredictionState.Range || !situation.fertileWindowAllowed()) return null
    val span = daysBetween(state.earliest, state.latest)
    val middle = state.earliest.plus(span / 2, DAY)
    val pad = if (span >= 2) 1L else 0L
    return middle.minus(19 + pad, DAY)..middle.minus(14 - pad, DAY)
}

/** The single most likely day inside [fertileWindow] (middle of the predicted range âˆ’ 14 days); null when there is no window. */
fun peakDay(state: PredictionState, situation: Situation): LocalDate? {
    if (state !is PredictionState.Range || !situation.fertileWindowAllowed()) return null
    return state.earliest.plus(daysBetween(state.earliest, state.latest) / 2, DAY).minus(14, DAY)
}
