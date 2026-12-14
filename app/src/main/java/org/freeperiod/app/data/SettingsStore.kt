package org.freeperiod.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate as JavaLocalDate
import java.time.LocalTime as JavaLocalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalTime
import org.freeperiod.app.backup.AutoBackupInterval
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.freeperiod.engine.Reminder
import org.freeperiod.engine.ReminderKind

private val Context.deviceSettings by preferencesDataStore(name = "device_settings")

enum class LockTimeout { IMMEDIATELY, ONE_MINUTE, FIVE_MINUTES, TEN_MINUTES, FIFTEEN_MINUTES }

data class AppSettings(
    val onboardingDone: Boolean = false,
    val accent: Accent = Accent.CORAL,
    val lockEnabled: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.ONE_MINUTE,
    val periodReminder: Boolean = false,
    val periodReminderDaysBefore: Int = 2,
    val dailyReminder: Boolean = false,
    val dailyReminderTime: LocalTime = LocalTime(20, 0),
    val explicitNotifications: Boolean = false,
    val lastNotifiedPeriodId: Long? = null,
    val remindersMigrated: Boolean = false,
    /** Persisted document-tree URI; null means automatic backup is off. */
    val autoBackupFolder: String? = null,
    val autoBackupFolderName: String? = null,
    val autoBackupInterval: AutoBackupInterval = AutoBackupInterval.WEEKLY,
    /** Keystore-sealed password, never the password itself. */
    val autoBackupPassword: String? = null,
    val autoBackupLast: LocalDate? = null,
    val autoBackupFailed: Boolean = false,
    /** Today opens on the cycle ring instead of the calendar (the last view the user swiped to). */
    val homeRing: Boolean = false,
    /** The user has bought a support product at least once (purchases are consumed, so Play forgets them). */
    val supported: Boolean = false,
    /** Light, dark or follow the system. */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** First day the user closed a logged day (rating prompt only, Play builds). */
    val firstUse: LocalDate? = null,
    /** Last time and how often the store rating card was asked for. */
    val ratingAsked: LocalDate? = null,
    val ratingAsks: Int = 0,
    /** The cycle card on Today is folded up to just its buttons. */
    val homeCardFolded: Boolean = false,
    /** The short tour of Today (swipe, long press, tabs) was shown once. */
    val tipsSeen: Boolean = false,
    /** Period id for which "Is your period over?" was answered "Not yet"; asked once per period. */
    val askedEndFor: Long? = null,
    /** Last period id after which "Has your period started?" was answered "Not yet"; asked once per cycle. */
    val askedStartAfter: Long? = null,
)

class SettingsStore internal constructor(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.deviceSettings)

    val settings: Flow<AppSettings> = store.data.map(::read)
    private val updates = Mutex()
    private var reminderRepository: Repository? = null

    suspend fun update(transform: (AppSettings) -> AppSettings) = updates.withLock {
        store.edit { prefs ->
            val previous = read(prefs)
            val value = transform(previous)
            reminderRepository?.updateLegacyReminders(previous, value)
            prefs[onboardingDone] = value.onboardingDone
            prefs[accent] = value.accent.name
            prefs.remove(booleanPreferencesKey("dynamic_color"))
            prefs[lockEnabled] = value.lockEnabled
            prefs[lockTimeout] = value.lockTimeout.name
            prefs[periodReminder] = value.periodReminder
            prefs[periodReminderDaysBefore] = value.periodReminderDaysBefore
            prefs[dailyReminder] = value.dailyReminder
            prefs[dailyReminderTime] = value.dailyReminderTime.toJavaLocalTime().toString()
            prefs[explicitNotifications] = value.explicitNotifications
            value.lastNotifiedPeriodId?.let { prefs[lastNotifiedPeriodId] = it }
                ?: prefs.remove(lastNotifiedPeriodId)
            prefs[remindersMigrated] = value.remindersMigrated
            prefs.set(autoBackupFolder, value.autoBackupFolder)
            prefs.set(autoBackupFolderName, value.autoBackupFolderName)
            prefs[autoBackupInterval] = value.autoBackupInterval.name
            prefs.set(autoBackupPassword, value.autoBackupPassword)
            prefs.set(autoBackupLast, value.autoBackupLast?.toJavaLocalDate()?.toString())
            prefs[autoBackupFailed] = value.autoBackupFailed
            prefs[homeRing] = value.homeRing
            prefs[supported] = value.supported
            prefs[themeMode] = value.themeMode.name
            prefs.set(firstUse, value.firstUse?.toJavaLocalDate()?.toString())
            prefs.set(ratingAsked, value.ratingAsked?.toJavaLocalDate()?.toString())
            prefs[ratingAsks] = value.ratingAsks
            prefs[homeCardFolded] = value.homeCardFolded
            prefs[tipsSeen] = value.tipsSeen
            value.askedEndFor?.let { prefs[askedEndFor] = it } ?: prefs.remove(askedEndFor)
            value.askedStartAfter?.let { prefs[askedStartAfter] = it } ?: prefs.remove(askedStartAfter)
        }
    }

    suspend fun migrateReminders(repository: Repository) = updates.withLock {
        val device = settings.first()
        if (!device.remindersMigrated) {
            repository.ensureLegacyReminders(device)
            store.edit { it[remindersMigrated] = true }
        }
        reminderRepository = repository
    }

    suspend fun resetReminderDelivery(reminders: List<Reminder>? = null) = updates.withLock {
        store.edit { prefs ->
            prefs.remove(lastNotifiedPeriodId)
            prefs[remindersMigrated] = true
            if (reminders != null) {
                val period = reminders.firstOrNull { it.kind == ReminderKind.PERIOD_DUE && it.enabled }
                    ?: reminders.firstOrNull { it.kind == ReminderKind.PERIOD_DUE }
                val daily = reminders.firstOrNull { it.kind == ReminderKind.DAILY_LOG && it.enabled }
                    ?: reminders.firstOrNull { it.kind == ReminderKind.DAILY_LOG }
                prefs[periodReminder] = period?.enabled ?: false
                prefs[periodReminderDaysBefore] = period?.daysBefore ?: 2
                prefs[dailyReminder] = daily?.enabled ?: false
                prefs[dailyReminderTime] = (daily?.time ?: LocalTime(20, 0)).toJavaLocalTime().toString()
            }
        }
    }

    private fun read(prefs: Preferences) = AppSettings(
        onboardingDone = prefs[onboardingDone] ?: false,
        accent = Accent.entries.firstOrNull { it.name == prefs[accent] } ?: Accent.CORAL,
        lockEnabled = prefs[lockEnabled] ?: false,
        lockTimeout = prefs[lockTimeout]?.let(LockTimeout::valueOf) ?: LockTimeout.ONE_MINUTE,
        periodReminder = prefs[periodReminder] ?: false,
        periodReminderDaysBefore = prefs[periodReminderDaysBefore] ?: 2,
        dailyReminder = prefs[dailyReminder] ?: false,
        dailyReminderTime = prefs[dailyReminderTime]?.let { JavaLocalTime.parse(it).toKotlinLocalTime() } ?: LocalTime(20, 0),
        explicitNotifications = prefs[explicitNotifications] ?: false,
        lastNotifiedPeriodId = prefs[lastNotifiedPeriodId],
        remindersMigrated = prefs[remindersMigrated] ?: false,
        autoBackupFolder = prefs[autoBackupFolder],
        autoBackupFolderName = prefs[autoBackupFolderName],
        autoBackupInterval = AutoBackupInterval.entries.firstOrNull { it.name == prefs[autoBackupInterval] } ?: AutoBackupInterval.WEEKLY,
        autoBackupPassword = prefs[autoBackupPassword],
        autoBackupLast = prefs[autoBackupLast]?.let(::parseDate),
        autoBackupFailed = prefs[autoBackupFailed] ?: false,
        homeRing = prefs[homeRing] ?: false,
        supported = prefs[supported] ?: false,
        themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[themeMode] } ?: ThemeMode.SYSTEM,
        firstUse = prefs[firstUse]?.let(::parseDate),
        ratingAsked = prefs[ratingAsked]?.let(::parseDate),
        ratingAsks = prefs[ratingAsks] ?: 0,
        homeCardFolded = prefs[homeCardFolded] ?: false,
        tipsSeen = prefs[tipsSeen] ?: false,
        askedEndFor = prefs[askedEndFor],
        askedStartAfter = prefs[askedStartAfter],
    )

    private fun MutablePreferences.set(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun parseDate(text: String): LocalDate = JavaLocalDate.parse(text).toKotlinLocalDate()

    private companion object {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val accent = stringPreferencesKey("accent")
        val lockEnabled = booleanPreferencesKey("lock_enabled")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val periodReminder = booleanPreferencesKey("period_reminder")
        val periodReminderDaysBefore = intPreferencesKey("period_reminder_days_before")
        val dailyReminder = booleanPreferencesKey("daily_reminder")
        val dailyReminderTime = stringPreferencesKey("daily_reminder_time")
        val explicitNotifications = booleanPreferencesKey("explicit_notifications")
        val lastNotifiedPeriodId = longPreferencesKey("last_notified_period_id")
        val remindersMigrated = booleanPreferencesKey("reminders_migrated")
        val autoBackupFolder = stringPreferencesKey("auto_backup_folder")
        val autoBackupFolderName = stringPreferencesKey("auto_backup_folder_name")
        val autoBackupInterval = stringPreferencesKey("auto_backup_interval")
        val autoBackupPassword = stringPreferencesKey("auto_backup_password")
        val autoBackupLast = stringPreferencesKey("auto_backup_last")
        val autoBackupFailed = booleanPreferencesKey("auto_backup_failed")
        val homeRing = booleanPreferencesKey("home_ring")
        val supported = booleanPreferencesKey("supported")
        val themeMode = stringPreferencesKey("theme_mode")
        val firstUse = stringPreferencesKey("first_use")
        val ratingAsked = stringPreferencesKey("rating_asked")
        val ratingAsks = intPreferencesKey("rating_asks")
        val homeCardFolded = booleanPreferencesKey("home_card_folded")
        val tipsSeen = booleanPreferencesKey("tips_seen")
        val askedEndFor = longPreferencesKey("asked_end_for")
        val askedStartAfter = longPreferencesKey("asked_start_after")
    }
}
