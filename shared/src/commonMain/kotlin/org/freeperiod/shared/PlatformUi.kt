package org.freeperiod.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp

/** System back (Android back button and gesture; iOS: Compose's back gesture handling). */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Height of the screen area the app may use, as the platform reports it. */
@Composable
expect fun screenHeight(): Dp

/** The system offers a per-app language setting the app can open. */
expect fun appLanguageSettingAvailable(): Boolean

/** The app runs on iOS: picks the iOS wording where Android's text would not be true there (`*_ios` strings). */
expect val onIos: Boolean
