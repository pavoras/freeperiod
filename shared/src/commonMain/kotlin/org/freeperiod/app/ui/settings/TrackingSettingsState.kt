package org.freeperiod.app.ui.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.freeperiod.app.data.ItemSetCategory
import org.freeperiod.app.data.PAIN_DIARY
import org.freeperiod.app.ui.day.EntryCategory
import org.freeperiod.app.ui.day.builtInCategories
import org.freeperiod.app.ui.day.dayEntryState
import org.freeperiod.app.ui.day.entryCategories
import org.freeperiod.app.ui.day.hiddenByDefault
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings

const val PAIN_DIARY_DAILY = "${PAIN_DIARY}daily"

data class TrackingSettingsState(val data: BackupData = BackupData(periods = emptyList(), dayLogs = emptyList(), tags = emptyList(), settings = BackupSettings(null, false)), val loading: Boolean = true, val error: Boolean = false)
