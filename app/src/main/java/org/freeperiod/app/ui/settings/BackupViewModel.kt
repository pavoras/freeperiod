package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import org.freeperiod.app.backup.BackupPassword
import org.freeperiod.app.backup.BackupTooLargeException
import org.freeperiod.app.backup.DocumentIo
import org.freeperiod.app.data.Repository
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

internal fun decodeMessage(result: DecodeResult): StringResource? = when (result) {
    is DecodeResult.Ok -> null
    DecodeResult.NotABackup -> Res.string.restore_not_backup
    DecodeResult.UnsupportedVersion -> Res.string.restore_unsupported
    DecodeResult.WrongPasswordOrCorrupt -> Res.string.restore_password_or_corrupt
    DecodeResult.InvalidContent -> Res.string.restore_invalid
}

class BackupViewModel(
    private val repository: Repository,
    private val io: DocumentIo,
    private val clock: () -> LocalDate,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupUiState())
    val state = mutableState.asStateFlow()
    private val requests = Channel<DocumentRequest>(Channel.BUFFERED)
    val documents = requests.receiveAsFlow()
    private data class Output(val filename: String, val mime: String, val bytes: ByteArray)
    private var outputs = emptyList<Output>()
    private var reading = false
    private var restoreBytes: ByteArray? = null
    private var replacement: BackupData? = null
    /** Message after the last file is saved (backup, CSV or summary). */
    private var saved = Res.string.backup_saved

    fun createBackup(password: String, confirm: String): Job = operation(Res.string.file_write_error) {
        when (val problem = BackupPassword.problem(password, confirm)) {
            null -> {
                val snapshot = repository.snapshot()
                val secret = BackupPassword.effective(password)
                val bytes = try {
                    withContext(Dispatchers.Default) { BackupCodec.encode(snapshot, secret) }
                } finally { secret.fill('\u0000') }
                saved = Res.string.backup_saved
                outputs = listOf(Output("freeperiod-${clock()}.fpbackup", "application/octet-stream", bytes))
                requestOutput()
            }
            else -> message(problem, true)
        }
    }

    fun openRestore() {
        if (state.value.busy || state.value.awaitingDocument) return
        clearRestore()
        reading = true
        mutableState.value = BackupUiState(awaitingDocument = true)
        requests.trySend(DocumentRequest.Open)
    }

    fun restoreDocument(uri: Uri?): Job {
        if (!reading) {
            message(Res.string.file_read_error, true)
            return viewModelScope.launch { }
        }
        reading = false
        mutableState.update { it.copy(awaitingDocument = false) }
        // A cancelled picker (null) is not an error: nothing was chosen.
        return operation(Res.string.file_read_error) {
            if (uri != null) {
                restoreBytes = io.read(uri)
                mutableState.update { it.copy(restoreFileSelected = true) }
            }
        }
    }

    fun decodeRestore(password: String): Job = operation(Res.string.restore_invalid) {
        val bytes = restoreBytes ?: return@operation
        replacement = null
        mutableState.update { it.copy(summary = null) }
        // The default password first (backups made with an empty field), then what was typed.
        var decoded: DecodeResult = DecodeResult.WrongPasswordOrCorrupt
        for (candidate in BackupPassword.candidates(password)) {
            val secret = candidate.toCharArray()
            decoded = try {
                withContext(Dispatchers.Default) { BackupCodec.decode(bytes, secret, clock) }
            } finally { secret.fill('\u0000') }
            if (decoded != DecodeResult.WrongPasswordOrCorrupt) break
        }
        when {
            decoded == DecodeResult.WrongPasswordOrCorrupt && password.isEmpty() -> message(Res.string.restore_password_needed, true)
            else -> showDecoded(decoded)
        }
    }

    private fun showDecoded(decoded: DecodeResult) {
        when (decoded) {
            is DecodeResult.Ok -> {
                replacement = decoded.data
                mutableState.update { it.copy(summary = BackupSummary(decoded.data.periods.size, decoded.data.dayLogs.size)) }
                restoreBytes?.fill(0)
                restoreBytes = null
            }
            else -> message(requireNotNull(decodeMessage(decoded)), true)
        }
    }

    fun confirmRestore(): Job {
        if (replacement == null) return viewModelScope.launch { }
        return operation(Res.string.error_storage) {
            repository.replaceAll(requireNotNull(replacement))
            clearRestore()
            message(Res.string.restore_done)
        }
    }

    fun cancelRestore() {
        if (!state.value.busy && !state.value.awaitingDocument) {
            clearRestore()
            mutableState.value = BackupUiState()
        }
    }

    fun exportCsv(): Job = operation(Res.string.file_write_error) {
        val data = repository.snapshot()
        val date = clock()
        outputs = withContext(Dispatchers.Default) {
            listOf(Output("freeperiod-$date.csv", "text/csv",
                CsvExport.export(data.periods, data.dayLogs, data.tags, data.customCategories, date).toByteArray()))
        }
        saved = Res.string.csv_saved
        requestOutput()
    }

    /** Summary of entries for the last [months] (0 = everything); [render] draws the PDF outside the ViewModel. */
    fun exportSummary(months: Int, render: (BackupData, LocalDate, LocalDate) -> ByteArray): Job = operation(Res.string.file_write_error) {
        val data = repository.snapshot()
        val today = clock()
        val first = (data.periods.map { it.start } + data.dayLogs.map { it.date }).minOrNull() ?: today
        val from = if (months == 0) minOf(first, today) else today.minus(months.toLong(), MONTH).plus(1, DAY)
        val bytes = withContext(Dispatchers.Default) { render(data, from, today) }
        saved = Res.string.summary_saved
        outputs = listOf(Output("freeperiod-summary-$today.pdf", "application/pdf", bytes))
        requestOutput()
    }

    fun createdDocument(uri: Uri?): Job {
        if (outputs.isEmpty() || !state.value.awaitingDocument) {
            message(Res.string.file_write_error, true)
            return viewModelScope.launch { }
        }
        mutableState.update { it.copy(awaitingDocument = false) }
        return operation(Res.string.file_write_error) {
            if (uri == null) {
                clearOutputs()
                message(Res.string.file_write_error, true)
                return@operation
            }
            val output = outputs.first()
            io.write(uri, output.bytes)
            output.bytes.fill(0)
            outputs = outputs.drop(1)
            if (outputs.isNotEmpty()) requestOutput()
            else message(saved)
        }
    }

    fun documentLaunchFailed() {
        val wasReading = reading
        reading = false
        clearOutputs()
        mutableState.update { it.copy(awaitingDocument = false) }
        message(if (wasReading) Res.string.file_read_error else Res.string.file_write_error, true)
    }

    private fun requestOutput() {
        val next = outputs.first()
        mutableState.update { it.copy(awaitingDocument = true) }
        requests.trySend(DocumentRequest.Create(next.filename, next.mime))
    }

    private fun message(label: StringResource, error: Boolean = false) {
        mutableState.update { it.copy(message = label, error = error) }
    }

    private fun clearRestore() {
        restoreBytes?.fill(0)
        restoreBytes = null
        replacement = null
        mutableState.update { it.copy(summary = null, restoreFileSelected = false) }
    }

    private fun clearOutputs() {
        outputs.forEach { it.bytes.fill(0) }
        outputs = emptyList()
    }

    private fun operation(failure: StringResource, action: suspend () -> Unit): Job = viewModelScope.launch {
        if (state.value.busy || state.value.awaitingDocument) return@launch
        mutableState.update { it.copy(busy = true, message = null, error = false) }
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: BackupTooLargeException) {
            message(Res.string.restore_too_large, true)
        } catch (_: Exception) {
            clearOutputs()
            message(failure, true)
        } finally {
            mutableState.update { it.copy(busy = false) }
        }
    }

    override fun onCleared() {
        clearRestore()
        clearOutputs()
        requests.close()
    }
}
