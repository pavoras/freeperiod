package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.freeperiod.engine.Period
import org.freeperiod.engine.DayLog
import org.freeperiod.engine.importing.*

data class ImportUiState(
    val periods: List<Period> = emptyList(),
    val formats: List<CsvDateFormat> = emptyList(),
    val busy: Boolean = false,
    val error: StringResource? = null,
    val imported: Int? = null,
    val skipped: Int = 0,
    val dayLogs: List<DayLog> = emptyList(),
    /** A Flo ZIP was chosen and needs the password from Flo's e-mail. */
    val floPassword: Boolean = false,
    /** A note on what the chosen file leaves out (shown with the preview). */
    val notice: StringResource? = null,
    /** Entries from another app keep what is already logged instead of replacing it. */
    val merges: Boolean = false,
)
