package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.ThemeMode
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
