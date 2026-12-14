package org.freeperiod.engine.golden

import java.io.File
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings

internal val goldenDirectory: File
    get() = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { it.resolve("settings.gradle.kts").isFile }.resolve("fixtures/golden")

internal object GoldenDiary {
    val today: LocalDate = LocalDate.parse("2024-04-04")
    private val leapDay = LocalDate.parse("2024-02-29")

    val data = BackupData(
        periods = listOf(
            Period(7, leapDay, leapDay.plus(2, DAY), CycleUse.EXCLUDE),
            Period(42, today.minus(1, DAY), null, CycleUse.INCLUDE),
        ),
        dayLogs = listOf(
            DayLog(leapDay, FlowLevel.HEAVY, Mood.GOOD, setOf(Symptom.CRAMPS, Symptom.BLOATING),
                Pain.MODERATE, setOf(Sex.PROTECTED, Sex.UNPROTECTED), setOf(Discharge.CREAMY, Discharge.UNUSUAL),
                "Café, \"déjà vu\" 🌙\nZeile 2 — it's fine.", setOf(11, 12, 14, 15), OvulationTest.NEGATIVE,
                tagCounts = mapOf(12L to 3, 14L to 2), appetite = Appetite.HIGH, libido = Libido.LOW),
            DayLog(leapDay.plus(1, DAY), flow = FlowLevel.LIGHT, mood = Mood.OKAY, note = "雨の日 ☔"),
            DayLog(leapDay.plus(3, DAY), flow = FlowLevel.NONE, pain = Pain.NONE,
                sex = setOf(Sex.NONE), discharge = setOf(Discharge.NONE), tagIds = setOf(13)),
        ),
        tags = listOf(
            Tag(11, "Spaziergang; 50%", archived = true),
            Tag(12, "Tee: Minze", categoryId = 21, iconKey = "leaf"),
            Tag(13, "Ruhig", categoryId = 22),
            Tag(14, "Eigener Eintrag", categoryId = 23, iconKey = "pill"),
            Tag(15, "CRAMPS", categoryId = 24),
        ),
        settings = BackupSettings(31, predictionsPaused = true),
        situation = Situation(LifePhase.PERIMENOPAUSE, Method.PILL_COMBINED,
            PillSchedule(leapDay, 24, 4), fertileWindowEnabled = false, painDiary = true),
        customCategories = listOf(
            CustomCategory(21, "Pausen: draußen", "leaf", 11, false, counted = true, itemSet = "pain_diary:where"),
            CustomCategory(22, "Tagesform", "tag", 12, true, singleChoice = true),
            CustomCategory(23, "Medikation", "builtin:medication", 13, false),
            CustomCategory(24, "Eigene Symptome", "builtin:symptoms", 14, false),
            CustomCategory(25, "Sex", "builtin:sex", 15, false),
        ),
        overrides = listOf(
            UiOverride("item:mood:GOOD", true, 5, "Gut ☀", "calm"),
            UiOverride("category:ovulation_test", false, 6, chart = true),
        ),
        reminders = listOf(
            Reminder(31, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(8, 15), true, daysBefore = 4),
            Reminder(32, ReminderKind.CUSTOM, "Alle drei Tage", Recurrence.EveryNDays(3, leapDay), LocalTime(9, 0), false),
            Reminder(33, ReminderKind.CUSTOM, "Wöchentlich", Recurrence.Weekly(DayOfWeek.THURSDAY), LocalTime(10, 5), true),
            Reminder(34, ReminderKind.CUSTOM, "Monatsende", Recurrence.MonthlyOnDay(31), LocalTime(11, 30), true),
            Reminder(35, ReminderKind.METHOD, null, Recurrence.EveryNMonths(2, leapDay), LocalTime(12, 0), true),
            Reminder(36, ReminderKind.CUSTOM, "Einmal 🌙", Recurrence.Once(today), LocalTime(19, 40), true),
        ),
        hintDismissals = setOf(7),
    )
}
