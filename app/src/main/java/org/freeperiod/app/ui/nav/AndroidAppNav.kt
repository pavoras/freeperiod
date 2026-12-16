package org.freeperiod.app.ui.nav

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.LocalDate
import org.freeperiod.app.AppContainer
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.ui.settings.rememberReminderAccess
import org.freeperiod.app.ui.settings.ImportRoute as AndroidImportRoute
import org.freeperiod.app.ui.settings.SettingsRoute as AndroidSettingsRoute

/** The navigation graph's platform side: notification permission, rating prompt, import and settings routes. */
class AndroidAppNav(private val container: AppContainer) : AppNavPlatform {
    override val repository: Repository get() = container.repository
    override val settings: SettingsStore get() = container.settings
    override val clock: () -> LocalDate get() = container.clock

    @Composable
    override fun reminderAccess(): ReminderPermission {
        val access = rememberReminderAccess(container.notifications)
        val context = LocalContext.current
        return ReminderPermission(access.available, access.requestPermission) {
            try { context.startActivity(access.settingsIntent); true }
            catch (_: ActivityNotFoundException) { false }
            catch (_: SecurityException) { false }
        }
    }

    @Composable
    override fun rememberAfterDayLogged(): suspend (LocalDate) -> Unit {
        val context = LocalContext.current
        return remember(context) { { date -> container.ratingMoments.afterDayLogged(context.findActivity(), date) } }
    }

    @Composable
    override fun ImportRoute(onRestored: () -> Unit, onBack: () -> Unit) =
        AndroidImportRoute(container, onRestored = onRestored, onBack = onBack)

    @Composable
    override fun SettingsRoute(dayEntryOnly: Boolean, home: Int, onExit: () -> Unit) =
        AndroidSettingsRoute(container, dayEntryOnly = dayEntryOnly, home = home, onExit = onExit)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
