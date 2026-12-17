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
import platform.Foundation.NSTemporaryDirectory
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
    private val protection = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionComplete)

    val folder: NSURL by lazy {
        val manager = NSFileManager.defaultManager
        val support = requireNotNull(manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null))
        val folder = requireNotNull(support.URLByAppendingPathComponent("FreePeriod", isDirectory = true))
        val root = requireNotNull(folder.path)
        manager.createDirectoryAtURL(folder, withIntermediateDirectories = true, attributes = protection, error = null)
        // New files inherit the folder's class. It is set again at every start on the folder and on each file in it
        // (database, journal, settings, also files a replace-by-rename brought in), as the calls give no usable error.
        manager.setAttributes(protection, ofItemAtPath = root, error = null)
        val files = manager.enumeratorAtPath(root)
        while (true) {
            val name = files?.nextObject() as? String ?: break
            manager.setAttributes(protection, ofItemAtPath = "$root/$name", error = null)
        }
        // The flag covers the folder and everything in it.
        folder.setResourceValue(NSNumber.numberWithBool(true), forKey = NSURLIsExcludedFromBackupKey, error = null)
        folder
    }

    /**
     * Removes export files and picked copies left in the temporary folder when the app ended while a picker was open, so
     * no plain export outlives "delete all data". Called at start, before any picker.
     */
    fun clearTemporaryFiles() {
        val manager = NSFileManager.defaultManager
        val temporary = NSTemporaryDirectory().trimEnd('/')
        manager.contentsOfDirectoryAtPath(temporary, null).orEmpty().filterIsInstance<String>()
            .filter { it == "export" || it.endsWith("-Inbox") }
            .forEach { manager.removeItemAtPath("$temporary/$it", null) }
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
        NSFileManager.defaultManager.createDirectoryAtPath(path("datastore"), withIntermediateDirectories = true, attributes = protection, error = null)
        return SettingsStore(PreferenceDataStoreFactory.createWithPath(produceFile = { path("datastore/device_settings.preferences_pb").toPath() }))
    }
}
