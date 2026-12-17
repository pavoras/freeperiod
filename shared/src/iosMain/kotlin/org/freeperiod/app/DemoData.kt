@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)

package org.freeperiod.app

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
import org.freeperiod.engine.DayLog
import org.freeperiod.engine.FlowLevel
import org.freeperiod.engine.Mood
import org.freeperiod.engine.Pain
import org.freeperiod.engine.Period
import org.freeperiod.engine.Symptom
import platform.Foundation.NSProcessInfo
import kotlin.native.Platform

/**
 * Example entries for the store screenshots, never real data. Only debug builds read the launch argument
 * `-FreePeriodDemo ACCENT:THEME:calendar|ring:today|history|day` (set by the screenshot UI test); release builds and
 * normal launches skip all of this.
 */
internal object DemoData {
    class Look(val accent: Accent, val theme: ThemeMode, val ring: Boolean, val start: String)

    /** The look asked for on the command line, or null. */
    val look: Look? by lazy {
        if (!Platform.isDebugBinary) return@lazy null
        val arguments = NSProcessInfo.processInfo.arguments.map { it.toString() }
        val value = arguments.getOrNull(arguments.indexOf("-FreePeriodDemo") + 1)
            ?.takeIf { "-FreePeriodDemo" in arguments } ?: return@lazy null
        val parts = value.split(":")
        if (parts.size != 4) return@lazy null
        Look(Accent.valueOf(parts[0]), ThemeMode.valueOf(parts[1]), parts[2] == "ring", parts[3])
    }

    /** The first screen for the screenshot: null for Today, else a navigation route. */
    fun startRoute(today: LocalDate): String? = when (look?.start) {
        "history" -> "history"
        "day" -> "day/${dayShown(today).toEpochDay()}"
        else -> null
    }

    /** Writes the example entries once (an empty database only) and the look's settings, before the UI starts. */
    fun seed(container: IosAppContainer) {
        val look = look ?: return
        runBlocking {
            val today = container.clock()
            if (container.repository.periods.first().isEmpty()) {
                container.repository.addPeriods(periods(today))
                logs(today).forEach { container.repository.saveDayLog(it) }
            }
            container.settings.update {
                it.copy(onboardingDone = true, tipsSeen = true, accent = look.accent, themeMode = look.theme, homeRing = look.ring)
            }
        }
    }

    private val cycles = listOf(28, 30, 27, 29, 28, 31, 28)

    private fun starts(today: LocalDate): List<LocalDate> =
        cycles.runningFold(today.minus(DatePeriod(days = 12))) { start, length -> start.minus(DatePeriod(days = length)) }

    private fun periods(today: LocalDate) = starts(today).reversed().map { Period(0, it, it.plus(DatePeriod(days = 4))) }

    private fun dayShown(today: LocalDate) = starts(today).first().plus(DatePeriod(days = 1))

    private fun logs(today: LocalDate): List<DayLog> {
        val flows = listOf(FlowLevel.MEDIUM, FlowLevel.HEAVY, FlowLevel.MEDIUM, FlowLevel.LIGHT, FlowLevel.SPOTTING)
        val pains = listOf(Pain.MODERATE, Pain.MODERATE, Pain.MILD, Pain.NONE, Pain.NONE)
        val moods = listOf(Mood.OKAY, Mood.LOW, Mood.OKAY, Mood.GOOD, Mood.GOOD)
        val periodDays = starts(today).flatMapIndexed { cycle, start ->
            (0..4).map { day ->
                DayLog(start.plus(DatePeriod(days = day)), flow = flows[day], pain = pains[day],
                    mood = moods[(day + cycle) % moods.size],
                    symptoms = when (day) {
                        0 -> setOf(Symptom.CRAMPS, Symptom.FATIGUE)
                        1 -> setOf(Symptom.CRAMPS, Symptom.BACKACHE, Symptom.FATIGUE)
                        2 -> setOf(Symptom.BLOATING)
                        else -> emptySet()
                    })
            }
        }
        val logged = periodDays.map { it.date }.toSet()
        val otherDays = (1..100 step 3).map { today.minus(DatePeriod(days = it)) }.filter { it !in logged }.mapIndexed { i, date ->
            DayLog(date, mood = listOf(Mood.GREAT, Mood.GOOD, Mood.GOOD, Mood.OKAY)[i % 4],
                symptoms = if (i % 5 == 0) setOf(Symptom.ENERGETIC) else if (i % 7 == 0) setOf(Symptom.HEADACHE) else emptySet())
        }
        return periodDays + otherDays
    }
}
