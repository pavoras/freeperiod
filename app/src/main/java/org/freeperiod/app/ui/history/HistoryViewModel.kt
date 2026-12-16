package org.freeperiod.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.freeperiod.app.atDay
import org.freeperiod.app.lengthOfMonth
import org.freeperiod.app.minusMonths
import org.freeperiod.app.plusMonths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.app.data.Repository
import org.freeperiod.app.ui.day.*
import org.freeperiod.app.currentDate
import org.freeperiod.app.daysBetween
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

class HistoryViewModel(private val repository: Repository, private val clock: () -> LocalDate = { currentDate() }) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryUiState(today = clock()))
    val state = mutableState.asStateFlow()
    private var pending: Job? = null

    init {
        viewModelScope.launch {
            merge(repository.periods.map { Unit }, repository.dayLogs.map { Unit }, repository.situation.map { Unit }, repository.hintDismissals.map { Unit }, repository.overrides.map { Unit }, repository.tags.map { Unit },
                repository.customCategories.map { Unit }).collect { refresh().join() }
        }
    }

    fun refresh(): Job = enqueue { reload() }
    fun onResume(): Job = refresh()

    fun setCycleIncluded(id: Long, included: Boolean): Job = enqueue {
        mutableState.update { it.copy(writing = true, error = false) }
        val period = requireNotNull(repository.snapshot().periods.find { it.id == id })
        repository.updatePeriod(period.copy(cycleUse = if (included) CycleUse.INCLUDE else CycleUse.EXCLUDE)).getOrThrow()
        reload()
    }

    fun dismissLongCycleHint(id: Long): Job = enqueue { repository.dismissLongCycleHint(id); reload() }

    private suspend fun reload() { mutableState.value = historyState(repository.snapshot(), clock()) }

    private fun enqueue(action: suspend () -> Unit): Job {
        val previous = pending
        return viewModelScope.launch {
            previous?.join()
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, error = true) }
            } finally {
                mutableState.update { it.copy(writing = false) }
            }
        }.also { pending = it }
    }
}
