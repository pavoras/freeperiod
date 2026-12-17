package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.freeperiod.app.backup.AutoBackupInterval

data class AutoBackupUiState(
    val on: Boolean = false,
    val folderName: String? = null,
    val interval: AutoBackupInterval = AutoBackupInterval.WEEKLY,
    val last: LocalDate? = null,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val message: StringResource? = null,
    val error: Boolean = false,
)
