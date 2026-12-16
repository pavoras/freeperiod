package org.freeperiod.shared

import androidx.compose.runtime.Composable

/**
 * The composeResources folder (language, region) for the locale the platform chose for the app. The folders keep
 * Android's names (values-in, values-pt-rBR). Like Android, every Portuguese locale reads the Brazilian texts and
 * other regions read their language's texts; an unsupported language reads the default (English) texts.
 */
fun resourceLocale(language: String, region: String): Pair<String, String> = when (language) {
    "in", "id" -> "in" to ""
    "pt" -> "pt" to "BR"
    else -> language to ""
}

/** Makes Compose resources (texts, icons, fonts) follow the language the platform chose for the app. */
@Composable
expect fun ProvideResourceLocale(content: @Composable () -> Unit)
