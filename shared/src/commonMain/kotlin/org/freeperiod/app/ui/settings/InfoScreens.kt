package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.onIos
import org.jetbrains.compose.resources.StringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import org.freeperiod.shared.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import org.freeperiod.app.support.SupportState
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.theme.*

object AppLinks {
    const val PRIVACY_URL = "https://pavoras.github.io/freeperiod/privacy/"
    const val SOURCE_URL = "https://github.com/pavoras/freeperiod"
}

@Composable
fun PrivacyScreen(onBack: () -> Unit, onPolicyLink: () -> Unit, purchases: Boolean = false) {
    Column(Modifier.fillMaxSize().background(LocalDaylight.current.background).verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsPageHeader(Res.string.privacy_policy, onBack)
        FpCard { MedicalDisclaimer(Modifier.padding(16.dp)) }
        FpCard { Text(stringResource(Res.string.privacy_storage), Modifier.padding(16.dp)) }
        Text(stringResource(if (onIos) Res.string.privacy_offline_ios else Res.string.privacy_offline))
        if (purchases) Text(stringResource(Res.string.privacy_purchases))
        Text(stringResource(Res.string.privacy_files))
        Text(stringResource(Res.string.privacy_delete))
        Text(stringResource(Res.string.privacy_contact))
        TextButton(onClick = onPolicyLink) { Text(stringResource(Res.string.privacy_web_link)) }
    }
}

@Composable
fun AboutScreen(version: String, onBack: () -> Unit, onSourceLink: () -> Unit, storeLibrary: StringResource? = null) {
    Column(Modifier.fillMaxSize().background(LocalDaylight.current.background).verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsPageHeader(Res.string.about, onBack)
        Text(stringResource(Res.string.app_name), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(Res.string.about_version, version))
        FpCard { Text(stringResource(Res.string.about_license), Modifier.padding(16.dp)) }
        TextButton(onClick = onSourceLink) { Text(stringResource(Res.string.about_source)) }
        MedicalDisclaimer()
        Text(stringResource(Res.string.about_open_source), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.about_libraries))
        storeLibrary?.let { Text(stringResource(it)) }
    }
}

/** The optional one-time support purchase (Play builds only); it unlocks nothing. */
@Composable
fun SupportScreen(support: SupportState, onBack: () -> Unit, onBuy: (String) -> Unit) {
    val t = LocalDaylight.current
    val haptics = LocalHapticFeedback.current
    val hearts = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    // Only a purchase made while the page is open celebrates, not reopening the page afterwards.
    var celebrated by rememberSaveable { mutableIntStateOf(support.celebration) }
    LaunchedEffect(support.celebration) {
        if (support.celebration <= celebrated) return@LaunchedEffect
        celebrated = support.celebration
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        launch { pop.snapTo(0.88f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
        hearts.playThankYou()
    }
    Box(Modifier.fillMaxSize().background(t.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FpSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            SettingsPageHeader(Res.string.support_title, onBack)
            if (support.supported) FpCard(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                // Never split the name across lines ("Free-Period").
                Text(stringResource(Res.string.support_thanks), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.None))
            }
            Text(stringResource(Res.string.support_body))
            if (support.pending) Text(stringResource(Res.string.support_pending), color = t.muted)
            // Supporting again stays one big tap away.
            if (!support.pending) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                support.products.forEach { product ->
                    FpButton({ onBuy(product.id) }, Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                        Text(stringResource(Res.string.support_button, product.price), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Text(stringResource(Res.string.support_privacy), style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
        ThankYouHearts(hearts.value, support.celebration,
            listOf(t.accent.accent, lerp(t.accent.accent, t.accent.periodBorder, 0.35f), lerp(t.accent.accent, t.accent.periodBorder, 0.6f)),
            t.background, Modifier.matchParentSize())
    }
}

@Composable
fun SettingsPageHeader(title: StringResource, onBack: () -> Unit) {
    FpTopBar(stringResource(title), onBack)
}
