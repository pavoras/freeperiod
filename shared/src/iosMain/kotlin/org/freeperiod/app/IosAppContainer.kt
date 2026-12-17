package org.freeperiod.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import org.freeperiod.app.backup.AppDatabases
import org.freeperiod.app.backup.AutoBackup
import org.freeperiod.app.backup.DocumentIo
import org.freeperiod.app.backup.IosDocumentIo
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.lock.iosLockAvailable
import org.freeperiod.app.reminders.IosReminders
import org.freeperiod.app.summary.IosSummaryPdf
import org.freeperiod.app.summary.SummaryRow
import org.freeperiod.app.support.SupportState
import org.freeperiod.app.ui.nav.AppNavPlatform
import org.freeperiod.app.ui.settings.ReminderPermission
import org.freeperiod.engine.Summary
import org.freeperiod.shared.rememberText
import org.jetbrains.compose.resources.StringResource

/**
 * The iOS app's services, the counterpart of Android's AppContainer and AndroidAppNav. Not in iOS v1: automatic backups,
 * reading other apps' databases, the supporter purchase and the store rating prompt.
 */
class IosAppContainer : AppNavPlatform {
    override val clock: () -> LocalDate = { currentDate() }
    init { IosStorage.clearTemporaryFiles() }
    private val database = IosStorage.database()
    override val settings: SettingsStore = IosStorage.settings()
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val reminders = IosReminders(settings)
    override val repository: Repository = Repository(database, afterRestore = { data ->
        settings.resetReminderDelivery(data.reminders)
        // Restore and "Delete all data" replace everything: shown notifications (custom texts) go too.
        reminders.clearShown()
        reminders.forgetHanded()
        reminders.reschedule(repository)
    }, clock = clock)
    override val documentIo: DocumentIo = IosDocumentIo
    override val appDatabases: AppDatabases? = null
    override val autoBackup: AutoBackup? = null

    override val support: StateFlow<SupportState> = MutableStateFlow(SupportState())
    override val libraryNotice: StringResource? = null
    override fun refreshSupport() {}
    @Composable override fun rememberBuySupport(): (String) -> Unit = remember { { } }

    override fun lockAvailable(): Boolean = iosLockAvailable()

    @Composable override fun reminderAccess(): ReminderPermission = reminders.rememberAccess()

    @Composable
    override fun rememberSummaryPdf(): (Summary, List<SummaryRow>, LocalDate) -> ByteArray {
        val text = rememberText()
        return remember(text) { { summary, rows, created -> IosSummaryPdf.render(summary, rows, text, created) } }
    }

    @Composable
    override fun rememberAfterDayLogged(): suspend (LocalDate) -> Unit = remember { { } }

    /** Keeps scheduled notifications in step with reminders, predictions and the time zone. */
    fun start() = reminders.observe(repository, applicationScope)
}
