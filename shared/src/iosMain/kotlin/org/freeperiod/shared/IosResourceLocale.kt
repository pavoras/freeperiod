package org.freeperiod.shared

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

/** iOS: Compose resources already follow the app's preferred language (NSLocale.preferredLanguages). */
@Composable
actual fun ProvideResourceLocale(content: @Composable () -> Unit) = content()

@Composable
actual fun stringResource(resource: StringResource, vararg formatArgs: Any): String =
    org.jetbrains.compose.resources.stringResource(resource, *formatArgs)

@Composable
actual fun pluralStringResource(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    org.jetbrains.compose.resources.pluralStringResource(resource, quantity, *formatArgs)
