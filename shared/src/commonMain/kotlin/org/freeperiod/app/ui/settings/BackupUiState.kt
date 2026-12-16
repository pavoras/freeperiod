package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DateTimeUnit.Companion.MONTH
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.freeperiod.engine.backup.*
import org.freeperiod.engine.export.CsvExport

data class BackupSummary(val periods: Int, val days: Int)

data class BackupUiState(
    val busy: Boolean = false,
    val awaitingDocument: Boolean = false,
    val restoreFileSelected: Boolean = false,
    val summary: BackupSummary? = null,
    val message: StringResource? = null,
    val error: Boolean = false,
)

sealed interface DocumentRequest {
    data class Create(val filename: String, val mime: String) : DocumentRequest
    data object Open : DocumentRequest
}

fun decodeMessage(result: DecodeResult): StringResource? = when (result) {
    is DecodeResult.Ok -> null
    DecodeResult.NotABackup -> Res.string.restore_not_backup
    DecodeResult.UnsupportedVersion -> Res.string.restore_unsupported
    DecodeResult.WrongPasswordOrCorrupt -> Res.string.restore_password_or_corrupt
    DecodeResult.InvalidContent -> Res.string.restore_invalid
}
