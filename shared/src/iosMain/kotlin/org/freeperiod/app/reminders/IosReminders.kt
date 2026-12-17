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
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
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
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.freeperiod.app.IosStorage
import org.freeperiod.app.backup.toByteArray
import org.freeperiod.app.backup.toNSData
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.ui.settings.ReminderPermission
import org.freeperiod.engine.ReminderKind
import org.freeperiod.shared.iosResourceEnvironment
import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSData
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionComplete
import platform.Foundation.NSDateComponents
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSystemTimeZoneDidChangeNotification
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationSignificantTimeChangeNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSettings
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
    /** Not denied: allowed, or not asked yet (the app asks as soon as a reminder is on). */
    private val available = MutableStateFlow(true)
    /** Asked from [reschedule] during this run; iOS shows its prompt only once anyway. */
    private var asked = false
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
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val access = access()
        // Period reminders handed over earlier whose time has passed were shown: record them like Android's worker does.
        // Only those iOS accepted while notifications were allowed are on the list, and only while they still are.
        if (access == Access.ALLOWED) handedPeriodReminders().filter { it.at <= now }.forEach { shown ->
            val last = repository.lastDeliveredDate(shown.id)
            if (last == null || last < shown.date) repository.markReminderDelivered(shown.id, shown.date)
        }
        val data = repository.snapshot()
        val delivered = data.reminders.filter { it.kind == ReminderKind.PERIOD_DUE }
            .mapNotNull { reminder -> repository.lastDeliveredDate(reminder.id)?.let { reminder.id to it } }.toMap()
        val explicit = settings.settings.first().explicitNotifications
        val environment = iosResourceEnvironment()
        val heading = getString(environment, Res.string.reminder_title)
        val plan = plannedReminders(data, now, delivered)
        val requests = plan.map { planned ->
            val reminder = planned.reminder
            val body = when (reminder.kind) {
                ReminderKind.PERIOD_DUE -> if (explicit) requireNotNull(planned.days).let { getPluralString(environment, Res.plurals.reminder_period_explicit, it, it) }
                    else getString(environment, Res.string.reminder_period_neutral)
                ReminderKind.DAILY_LOG -> getString(environment, Res.string.reminder_daily)
                else -> if (explicit) reminder.title ?: getString(environment, Res.string.reminder_general) else getString(environment, Res.string.reminder_general)
            }
            val content = UNMutableNotificationContent().apply {
                setTitle(heading)
                setBody(body)
                setSound(UNNotificationSound.defaultSound)
            }
            UNNotificationRequest.requestWithIdentifier(planned.identifier, content,
                UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(planned.components(), repeats = planned.repeat != null))
        }
        val wanted = requests.map { it.identifier }.toSet()
        val pending = pendingIdentifiers()
        withContext(Dispatchers.Main) {
            // Adding replaces a pending request with the same identifier; only requests no longer planned are removed.
            center.removePendingNotificationRequestsWithIdentifiers(pending.filter { it !in wanted })
            // Reminders turned on by a restore, in onboarding or in settings: ask while iOS has not been answered yet.
            // The answer reschedules.
            if (plan.isNotEmpty() && access == Access.UNDECIDED && !asked) {
                asked = true
                request()
            }
        }
        val added = requests.filter { add(it) }.map { it.identifier }.toSet()
        // Handed over = accepted by iOS while allowed; delivery is only recorded once its time has passed.
        val handed = if (access == Access.ALLOWED) plan.filter { it.identifier in added } else emptyList()
        saveHandedPeriodReminders(HandedPeriodReminder.of(handed))
    }

    /** Hands [request] to iOS; false when iOS refused it. */
    private suspend fun add(request: UNNotificationRequest): Boolean = suspendCoroutine { continuation ->
        center.addNotificationRequest(request) { error -> continuation.resume(error == null) }
    }

    private enum class Access { UNDECIDED, ALLOWED, DENIED }

    private fun UNNotificationSettings?.access(): Access = when (this?.authorizationStatus) {
        UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral -> Access.ALLOWED
        UNAuthorizationStatusNotDetermined -> Access.UNDECIDED
        else -> Access.DENIED
    }

    private suspend fun access(): Access = suspendCoroutine { continuation ->
        center.getNotificationSettingsWithCompletionHandler { continuation.resume(it.access()) }
    }

    private suspend fun pendingIdentifiers(): List<String> = suspendCoroutine { continuation ->
        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            continuation.resume(requests.orEmpty().mapNotNull { (it as? UNNotificationRequest)?.identifier })
        }
    }

    /** Period reminders of the last plan, kept in the app's protected data folder. */
    private val handedFile get() = requireNotNull(IosStorage.folder.URLByAppendingPathComponent("reminders-handed.txt"))

    private fun handedPeriodReminders(): List<HandedPeriodReminder> =
        NSData.dataWithContentsOfURL(handedFile)?.let { HandedPeriodReminder.decode(it.toByteArray().decodeToString()) } ?: emptyList()

    private fun saveHandedPeriodReminders(handed: List<HandedPeriodReminder>) {
        HandedPeriodReminder.encode(handed).encodeToByteArray().toNSData()
            .writeToURL(handedFile, NSDataWritingAtomic or NSDataWritingFileProtectionComplete, null)
    }

    /** Removes the app's notifications still shown in Notification Center. */
    fun clearShown() { center.removeAllDeliveredNotifications() }

    /** Forgets what was shown, as Android does after a restore. */
    fun forgetHanded() { NSFileManager.defaultManager.removeItemAtURL(handedFile, null) }

    private fun refreshAccess() {
        center.getNotificationSettingsWithCompletionHandler { value ->
            val allowed = value.access() != Access.DENIED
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

/**
 * The trigger's date parts in the Gregorian calendar, whatever calendar the device uses (Buddhist or Japanese years would
 * otherwise never match). No time zone: times stay local wall-clock times when the user travels.
 */
private fun PlannedReminder.components(): NSDateComponents = NSDateComponents().also {
    it.calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    it.hour = at.hour.toLong()
    it.minute = at.minute.toLong()
    when (val rule = repeat) {
        null -> {
            it.year = at.year.toLong()
            it.month = at.month.number.toLong()
            it.day = at.day.toLong()
        }
        RepeatRule.Daily -> {}
        // NSCalendar counts weekdays from 1 = Sunday.
        is RepeatRule.Weekly -> it.weekday = (rule.day.isoDayNumber % 7 + 1).toLong()
        is RepeatRule.Monthly -> it.day = rule.day.toLong()
    }
}
