package org.freeperiod.app.ui.today

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import org.freeperiod.app.ui.theme.LocalDaylight

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayLegend(modifier: Modifier = Modifier, scheduledBreak: Boolean = false, higherChance: Boolean = false,
    possible: Boolean = false, onEstimateInfo: () -> Unit = {}) {
    val t = LocalDaylight.current
    val colors = todayFillColors(t)
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOfNotNull(Res.string.legend_period, if (scheduledBreak) Res.string.timeline_scheduled_break else Res.string.legend_predicted,
            Res.string.legend_possible.takeIf { possible }, Res.string.legend_today, Res.string.legend_entry)
            .forEach { label ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Canvas(Modifier.size(12.dp)) {
                        when (label) {
                            Res.string.legend_period -> { drawCircle(colors.fill); colors.edge?.let { drawCircle(it, style = Stroke(1.dp.toPx())) } }
                            Res.string.legend_possible -> drawCircle(t.predicted.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 2.5.dp.toPx()))))
                            Res.string.legend_today -> drawCircle(t.accent.todayRing, style = Stroke(1.5.dp.toPx()))
                            Res.string.legend_entry -> drawCircle(t.ink, radius = 2.dp.toPx())
                            else -> drawCircle(t.predicted, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))))
                        }
                    }
                    Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = t.muted)
                }
            }
        // The only place this estimate is described; the info opens the "not a medical device" note.
        if (higherChance) Row(Modifier.clickable(onClickLabel = stringResource(Res.string.pregnancy_chance_info), onClick = onEstimateInfo),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(12.dp)) {
                drawLine(t.muted, Offset(3.dp.toPx(), center.y), Offset(9.dp.toPx(), center.y),
                    strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            Text(stringResource(Res.string.legend_pregnancy_chance), Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelSmall, color = t.muted)
            Icon(painterResource(Res.drawable.ic_fp_about), stringResource(Res.string.pregnancy_chance_info),
                Modifier.size(18.dp), tint = t.muted)
        }
    }
}
