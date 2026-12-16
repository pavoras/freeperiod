package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.app.data.AppSettings
import org.freeperiod.app.data.LockTimeout
import kotlin.math.roundToInt
import org.freeperiod.engine.PeriodRules
import org.freeperiod.engine.Stats
import org.freeperiod.engine.backup.*

data class SettingsUiState(
    val typicalCycleLength: Int? = null,
    val predictionsPaused: Boolean = false,
    val accent: Accent = Accent.CORAL,
    val loading: Boolean = true,
    val writing: Boolean = false,
    val message: StringResource? = null,
    val device: AppSettings = AppSettings(),
    val lockCanEnable: Boolean = false,
    /** Median of the recent logged cycles, as the prediction uses it; null until one full cycle exists. */
    val measuredCycleLength: Int? = null,
    val measuredCycles: Int = 0,
)

class SettingsViewModel(private val repository: Repository, private val settings: SettingsStore,
    private val canLock: () -> Boolean = { false }, private val autoBackupOff: suspend () -> Unit = {}) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val state = mutableState.asStateFlow()
    private var pending: Job? = null

    init {
        viewModelScope.launch {
            combine(repository.domainSettings, settings.settings, repository.periods) { domain, device, periods ->
                val lengths = PeriodRules.cycles(periods).filter { it.eligible }.takeLast(12).map { it.length }
                SettingsUiState(domain.typicalCycleLength, domain.predictionsPaused, device.accent, loading = false,
                    device = device, lockCanEnable = canLock(),
                    measuredCycleLength = lengths.takeIf { it.isNotEmpty() }?.let { Stats.median(it.takeLast(6)).roundToInt() },
                    measuredCycles = lengths.size)
            }.catch { mutableState.update { it.copy(loading = false, message = Res.string.error_storage) } }
                .collect { value -> mutableState.update { value.copy(writing = it.writing, message = it.message) } }
        }
    }

    fun setTypicalLength(length: Int?): Job = enqueue {
        require(length == null || length in 15..90)
        repository.updateDomainSettings(repository.snapshot().settings.copy(typicalCycleLength = length))
    }

    fun setPaused(paused: Boolean): Job = enqueue {
        repository.updateDomainSettings(repository.snapshot().settings.copy(predictionsPaused = paused))
    }

    fun setAccent(accent: Accent): Job = enqueue { settings.update { it.copy(accent = accent) } }
    fun setThemeMode(mode: ThemeMode): Job = enqueue { settings.update { it.copy(themeMode = mode) } }
    fun setPeriodReminder(enabled: Boolean): Job = enqueue { settings.update { it.copy(periodReminder = enabled) } }
    fun setReminderDays(days: Int): Job = enqueue {
        require(days in 1..5)
        settings.update { it.copy(periodReminderDaysBefore = days) }
    }
    fun setDailyReminder(enabled: Boolean): Job = enqueue { settings.update { it.copy(dailyReminder = enabled) } }
    fun setReminderTime(time: LocalTime): Job = enqueue { settings.update { it.copy(dailyReminderTime = time) } }
    fun setExplicitNotifications(enabled: Boolean): Job = enqueue { settings.update { it.copy(explicitNotifications = enabled) } }
    fun setLockEnabled(enabled: Boolean): Job = enqueue {
        if (enabled && !canLock()) {
            mutableState.update { it.copy(message = Res.string.lock_unavailable) }
        } else settings.update { it.copy(lockEnabled = enabled) }
    }
    fun setLockTimeout(timeout: LockTimeout): Job = enqueue { settings.update { it.copy(lockTimeout = timeout) } }

    fun deleteAllData(): Job = enqueue {
        repository.replaceAll(BackupData(periods = emptyList(), dayLogs = emptyList(), tags = emptyList(),
            settings = BackupSettings(null, false)))
        // Deleting everything also forgets the automatic-backup folder and password.
        autoBackupOff()
        mutableState.update { it.copy(message = Res.string.data_deleted) }
    }

    private fun enqueue(action: suspend () -> Unit): Job {
        val previous = pending
        return viewModelScope.launch {
            previous?.join()
            mutableState.update { it.copy(writing = true, message = null) }
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutableState.update { it.copy(message = Res.string.error_storage) } }
            finally { mutableState.update { it.copy(writing = false) } }
        }.also { pending = it }
    }
}
