package org.freeperiod.app.ui.settings

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import org.freeperiod.app.backup.AppDatabases
import org.freeperiod.app.backup.AutoBackup
import org.freeperiod.app.backup.DocumentIo
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.summary.SummaryRow
import org.freeperiod.app.support.SupportState
import org.freeperiod.engine.Summary
import org.jetbrains.compose.resources.StringResource

/** What the settings and import routes need from the platform app. */
interface SettingsPlatform {
    val repository: Repository
    val settings: SettingsStore
    val clock: () -> LocalDate
    val documentIo: DocumentIo
    /** Reads other apps' databases for import; null where the platform has no reader. */
    val appDatabases: AppDatabases?
    /** Automatic backups to a folder; null where the platform has none (iOS v1), which hides the section. */
    val autoBackup: AutoBackup?

    /** The optional supporter purchase (Play builds); [libraryNotice] is its licence line in About, null without one. */
    val support: StateFlow<SupportState>
    val libraryNotice: StringResource?
    /** Loads products and earlier purchases; safe to call often. */
    fun refreshSupport()
    @Composable fun rememberBuySupport(): (productId: String) -> Unit

    /** The device can authenticate the user, so the app lock may be turned on. */
    fun lockAvailable(): Boolean

    /** Notification permission state for reminders. */
    @Composable fun reminderAccess(): ReminderPermission

    /** Draws the PDF summary of [summary] with [rows], created on the given date. */
    @Composable fun rememberSummaryPdf(): (summary: Summary, rows: List<SummaryRow>, created: LocalDate) -> ByteArray
}

/** [openSettings] opens the system notification settings; false when the system has no such screen. */
class ReminderPermission(val available: Boolean, val request: () -> Unit, val openSettings: () -> Boolean)
