package org.freeperiod.app.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.freeperiod.app.FreePeriodApp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBackupScheduleTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var work: WorkManager

    @Before fun setUp() {
        runBlocking { (context.applicationContext as FreePeriodApp).container.applicationScope.coroutineContext[Job]!!.cancelAndJoin() }
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        work = WorkManager.getInstance(context)
    }

    private fun info(): WorkInfo = work.getWorkInfosForUniqueWork("auto-backup").get().single()

    @Test fun switchingOnWaitsOneIntervalBecauseEnableAlreadyWroteTheFirstBackup() {
        scheduleAutoBackup(work, AutoBackupInterval.DAILY)
        assertEquals(WorkInfo.State.ENQUEUED, info().state)
        assertEquals(0, info().runAttemptCount)
        assertEquals(TimeUnit.DAYS.toMillis(1), info().initialDelayMillis)
    }

    @Test fun updatingAScheduleFromAnEarlierVersionKeepsItsTiming() {
        // 1.7.0 enqueued without a delay and the first period ran at once.
        work.enqueueUniquePeriodicWork("auto-backup", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS).build()).result.get()
        val old = info()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setPeriodDelayMet(old.id)
        val next = info().nextScheduleTimeMillis
        scheduleAutoBackup(work, AutoBackupInterval.WEEKLY)
        assertEquals(old.id, info().id)
        assertEquals(next, info().nextScheduleTimeMillis)
    }
}
