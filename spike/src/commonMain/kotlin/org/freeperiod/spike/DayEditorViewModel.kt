package org.freeperiod.spike

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class DayEditorViewModel(private val dao: DayLogDao, epochDay: Long) : ViewModel() {
    var draft by mutableStateOf<DayLogEntity?>(null)
        private set
    var storageError by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            try {
                draft = dao.get(epochDay) ?: DayLogEntity(epochDay)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                storageError = true
            }
        }
    }

    fun edit(update: (DayLogEntity) -> DayLogEntity) {
        if (!saving && !saved) draft = draft?.let(update)
    }

    fun save() {
        val entry = draft ?: return
        if (saving || saved) return
        saving = true
        storageError = false
        viewModelScope.launch {
            try {
                dao.upsert(entry)
                saved = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                storageError = true
            } finally {
                saving = false
            }
        }
    }
}
