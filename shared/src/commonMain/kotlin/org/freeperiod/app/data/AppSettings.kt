package org.freeperiod.app.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.freeperiod.app.backup.AutoBackupInterval
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode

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
