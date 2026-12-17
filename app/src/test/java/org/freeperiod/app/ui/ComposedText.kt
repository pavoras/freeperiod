package org.freeperiod.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.freeperiod.shared.ProvideResourceLocale

/** Runs a composable text function in [locale], the way the app's UI resolves Compose resources. */
fun ComposeContentTestRule.composedText(locale: Locale, text: @Composable () -> String): String {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val localized = base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(locale) })
    var result: String? = null
    setContent {
        CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides localized.resources.configuration) {
            ProvideResourceLocale { result = text() }
        }
    }
    waitForIdle()
    return checkNotNull(result)
}
