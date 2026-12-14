package org.freeperiod.app.data

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.freeperiod.app.backup.AutoBackupInterval
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Keep the process-wide preferences delegate isolated from tests that start FreePeriodApp.
@Config(sdk = [35], application = Application::class, instrumentedPackages = ["org.freeperiod.app.data"])
class DeviceSettingsGoldenTest {
    @get:Rule val temporary = TemporaryFolder()
    private val fixture get() = goldenFixture("datastore/device_settings.preferences_pb")
    private val expected = AppSettings(
        onboardingDone = true,
        accent = Accent.PLUM,
        lockEnabled = true,
        lockTimeout = LockTimeout.FIVE_MINUTES,
        periodReminder = true,
        periodReminderDaysBefore = 4,
        dailyReminder = true,
        dailyReminderTime = LocalTime(8, 15),
        explicitNotifications = true,
        lastNotifiedPeriodId = 42,
        remindersMigrated = true,
        autoBackupFolder = "content://example.invalid/tree/golden",
        autoBackupFolderName = "Archiv für Café 🌙",
        autoBackupInterval = AutoBackupInterval.DAILY,
        autoBackupPassword = "synthetic-sealed-value",
        autoBackupLast = LocalDate.parse("2024-02-29"),
        autoBackupFailed = true,
        homeRing = true,
        supported = true,
        themeMode = ThemeMode.DARK,
        firstUse = LocalDate.parse("2024-02-28"),
        ratingAsked = LocalDate.parse("2024-04-04"),
        ratingAsks = 3,
        homeCardFolded = true,
        tipsSeen = true,
        askedEndFor = 7,
        askedStartAfter = 43,
    )

    @Test fun appReadsEveryKeyAtTheLiteralDeviceSettingsPath() = runBlocking {
        val files = temporary.newFolder()
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = files
        }
        // Only this location contains a file. A path or file name change reads defaults instead.
        fixture.copyTo(files.resolve("datastore/device_settings.preferences_pb"))
        assertEquals(expected, SettingsStore(context).settings.first())
    }

    @Test fun appWritesTheSamePreferencesBytes() = runBlocking<Unit> {
        val written = temporary.root.resolve("device_settings.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { written }
            SettingsStore(store).update { expected }
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
        if (System.getenv("FREEPERIOD_REGENERATE_SETTINGS_GOLDEN") == "1") {
            written.copyTo(fixture, overwrite = true)
        } else {
            assertArrayEquals(fixture.readBytes(), written.readBytes())
        }
    }
}
