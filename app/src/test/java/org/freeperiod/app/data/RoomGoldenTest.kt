package org.freeperiod.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.app.data.db.*
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupSettings
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomGoldenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val leapDay = LocalDate.parse("2024-02-29")
    private val today = LocalDate.parse("2024-04-04")

    @Test fun everyStoredDatabaseOpensAtVersionSevenAndPreservesTheDiary() = runBlocking {
        for (version in 1..7) {
            val name = "golden-v$version.db"
            val file = context.getDatabasePath(name)
            file.parentFile!!.mkdirs()
            try {
                SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
                    database.setForeignKeyConstraintsEnabled(true)
                    // The generator emits exactly one SQL statement per line.
                    goldenFixture("db/v$version.sql").forEachLine { statement ->
                        if (statement.isNotBlank()) database.execSQL(statement)
                    }
                    assertEquals(version, database.version)
                }
                val database = Room.databaseBuilder(context, FreePeriodDatabase::class.java, name)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .allowMainThreadQueries()
                    .build()
                try {
                    assertSnapshot(version, Repository(database) { today })
                    assertEquals(7, database.openHelper.writableDatabase.version)
                } finally {
                    database.close()
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }

    private suspend fun assertSnapshot(version: Int, repository: Repository) {
        val source = "Room v$version"
        val snapshot = repository.snapshot()
        assertEquals("$source periods", listOf(
            Period(7, leapDay, leapDay.plus(2, DAY), CycleUse.EXCLUDE),
            Period(42, today.minus(1, DAY), null, CycleUse.INCLUDE),
        ), snapshot.periods)
        assertEquals("$source settings", BackupSettings(31, true), snapshot.settings)
        val fullLog = DayLog(leapDay, FlowLevel.HEAVY, Mood.GOOD, setOf(Symptom.BLOATING, Symptom.CRAMPS),
            Pain.MODERATE, if (version == 7) setOf(Sex.PROTECTED, Sex.UNPROTECTED) else setOf(Sex.PROTECTED),
            if (version == 7) setOf(Discharge.CREAMY, Discharge.UNUSUAL) else setOf(Discharge.CREAMY),
            "Café, \"déjà vu\" 🌙\nZeile 2 — it's fine.", if (version >= 2) setOf(11, 12) else setOf(11),
            OvulationTest.NEGATIVE.takeIf { version >= 2 },
            tagCounts = if (version >= 4) mapOf(12L to 3) else emptyMap(),
            appetite = Appetite.HIGH.takeIf { version >= 5 }, libido = Libido.LOW.takeIf { version >= 5 })
        assertEquals("$source day logs", listOf(
            fullLog,
            DayLog(leapDay.plus(1, DAY), note = "雨の日 ☔"),
            DayLog(leapDay.plus(3, DAY), flow = FlowLevel.NONE, pain = Pain.NONE,
                sex = setOf(Sex.NONE), discharge = setOf(Discharge.NONE)),
        ), snapshot.dayLogs)
        val standaloneTag = Tag(11, "Spaziergang; 50%", archived = true)
        val categorizedTag = Tag(12, "Tee: Minze", categoryId = 21, iconKey = "leaf")
        assertEquals("$source tags", if (version == 1) listOf(standaloneTag) else listOf(standaloneTag, categorizedTag),
            snapshot.tags.sortedBy { it.id })
        val categories = buildList {
            if (version >= 2) add(CustomCategory(21, "Pausen: draußen", "leaf", 11, archived = true,
                singleChoice = version >= 3, counted = version >= 4, itemSet = "pain_diary:where".takeIf { version >= 4 }))
            if (version >= 3) add(CustomCategory(25, "Sex", "builtin:sex", 15, archived = false, singleChoice = version < 7))
        }
        assertEquals("$source categories", categories, snapshot.customCategories)
        assertEquals("$source overrides", if (version == 1) emptyList() else listOf(
            UiOverride("category:ovulation_test", hidden = version in 2..4, sortOrder = 6),
            UiOverride("item:mood:GOOD", true, 5, "Gut ☀".takeIf { version >= 3 },
                "calm".takeIf { version >= 3 }, false.takeIf { version >= 6 }),
        ), snapshot.overrides)
        val phase = if (version == 5) LifePhase.TRYING_TO_CONCEIVE else LifePhase.PERIMENOPAUSE
        assertEquals("$source situation", if (version == 1) Situation() else Situation(
            phase, Method.PILL_COMBINED, PillSchedule(leapDay, 24, 4),
            fertileWindowEnabled = false, painDiary = version >= 4,
        ), snapshot.situation)
        assertEquals("$source hint dismissals", if (version == 1) emptySet<Long>() else setOf(7L), snapshot.hintDismissals)
        assertEquals("$source reminders", if (version == 1) emptyList() else listOf(
            Reminder(31, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(8, 15), true, daysBefore = 4),
            Reminder(32, ReminderKind.CUSTOM, "Alle drei Tage", Recurrence.EveryNDays(3, leapDay), LocalTime(9, 0), false),
            Reminder(33, ReminderKind.CUSTOM, "Wöchentlich", Recurrence.Weekly(DayOfWeek.THURSDAY), LocalTime(10, 5), true),
            Reminder(34, ReminderKind.CUSTOM, "Monatsende", Recurrence.MonthlyOnDay(31), LocalTime(11, 30), true),
            Reminder(35, ReminderKind.METHOD, null, Recurrence.EveryNMonths(2, leapDay), LocalTime(12, 0), true),
            Reminder(36, ReminderKind.CUSTOM, "Einmal 🌙", Recurrence.Once(today), LocalTime(19, 40), true),
        ), snapshot.reminders)
        assertEquals("$source last delivery", leapDay.takeIf { version >= 2 }, repository.lastDeliveredDate(31))
        assertNull(repository.lastDeliveredDate(32))
    }
}
