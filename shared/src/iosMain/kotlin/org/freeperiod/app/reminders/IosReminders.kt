@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.app.reminders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.ui.settings.ReminderPermission
import org.freeperiod.engine.ReminderKind
import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSDateComponents
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSystemTimeZoneDidChangeNotification
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationSignificantTimeChangeNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Reminders as notifications scheduled with iOS ahead of time: iOS runs no app code when one fires, so texts and days
 * are fixed when scheduling. The plan is rebuilt when reminders, periods or settings change, when the app comes to the
 * foreground, at significant time changes (midnight) and when the time zone changes; times are local wall-clock times.
 */
class IosReminders(private val settings: SettingsStore) {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()
    private val scheduling = Mutex()
    private val available = MutableStateFlow(false)
    private var repository: Repository? = null
    private var scope: CoroutineScope? = null
    private val observers = mutableListOf<Any>()

    fun observe(repository: Repository, scope: CoroutineScope) {
        this.repository = repository
        this.scope = scope
        refreshAccess()
        scope.launch {
            settings.migrateReminders(repository)
            combine(repository.reminders, repository.domainSettings, repository.situation, repository.periods,
                settings.settings.map { it.explicitNotifications }.distinctUntilChanged()) { _, _, _, _, _ -> Unit }
                .collect { reschedule(repository) }
        }
        listOf(NSSystemTimeZoneDidChangeNotification, UIApplicationSignificantTimeChangeNotification, UIApplicationWillEnterForegroundNotification)
            .forEach { name ->
                observers += NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { _ ->
                    refreshAccess()
                    rescheduleLater()
                }
            }
    }

    private fun rescheduleLater() {
        val repository = repository ?: return
        scope?.launch { reschedule(repository) }
    }

    @OptIn(ExperimentalTime::class)
    suspend fun reschedule(repository: Repository) = scheduling.withLock {
        val data = repository.snapshot()
        val explicit = settings.settings.first().explicitNotifications
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val heading = getString(Res.string.reminder_title)
        val requests = plannedReminders(data, now).map { planned ->
            val reminder = planned.reminder
            val body = when (reminder.kind) {
                ReminderKind.PERIOD_DUE -> if (explicit) requireNotNull(planned.days).let { getPluralString(Res.plurals.reminder_period_explicit, it, it) }
                    else getString(Res.string.reminder_period_neutral)
                ReminderKind.DAILY_LOG -> getString(Res.string.reminder_daily)
                else -> if (explicit) reminder.title ?: getString(Res.string.reminder_general) else getString(Res.string.reminder_general)
            }
            val content = UNMutableNotificationContent().apply {
                setTitle(heading)
                setBody(body)
                setSound(UNNotificationSound.defaultSound)
            }
            val at = planned.at
            val components = NSDateComponents().apply {
                year = at.year.toLong()
                month = at.month.number.toLong()
                day = at.day.toLong()
                hour = at.hour.toLong()
                minute = at.minute.toLong()
            }
            UNNotificationRequest.requestWithIdentifier(planned.identifier, content,
                UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(components, repeats = false))
        }
        withContext(Dispatchers.Main) {
            center.removeAllPendingNotificationRequests()
            requests.forEach { center.addNotificationRequest(it, withCompletionHandler = null) }
        }
    }

    private fun refreshAccess() {
        center.getNotificationSettingsWithCompletionHandler { value ->
            val status = value?.authorizationStatus
            val allowed = status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional ||
                status == UNAuthorizationStatusEphemeral
            dispatch_async(dispatch_get_main_queue()) { available.value = allowed }
        }
    }

    /** Asks once (iOS shows its prompt only the first time); afterwards the user changes it in the Settings app. */
    private fun request() {
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ ->
            refreshAccess()
            rescheduleLater()
        }
    }

    private fun openSettings(): Boolean {
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return false
        if (!UIApplication.sharedApplication.canOpenURL(url)) return false
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
        return true
    }

    @Composable
    fun rememberAccess(): ReminderPermission {
        val allowed by available.collectAsState()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refreshAccess() }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        return remember(allowed) { ReminderPermission(allowed, ::request, ::openSettings) }
    }
}
