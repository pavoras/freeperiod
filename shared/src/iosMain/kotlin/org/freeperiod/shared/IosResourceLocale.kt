package org.freeperiod.shared

import androidx.compose.runtime.Composable

/** iOS: Compose resources already follow the app's preferred language (NSLocale.preferredLanguages). */
@Composable
actual fun ProvideResourceLocale(content: @Composable () -> Unit) = content()
