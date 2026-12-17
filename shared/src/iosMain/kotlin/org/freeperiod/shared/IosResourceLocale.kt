// Compose Multiplatform 1.9.3 keeps ResourceEnvironment's constructor and LocalComposeEnvironment internal; see
// AndroidResourceLocale.kt. Versions are pinned; re-check this file on every Compose Multiplatform update.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.compose.resources.InternalResourceApi::class, org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package org.freeperiod.shared

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.ComposeEnvironment
import org.jetbrains.compose.resources.DensityQualifier
import org.jetbrains.compose.resources.LanguageQualifier
import org.jetbrains.compose.resources.LocalComposeEnvironment
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.RegionQualifier
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.ThemeQualifier
import platform.Foundation.NSBundle

/**
 * The resource language iOS chose for the app from CFBundleLocalizations. Compose's own default reads the language
 * code as is, so Indonesian ("id") missed the values-in folder and showed English; resourceLocale maps it. Code outside
 * composition (notifications, Face ID reason, PDF) passes this to getString as well.
 */
fun iosResourceEnvironment(dark: Boolean = false, dpi: Int = 480): ResourceEnvironment {
    val chosen = NSBundle.mainBundle.preferredLocalizations.firstOrNull()?.toString() ?: "en"
    val (language, region) = resourceLocale(chosen.substringBefore('-'), chosen.substringAfter('-', ""))
    return ResourceEnvironment(LanguageQualifier(language), RegionQualifier(region),
        ThemeQualifier.selectByValue(dark), DensityQualifier.selectByValue(dpi))
}

@Composable
actual fun ProvideResourceLocale(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val dpi = (LocalDensity.current.density * 160).toInt()
    val compose = remember(dark, dpi) {
        val environment = iosResourceEnvironment(dark, dpi)
        object : ComposeEnvironment {
            @Composable
            override fun rememberEnvironment(): ResourceEnvironment = environment
        }
    }
    CompositionLocalProvider(LocalComposeEnvironment provides compose, content = content)
}

@Composable
actual fun stringResource(resource: StringResource, vararg formatArgs: Any): String =
    org.jetbrains.compose.resources.stringResource(resource, *formatArgs)

@Composable
actual fun pluralStringResource(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    org.jetbrains.compose.resources.pluralStringResource(resource, quantity, *formatArgs)
