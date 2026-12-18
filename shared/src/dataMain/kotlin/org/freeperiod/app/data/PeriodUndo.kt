package org.freeperiod.app.data

import org.freeperiod.engine.PeriodChange
import org.freeperiod.engine.PeriodEdit
import org.freeperiod.engine.PeriodEditResult
import org.freeperiod.engine.PeriodStep

/**
 * Saves period edits and takes them back step by step, newest first. One instance per screen visit (an editing
 * session). An undo is skipped, and the history dropped, when the periods were changed elsewhere meanwhile.
 * Not thread-safe: callers run one edit at a time.
 */
class PeriodUndo(private val repository: Repository) {
    private val steps = ArrayDeque<PeriodStep>()

    val canUndo: Boolean get() = steps.isNotEmpty()

    /** Saves [result]; false when it changes nothing. */
    suspend fun save(result: PeriodEditResult): Boolean {
        if (result.change == PeriodChange.UNCHANGED || result.steps.isEmpty()) return false
        repository.replacePeriods(result.steps.first().before, result.periods).getOrThrow()
        steps.addAll(result.steps)
        return true
    }

    /** Takes back the newest step; false when there is none or the periods changed elsewhere. */
    suspend fun undo(): Boolean {
        val step = steps.removeLastOrNull() ?: return false
        if (!PeriodEdit.sameDays(repository.snapshot().periods, step.after)) {
            steps.clear()
            return false
        }
        repository.replacePeriods(step.after, step.before).getOrThrow()
        return true
    }

    fun clear() = steps.clear()
}
