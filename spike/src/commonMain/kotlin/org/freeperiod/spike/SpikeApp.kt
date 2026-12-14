package org.freeperiod.spike

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.catch
import kotlinx.serialization.Serializable
import org.freeperiod.spike.resources.Res
import org.freeperiod.spike.resources.error_storage
import org.freeperiod.spike.resources.history_tab_entries
import org.freeperiod.spike.resources.restore_days
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Serializable
private data object Days

@Serializable
private data class EditDay(val epochDay: Long)

@Composable
internal fun SpikeApp(dao: DayLogDao, days: Map<Long, String>) {
    val navigation = rememberNavController()
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            NavHost(navigation, startDestination = Days, modifier = Modifier.safeDrawingPadding()) {
                composable<Days> {
                    DayList(dao, days) { navigation.navigate(EditDay(it)) }
                }
                composable<EditDay> { entry ->
                    val epochDay = entry.toRoute<EditDay>().epochDay
                    val editor = viewModel { DayEditorViewModel(dao, epochDay) }
                    DayEditor(days.getValue(epochDay), editor) { navigation.popBackStack() }
                }
            }
        }
    }
}

@Composable
private fun DayList(dao: DayLogDao, days: Map<Long, String>, open: (Long) -> Unit) {
    val count by produceState<Result<Int>?>(null, dao) {
        dao.observeCount()
            .catch { value = Result.failure(it) }
            .collect { value = Result.success(it) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.history_tab_entries), style = MaterialTheme.typography.headlineMedium)
        count?.onSuccess { logged ->
            Text(pluralStringResource(Res.plurals.restore_days, logged, logged))
        }?.onFailure {
            Text(stringResource(Res.string.error_storage), color = MaterialTheme.colorScheme.error)
        }
        days.entries.forEachIndexed { index, (epochDay, label) ->
            OutlinedButton(onClick = { open(epochDay) }, modifier = Modifier.fillMaxWidth().testTag("day-$index")) {
                Text(label)
            }
        }
    }
}
