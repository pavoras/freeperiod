package org.freeperiod.app

import android.content.Context
import androidx.room.Room
import kotlinx.datetime.LocalDate
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.data.db.FreePeriodDatabase
import org.freeperiod.app.data.db.MIGRATION_1_2
import org.freeperiod.app.data.db.MIGRATION_2_3
import org.freeperiod.app.data.db.MIGRATION_3_4
import org.freeperiod.app.data.db.MIGRATION_4_5
import org.freeperiod.app.data.db.MIGRATION_5_6
import org.freeperiod.app.data.db.MIGRATION_6_7
import org.freeperiod.app.backup.*
import androidx.work.WorkManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.freeperiod.app.reminders.*
import org.freeperiod.app.rating.RatingMoments
import org.freeperiod.app.rating.createRatingPrompt
import org.freeperiod.app.support.Supporter
import org.freeperiod.app.support.createSupporter
import org.freeperiod.engine.predictionMode

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val clock: () -> LocalDate = { currentDate() }
    private val database = Room.databaseBuilder(context.applicationContext,
        FreePeriodDatabase::class.java, "freeperiod.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
    val settings = SettingsStore(context)
    val repository: Repository = Repository(database, afterRestore = { data ->
        settings.resetReminderDelivery(data.reminders)
        reminderScheduler.reconcile(repository, force = true)
    }, clock = clock)
    val backupIo = BackupIo(context.applicationContext.contentResolver)
    val appDatabaseReader = AppDatabaseReader(java.io.File(appContext.cacheDir, "import"))
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val notifications = Notifications(context.applicationContext)
    val reminderScheduler by lazy { ReminderScheduler(WorkManager.getInstance(context.applicationContext)) }
    val reminderDelivery = ReminderDelivery(repository, settings, notifications, clock)
    val autoBackup = AutoBackup(repository, settings, KeystoreSeal(), TreeAccess(appContext.contentResolver))
    /** Optional support purchase: Google Play in Play builds, none in F-Droid builds. */
    val supporter: Supporter by lazy { createSupporter(appContext, settings, applicationScope) }
    /** Store rating card at a calm moment: Google Play's in Play builds, none in F-Droid builds. */
    val ratingMoments by lazy { RatingMoments(settings, repository, createRatingPrompt(appContext), clock) }

    fun observeReminders() {
        notifications.createChannel()
        applicationScope.launch {
            settings.migrateReminders(repository)
            combine(repository.reminders, repository.domainSettings, repository.situation, repository.periods) { _, _, _, _ -> Unit }
                .collect { reminderScheduler.reconcile(repository) }
        }
        applicationScope.launch {
            settings.settings.map { s -> s.autoBackupInterval.takeIf { s.autoBackupFolder != null } }.distinctUntilChanged()
                .collect { scheduleAutoBackup(WorkManager.getInstance(appContext), it) }
        }
    }
}
