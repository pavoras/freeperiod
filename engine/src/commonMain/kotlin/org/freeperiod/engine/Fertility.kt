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
 * No window when it would start on or before the current cycle's first day (cycles of about 20 days
 * or less, see [cycleTooShortForFertileWindow]): the calendar estimate has no basis there.
 */
fun fertileWindow(state: PredictionState, situation: Situation): ClosedRange<LocalDate>? {
    if (state !is PredictionState.Range || !situation.fertileWindowAllowed()) return null
    return estimate(state).takeUnless { cycleTooShortForFertileWindow(state) }
}

/** The single most likely day inside [fertileWindow] (middle of the predicted range − 14 days); null when there is no window. */
fun peakDay(state: PredictionState, situation: Situation): LocalDate? =
    fertileWindow(state, situation)?.let { middle(state as PredictionState.Range).minus(14, DAY) }

/** True when the calendar estimate for [state] would fall on or before the start of the current cycle. */
fun cycleTooShortForFertileWindow(state: PredictionState): Boolean =
    state is PredictionState.Range && estimate(state).start <= middle(state).minus(state.cycleLength, DAY)

private fun middle(state: PredictionState.Range) = state.earliest.plus(daysBetween(state.earliest, state.latest) / 2, DAY)

private fun estimate(state: PredictionState.Range): ClosedRange<LocalDate> {
    val middle = middle(state)
    val pad = if (daysBetween(state.earliest, state.latest) >= 2) 1L else 0L
    return middle.minus(19 + pad, DAY)..middle.minus(14 - pad, DAY)
}
