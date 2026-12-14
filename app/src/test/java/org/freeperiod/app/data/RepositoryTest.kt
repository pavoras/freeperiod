package org.freeperiod.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest : DatabaseTest() {
    @Test fun replaceAllIsAtomic() = runBlocking {
        repository.addPeriod(today.minus(10, DAY), today.minus(6, DAY)).getOrThrow()
        repository.updateDomainSettings(BackupSettings(29, true))
        val before = repository.snapshot()
        // Force a database failure after deletion and insertion to verify transaction rollback.
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_reminder BEFORE INSERT ON reminders BEGIN SELECT RAISE(ABORT, 'test'); END")
        val invalid = BackupData(periods = listOf(Period(10, today.minus(2, DAY), today)),
            dayLogs = emptyList(), tags = listOf(Tag(1, "Travel")),
            settings = BackupSettings(30, false), reminders = listOf(
                Reminder(1, ReminderKind.CUSTOM, null, Recurrence.Daily, LocalTime(12, 0), true)))
        assertTrue(runCatching { repository.replaceAll(invalid) }.isFailure)
        assertEquals(before, repository.snapshot())
    }

    @Test fun snapshotReplaceRoundTrip() = runBlocking {
        val tag = repository.addTag("Travel")
        val period = repository.addPeriod(today.minus(8, DAY), today.minus(4, DAY)).getOrThrow()
        repository.updatePeriod(period.copy(cycleUse = CycleUse.INCLUDE)).getOrThrow()
        repository.saveDayLog(DayLog(today, mood = Mood.OKAY, tagIds = setOf(tag.id)))
        repository.updateDomainSettings(BackupSettings(27, true))
        val before = repository.snapshot()
        repository.replaceAll(BackupData(periods = emptyList(), dayLogs = emptyList(), tags = emptyList(),
            settings = BackupSettings(null, false)))
        repository.replaceAll(before)
        assertEquals(before, repository.snapshot())
    }

    @Test fun concurrentStartsCreateOnlyOnePeriod() = runBlocking {
        val results = List(8) { async { repository.addPeriod(today, null) } }.awaitAll()
        assertEquals(1, results.count { it.isSuccess })
        assertEquals(1, repository.snapshot().periods.size)
        results.filter { it.isFailure }.forEach {
            assertEquals(PeriodError.OVERLAP, (it.exceptionOrNull() as PeriodValidationException).error)
        }
    }

    @Test fun failedDayTagWriteKeepsPreviousLog() = runBlocking {
        val original = DayLog(today, mood = Mood.GOOD)
        repository.saveDayLog(original)
        assertTrue(runCatching { repository.saveDayLog(original.copy(tagIds = setOf(999))) }.isFailure)
        assertEquals(listOf(original), repository.snapshot().dayLogs)
    }

    @Test fun updatePeriodRejectsOverlapAndKeepsDates() = runBlocking {
        val a = repository.addPeriod(today.minus(30, DAY), today.minus(26, DAY)).getOrThrow()
        repository.addPeriod(today.minus(2, DAY), today).getOrThrow()
        val result = repository.updatePeriod(a.copy(end = today))
        assertEquals(PeriodError.OVERLAP, (result.exceptionOrNull() as PeriodValidationException).error)
        assertEquals(a, repository.snapshot().periods.first())
    }
}
