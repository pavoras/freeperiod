package org.freeperiod.app.ui.onboarding

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import org.freeperiod.app.ui.day.EntryCategory
import org.freeperiod.app.ui.day.builtInCategories
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import org.freeperiod.engine.*

/** Selected calendar days remain the source of truth until the one-transaction import. */
data class OnboardingUiState(
    val page: Int = 0,
    val today: LocalDate,
    val selectedDays: Set<LocalDate> = emptySet(),
    val phase: LifePhase = LifePhase.REGULAR,
    val method: Method = Method.NONE,
    val pillActive: String = "",
    val pillBreak: String = "",
    val packStart: String = "",
    val typicalLength: String = "",
    val unknown: Boolean = false,
    val periodReminder: Boolean = false,
    val dailyReminder: Boolean = false,
    val methodReminder: Reminder? = null,
    val ongoing: Boolean? = null,
    val askOngoing: Boolean = false,
    val rangeMode: Boolean = false,
    val rangeStart: LocalDate? = null,
    val existingPeriods: List<Period> = emptyList(),
    val periodsCommitted: Boolean = false,
    val skippedPeriods: Int = 0,
    /** Day-entry categories to show; starts with the app's defaults. */
    val tracked: Set<String> = onboardingCategories.filterNot { it.defaultHidden }.map { it.key }.toSet(),
    val busy: Boolean = false,
    val message: StringResource? = null,
) {
    val draftPeriods: List<Period> get() = selectedPeriods(selectedDays, ongoing == true)
    /**
     * A day of a period already saved, for example by an import from another app; it shows as marked and cannot be tapped.
     * A range dragged across it stays one drafted period, which then overlaps and is skipped with the usual notice.
     */
    fun saved(date: LocalDate): Boolean = existingPeriods.any { date >= it.start && date <= (it.end ?: today) }
    val hideCycleLength: Boolean get() {
        val accepted = existingPeriods.toMutableList()
        draftPeriods.forEach { if (PeriodRules.validate(accepted, it, today) == null) accepted += it }
        return PeriodRules.cycles(accepted).any { it.eligible }
    }
    val pill: PillSchedule? get() = runCatching {
        PillSchedule(LocalDate.parse(packStart), pillActive.toInt(), pillBreak.toInt())
    }.getOrNull()
    val validPill: Boolean get() = method != Method.PILL_COMBINED ||
        (pillActive.isBlank() && pillBreak.isBlank() && packStart.isBlank()) || pill != null
    val valid: Boolean get() = validPill && selectedDays.all { it <= today } &&
        (hideCycleLength || unknown || typicalLength.isBlank() || typicalLength.toIntOrNull() in 15..90)
    val situation get() = Situation(phase = phase, method = method, pill = pill)
}

/** Offered in setup; flow is always there and the ovulation test follows the life phase. */
val onboardingCategories: List<EntryCategory> = builtInCategories.filter { it.key !in setOf("flow", "ovulation_test") }

fun selectedPeriods(days: Set<LocalDate>, ongoing: Boolean): List<Period> {
    val sorted = days.sorted()
    if (sorted.isEmpty()) return emptyList()
    val result = mutableListOf<Period>()
    var start = sorted.first()
    var end = start
    fun block() { result += Period(0, start, if (end == sorted.last() && ongoing) null else end) }
    for (date in sorted.drop(1)) {
        if (date != end.plus(1, DAY)) { block(); start = date }
        end = date
    }
    block()
    return result
}
