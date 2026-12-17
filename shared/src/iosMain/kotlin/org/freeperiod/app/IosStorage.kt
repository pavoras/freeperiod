package org.freeperiod.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.Path.Companion.toPath
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.data.db.FreePeriodDatabase
import org.freeperiod.app.data.db.MIGRATION_1_2
import org.freeperiod.app.data.db.MIGRATION_2_3
import org.freeperiod.app.data.db.MIGRATION_3_4
import org.freeperiod.app.data.db.MIGRATION_4_5
import org.freeperiod.app.data.db.MIGRATION_5_6
import org.freeperiod.app.data.db.MIGRATION_6_7
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionComplete
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.numberWithBool

/**
 * The app's private data folder: Application Support/FreePeriod, not visible in Files. Like Android (no cloud backup in
 * data_extraction_rules.xml) it is excluded from iCloud and computer backups, and its files are encrypted while the
 * phone is locked (FreePeriod runs no background work; reminders are scheduled with the system).
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosStorage {
    val folder: NSURL by lazy {
        val manager = NSFileManager.defaultManager
        val support = requireNotNull(manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null))
        val folder = requireNotNull(support.URLByAppendingPathComponent("FreePeriod", isDirectory = true))
        manager.createDirectoryAtURL(folder, withIntermediateDirectories = true,
            attributes = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionComplete), error = null)
        // New files in the folder inherit its protection class; the flag covers the folder and everything in it.
        manager.setAttributes(mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionComplete), ofItemAtPath = requireNotNull(folder.path), error = null)
        folder.setResourceValue(NSNumber.numberWithBool(true), forKey = NSURLIsExcludedFromBackupKey, error = null)
        folder
    }

    private fun path(name: String) = requireNotNull(folder.path) + "/" + name

    /** Same file name and migrations as Android; a new install starts at version 7. */
    fun database(): FreePeriodDatabase = Room.databaseBuilder<FreePeriodDatabase>(name = path("freeperiod.db"))
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
        .build()

    /** Same DataStore file name as Android (datastore/device_settings.preferences_pb). */
    fun settings(): SettingsStore {
        NSFileManager.defaultManager.createDirectoryAtPath(path("datastore"), withIntermediateDirectories = true, attributes = null, error = null)
        return SettingsStore(PreferenceDataStoreFactory.createWithPath(produceFile = { path("datastore/device_settings.preferences_pb").toPath() }))
    }
}
