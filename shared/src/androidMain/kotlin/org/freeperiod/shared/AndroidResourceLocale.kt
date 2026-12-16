// Compose Multiplatform 1.9.3 keeps ResourceEnvironment's constructor and LocalComposeEnvironment internal. The app needs
// them so Compose resources pick the same language as Android resources (see resourceEnvironment). Versions are pinned;
// re-check this file on every Compose Multiplatform update.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.compose.resources.InternalResourceApi::class)

package org.freeperiod.shared

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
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
    runBlocking { org.jetbrains.compose.resources.getString(resourceEnvironment(configuration), resource, *formatArgs) }

fun Context.getQuantityString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String {
    ensureResourceContext(this)
    return resources.getQuantityString(resource, quantity, *formatArgs)
}

fun Resources.getQuantityString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    runBlocking { org.jetbrains.compose.resources.getPluralString(resourceEnvironment(configuration), resource, quantity, *formatArgs) }
