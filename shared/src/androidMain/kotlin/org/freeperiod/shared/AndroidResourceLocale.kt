// Compose Multiplatform 1.9.3 keeps ResourceEnvironment's constructor, LocalComposeEnvironment and the parsed string items
// internal. The app needs them so Compose resources pick the same language, plural form and digits as Android resources
// (see resourceEnvironment, pluralTemplate). Versions are pinned; re-check this file on every Compose Multiplatform update.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.compose.resources.InternalResourceApi::class, org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package org.freeperiod.shared

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.text.PluralRules
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import org.jetbrains.compose.resources.AndroidContextProvider
import org.jetbrains.compose.resources.ComposeEnvironment
import org.jetbrains.compose.resources.DensityQualifier
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.LanguageQualifier
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.LocalComposeEnvironment
import org.jetbrains.compose.resources.RegionQualifier
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.ThemeQualifier
import org.jetbrains.compose.resources.DefaultResourceReader
import org.jetbrains.compose.resources.StringItem
import org.jetbrains.compose.resources.getResourceItemByEnvironment
import org.jetbrains.compose.resources.getStringItem
import org.jetbrains.compose.resources.plural.PluralCategory
import java.util.Locale

/** Languages the app ships, as Android resource locales (values-in is Indonesian). */
private val SHIPPED = arrayOf("en", "de", "pt-BR", "es", "in", "tr", "fr")

/**
 * Compose resources follow the locale Android resolved for the app's resources, not the JVM default locale.
 * ResourcesImpl already moves the best match of the locale list to the front; getFirstMatch repeats that against the
 * shipped languages, so locale lists, per-app languages, pt-PT and other regions fall back exactly as Android's do.
 */
fun resourceEnvironment(configuration: Configuration): ResourceEnvironment {
    val locale = configuration.locales.getFirstMatch(SHIPPED) ?: configuration.locales[0]
    val (language, region) = resourceLocale(locale.language, locale.country)
    return ResourceEnvironment(
        LanguageQualifier(language), RegionQualifier(region),
        ThemeQualifier.selectByValue(configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES),
        DensityQualifier.selectByValue(configuration.densityDpi),
    )
}

/**
 * Compose resources read files through the application context, which CMP's own content provider records at app start.
 * Robolectric does not start content providers, so record it here as well; in the app this sets the same context again.
 */
private fun ensureResourceContext(context: Context) {
    if (AndroidContextProvider.ANDROID_CONTEXT == null) AndroidContextProvider.ANDROID_CONTEXT = context.applicationContext
}

/** For code outside composition (view models, workers): the same environment as the app's UI. */
fun Context.resourceEnvironment(): ResourceEnvironment = resourceEnvironment(resources.configuration)

@Composable
actual fun ProvideResourceLocale(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    remember(context) { ensureResourceContext(context) }
    val resources = context.resources
    // The context's resource configuration carries the locale Android matched; LocalConfiguration only signals changes.
    val environment = remember(configuration, resources) { resourceEnvironment(resources.configuration) }
    val compose = remember(environment) {
        object : ComposeEnvironment {
            @Composable
            override fun rememberEnvironment(): ResourceEnvironment = environment
        }
    }
    CompositionLocalProvider(LocalComposeEnvironment provides compose, content = content)
}

/** A Compose resource string for Android code outside composition, in the app's resolved locale. */
fun Context.getString(resource: StringResource, vararg formatArgs: Any): String {
    ensureResourceContext(this)
    return resources.getString(resource, *formatArgs)
}

fun Resources.getString(resource: StringResource, vararg formatArgs: Any): String =
    format(runBlocking { org.jetbrains.compose.resources.getString(resourceEnvironment(configuration), resource) }, formatArgs)

fun Context.getQuantityString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String {
    ensureResourceContext(this)
    return resources.getQuantityString(resource, quantity, *formatArgs)
}

fun Resources.getQuantityString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    format(pluralTemplate(resource, quantity), formatArgs)

/**
 * Android's Resources (up to 1.6.3) picked the plural form with the ICU rules of the configuration's first locale, the
 * phone's own (pt_PT: 0 is "other"), even when the texts came from another folder (values-pt-rBR). Compose resources
 * would use the rules of the folder's locale (pt: 0 is "one"). A missing form falls back to "other", as on Android.
 */
private fun Resources.pluralTemplate(resource: PluralStringResource, quantity: Int): String = runBlocking {
    val item = getStringItem(resource.getResourceItemByEnvironment(resourceEnvironment(configuration)), DefaultResourceReader)
    val forms = (item as StringItem.Plurals).items
    val category = PluralCategory.valueOf(PluralRules.forLocale(configuration.locales[0]).select(quantity.toDouble()).uppercase(Locale.ROOT))
    forms[category] ?: forms.getValue(PluralCategory.OTHER)
}

/**
 * Android's Resources.getString(id, args) used String.format with the configuration's first locale, so numbers keep the
 * phone's digits (Persian, Bengali, ...). Compose resources would insert toString(), always ASCII digits.
 */
private fun Resources.format(template: String, formatArgs: Array<out Any>): String =
    if (formatArgs.isEmpty()) template else String.format(configuration.locales[0], template, *formatArgs)

/** The context's Resources, read like androidx.compose.ui.res did: a configuration change recomposes the caller. */
@Composable
private fun composeResources(): Resources {
    LocalConfiguration.current
    val context = LocalContext.current
    remember(context) { ensureResourceContext(context) }
    return context.resources
}

@Composable
actual fun stringResource(resource: StringResource, vararg formatArgs: Any): String {
    val resources = composeResources()
    val template = remember(resource, LocalConfiguration.current, resources) { resources.getString(resource) }
    return resources.format(template, formatArgs)
}

@Composable
actual fun pluralStringResource(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String {
    val resources = composeResources()
    val template = remember(resource, quantity, LocalConfiguration.current, resources) { resources.pluralTemplate(resource, quantity) }
    return resources.format(template, formatArgs)
}
