package org.freeperiod.app.ui.settings

import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.app.ui.day.entryAppearance
import org.freeperiod.app.ui.day.builtInEntryItems
import org.freeperiod.engine.UiOverride

@Composable
fun AppearanceScreen(accent: Accent, onAccent: (Accent) -> Unit, onBack: () -> Unit, overrides: List<UiOverride> = emptyList(),
    themeMode: ThemeMode = ThemeMode.SYSTEM, onThemeMode: (ThemeMode) -> Unit = {}) {
    var preview by remember(accent) { mutableStateOf(accent) }
    val dark = themeMode.isDark()
    FreePeriodTheme(darkTheme = dark, accent = preview) {
        Surface(color = LocalDaylight.current.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FpTopBar(stringResource(Res.string.appearance), onBack)
                Text(stringResource(Res.string.accent_colour_intro), style = MaterialTheme.typography.bodyMedium, color = LocalDaylight.current.muted)
                Text(stringResource(Res.string.theme_mode), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FpChip(themeMode == mode, { onThemeMode(mode) }, stringResource(themeModeLabel(mode)), Modifier.weight(1f))
                    }
                }
                Text(stringResource(Res.string.accent_colour), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Accent.entries.chunked(if (LocalDensity.current.fontScale >= 1.3f) 2 else 3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { option ->
                                val t = daylightTokens(option, dark)
                                val active = preview == option
                                Surface(Modifier.weight(1f), shape = if (active) FpShapes.selectedChip else FpShapes.chip,
                                    color = if (active) t.accent.container else t.surface,
                                    contentColor = if (active) t.accent.onContainer else t.ink,
                                    border = BorderStroke(if (active) 2.dp else 1.dp, if (active) t.accent.selectedChipBorder else t.line)) {
                                    Column(Modifier.selectable(active, role = Role.RadioButton, onClick = { preview = option; onAccent(option) })
                                        .padding(8.dp).heightIn(min = 72.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                                        Surface(Modifier.size(36.dp), color = t.accent.accent, shape = CircleShape,
                                            border = BorderStroke(1.dp, t.accent.periodBorder)) {}
                                        Text(stringResource(accentLabel(option)), style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                }
                AccentPreview(overrides)
            }
        }
    }
}

internal fun themeModeLabel(mode: ThemeMode): StringResource = when (mode) {
    ThemeMode.SYSTEM -> Res.string.theme_system
    ThemeMode.LIGHT -> Res.string.theme_light
    ThemeMode.DARK -> Res.string.theme_dark
}

internal fun accentLabel(accent: Accent): StringResource = when (accent) {
    Accent.CORAL -> Res.string.accent_coral
    Accent.PLUM -> Res.string.accent_plum
    Accent.SAGE -> Res.string.accent_sage
    Accent.OCEAN -> Res.string.accent_ocean
    Accent.OCHRE -> Res.string.accent_ochre
    Accent.INK -> Res.string.accent_ink
    Accent.FOREST -> Res.string.accent_forest
    Accent.COBALT -> Res.string.accent_cobalt
    Accent.RUST -> Res.string.accent_rust
}

/** A small, clearly labelled sample (not a working screen): it ignores touches and shows the accent at a glance. */
@Composable
private fun AccentPreview(overrides: List<UiOverride>) {
    val t = LocalDaylight.current
    Surface(Modifier.fillMaxWidth().padding(top = 14.dp)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
        .clearAndSetSemantics {}, shape = FpShapes.card, color = t.background, border = BorderStroke(1.dp, t.line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = t.accent.accent, contentColor = t.accent.onAccent) {
                Text(stringResource(Res.string.appearance_preview), Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("12", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
                    Text(stringResource(Res.string.wordmark_stop), Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.displayMedium.copy(fontFamily = DmSans), color = t.accent.accent)
                }
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(true, true, false, false).forEachIndexed { index, period ->
                        Box(Modifier.size(26.dp).then(
                            if (period) Modifier.background(t.accent.periodFill, CircleShape).border(1.dp, t.accent.periodBorder, CircleShape)
                            else if (index == 2) Modifier.border(2.dp, t.accent.todayRing, CircleShape)
                            else Modifier.border(1.dp, t.predicted, CircleShape)))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                builtInEntryItems("mood").filter { it.name in setOf("OKAY", "GOOD") }
                    .sortedBy { item -> overrides.find { it.key == item.key }?.sortOrder ?: item.order }.forEach { item ->
                        FpChip(item.name == "GOOD", {}, entryAppearance(item.key, item.label, item.icon, overrides).label, Modifier.weight(1f))
                    }
            }
            FpButton({}, Modifier.fillMaxWidth()) { Text(stringResource(Res.string.log_today)) }
        }
    }
    Text(stringResource(Res.string.appearance_preview_hint), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall,
        color = t.muted, textAlign = TextAlign.Center)
}
