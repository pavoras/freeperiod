package org.freeperiod.shared

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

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

/** A text without arguments. Same as Compose's, so one import serves both overloads. */
@Composable
fun stringResource(resource: StringResource): String = org.jetbrains.compose.resources.stringResource(resource)

/**
 * A text with arguments. Use this, not Compose's function of the same name: on Android it formats like Android's
 * Resources.getString (String.format with the phone's locale, so a Persian phone keeps its own digits).
 */
@Composable
expect fun stringResource(resource: StringResource, vararg formatArgs: Any): String

/**
 * A plural text. Use this, not Compose's function of the same name: on Android it picks the form with the plural rules
 * of the phone's locale and formats like Resources.getQuantityString (a pt-PT phone reads pt-BR texts, but 0 is plural).
 */
@Composable
expect fun pluralStringResource(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String
