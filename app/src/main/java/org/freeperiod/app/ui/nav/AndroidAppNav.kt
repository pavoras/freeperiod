package org.freeperiod.app.ui.nav

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import org.freeperiod.app.AppContainer
import org.freeperiod.app.backup.AppDatabases
import org.freeperiod.app.backup.AutoBackup
import org.freeperiod.app.backup.DocumentIo
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.lock.lockAvailable
import org.freeperiod.app.summary.SummaryPdf
import org.freeperiod.app.summary.SummaryRow
import org.freeperiod.app.support.SupportState
import org.freeperiod.app.ui.settings.ReminderPermission
import org.freeperiod.engine.Summary
import org.freeperiod.shared.getString
import org.jetbrains.compose.resources.StringResource

/** The shared navigation graph's Android side: storage, pickers' documents, billing, lock, notifications, PDF. */
class AndroidAppNav(private val container: AppContainer, private val context: Context) : AppNavPlatform {
    override val repository: Repository get() = container.repository
    override val settings: SettingsStore get() = container.settings
    override val clock: () -> LocalDate get() = container.clock
    override val documentIo: DocumentIo get() = container.backupIo
    override val appDatabases: AppDatabases get() = container.appDatabaseReader
    override val autoBackup: AutoBackup get() = container.autoBackup

    override val support: StateFlow<SupportState> get() = container.supporter.state
    override val libraryNotice: StringResource? get() = container.supporter.libraryNotice
    override fun refreshSupport() = container.supporter.refresh()

    @Composable
    override fun rememberBuySupport(): (String) -> Unit {
        val activity = LocalActivity.current
        return { id -> activity?.let { container.supporter.buy(it, id) } }
    }

    override fun lockAvailable(): Boolean = lockAvailable(context)

    @Composable
    override fun reminderAccess(): ReminderPermission {
        val context = LocalContext.current
        val notifications = container.notifications
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var available by remember { mutableStateOf(notifications.available()) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { available = notifications.available() }
        DisposableEffect(lifecycle, notifications) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) available = notifications.available() }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        return ReminderPermission(available, {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }) {
            try {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                true
            }
            catch (_: ActivityNotFoundException) { false }
            catch (_: SecurityException) { false }
        }
    }

    @Composable
    override fun rememberSummaryPdf(): (Summary, List<SummaryRow>, LocalDate) -> ByteArray {
        val context = LocalContext.current
        val locale = LocalConfiguration.current.locales[0]
        return { summary, rows, created -> SummaryPdf.render(summary, rows, { context.getString(it) }, created, locale) }
    }

    @Composable
    override fun rememberAfterDayLogged(): suspend (LocalDate) -> Unit {
        val context = LocalContext.current
        return remember(context) { { date -> container.ratingMoments.afterDayLogged(context.findActivity(), date) } }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
