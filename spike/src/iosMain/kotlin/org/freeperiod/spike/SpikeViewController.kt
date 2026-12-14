package org.freeperiod.spike

import androidx.compose.ui.window.ComposeUIViewController
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSFileManager
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController

@OptIn(ExperimentalForeignApi::class)
fun makeSpikeViewController(): UIViewController {
    val appSupport = NSFileManager.defaultManager.URLForDirectory(
        NSApplicationSupportDirectory, NSUserDomainMask, null, true, null,
    )
    val path = checkNotNull(appSupport?.path)
    val database = Room.databaseBuilder<SpikeDatabase>(name = "$path/day-editor-spike.db")
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    val formatter = NSDateFormatter().apply {
        dateStyle = NSDateFormatterMediumStyle
        timeZone = NSTimeZone(name = "UTC")
    }
    val days = (20_800L downTo 20_798L).associateWith { epochDay ->
        formatter.stringFromDate(NSDate(timeIntervalSinceReferenceDate = epochDay * 86_400.0 - 978_307_200.0))
    }
    return ComposeUIViewController { SpikeApp(database.dayLogDao(), days) }
}
