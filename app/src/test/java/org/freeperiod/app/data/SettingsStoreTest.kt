package org.freeperiod.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.datetime.LocalTime
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var scope: CoroutineScope
    private lateinit var settingsStore: SettingsStore
    private val file get() = File(temporary.root, "settings.preferences_pb")

    @Before fun createStore() { settingsStore = openStore() }
    @After fun closeStore() = runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }

    private fun openStore(): SettingsStore {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    @Test fun defaultsMatchSpec() = runBlocking {
        val settings = settingsStore.settings.first()
        assertEquals(AppSettings(), settings)
        assertFalse(settings.onboardingDone)
        assertEquals(Accent.CORAL, settings.accent)
        assertFalse(settings.lockEnabled)
        assertEquals(LockTimeout.ONE_MINUTE, settings.lockTimeout)
        assertFalse(settings.periodReminder)
        assertEquals(2, settings.periodReminderDaysBefore)
        assertFalse(settings.dailyReminder)
        assertEquals(LocalTime(20, 0), settings.dailyReminderTime)
        assertFalse(settings.explicitNotifications)
        assertNull(settings.lastNotifiedPeriodId)
    }

    @Test fun theSupportThankYouPersists() = runBlocking {
        assertFalse(settingsStore.settings.first().supported)
        settingsStore.update { it.copy(supported = true) }
        scope.coroutineContext[Job]!!.cancelAndJoin()
        settingsStore = openStore()
        assertTrue(settingsStore.settings.first().supported)
    }

    @Test fun accentPersists() = runBlocking {
        for (accent in Accent.entries) {
            settingsStore.update { it.copy(accent = accent) }
            scope.coroutineContext[Job]!!.cancelAndJoin()
            settingsStore = openStore()
            assertEquals(accent, settingsStore.settings.first().accent)
        }
    }

    @Test fun themeModeDefaultsToSystemAndPersists() = runBlocking {
        assertEquals(ThemeMode.SYSTEM, settingsStore.settings.first().themeMode)
        for (mode in ThemeMode.entries) {
            settingsStore.update { it.copy(themeMode = mode) }
            scope.coroutineContext[Job]!!.cancelAndJoin()
            settingsStore = openStore()
            assertEquals(mode, settingsStore.settings.first().themeMode)
        }
    }

    @Test fun updatePersists() = runBlocking {
        val expected = AppSettings(true, Accent.PLUM, true, LockTimeout.FIVE_MINUTES,
            true, 4, true, LocalTime(8, 15), true, 42)
        settingsStore.update { expected }
        scope.coroutineContext[Job]!!.cancelAndJoin()
        assertEquals(expected, openStore().settings.first())
    }
}
