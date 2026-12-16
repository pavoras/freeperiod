package org.freeperiod.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.freeperiod.app.R
import org.freeperiod.shared.getQuantityString
import org.freeperiod.shared.getString
import org.freeperiod.shared.pluralStringResource
import org.freeperiod.shared.resources.*
import org.freeperiod.shared.stringResource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Texts from Compose resources must read as Android's Resources made them up to 1.6.3: plural form by the rules of the
 * phone's locale (pt-PT reads the pt-BR texts, but 0 is plural there), numbers in the phone's digits.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidTextFormatTest {
    @get:Rule val compose = createComposeRule()

    private val ptPT = Locale("pt", "PT")
    private val ptBR = Locale("pt", "BR")
    private val persian = Locale("fa")
    private val arabicEgypt = Locale("ar", "EG")
    private val bengali = Locale("bn")

    private fun context(locale: Locale): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(locale) })
    }

    @Test fun androidResourcesAreTheReference() {
        // The framework's own plural lookup and formatting, still used for the reminder notification.
        assertEquals("Sua menstruação pode começar em 0 dias", context(ptPT).resources.getQuantityString(R.plurals.reminder_period_explicit, 0, 0))
        assertEquals("Your period may start in ۲۸ days", context(persian).resources.getQuantityString(R.plurals.reminder_period_explicit, 28, 28))
    }

    @Test fun portuguesePluralsFollowThePhoneRegion() {
        val days = { locale: Locale, n: Int -> context(locale).getQuantityString(Res.plurals.restore_days, n, n) }
        assertEquals("0 dias registrados", days(ptPT, 0))
        assertEquals("1 dia registrado", days(ptPT, 1))
        assertEquals("2 dias registrados", days(ptPT, 2))
        assertEquals("0 dia registrado", days(ptBR, 0))
        assertEquals("1 dia registrado", days(ptBR, 1))
        assertEquals("2 dias registrados", days(ptBR, 2))
    }

    @Test fun numbersKeepThePhoneDigits() {
        assertEquals("۲۸ days", context(persian).getString(Res.string.settings_cycle_days, 28))
        assertEquals("٢٨ days", context(arabicEgypt).getString(Res.string.settings_cycle_days, 28))
        assertEquals("২৮ days", context(bengali).getString(Res.string.settings_cycle_days, 28))
        assertEquals("۲۸ days logged", context(persian).getQuantityString(Res.plurals.restore_days, 28, 28))
        assertEquals("28 Tage", context(Locale.GERMANY).getString(Res.string.settings_cycle_days, 28))
    }

    @Test fun composablesFollowThePhoneRegion() {
        assertEquals("0 dias registrados|0 meses completos desde o fim da última menstruação registrada",
            compose.composedText(ptPT) {
                pluralStringResource(Res.plurals.restore_days, 0, 0) + "|" + pluralStringResource(Res.plurals.today_menopause_months, 0, 0)
            })
    }

    @Test fun composablesKeepThePhoneDigits() {
        assertEquals("۲۸ days|۲ days logged", compose.composedText(persian) {
            stringResource(Res.string.settings_cycle_days, 28) + "|" + pluralStringResource(Res.plurals.restore_days, 2, 2)
        })
    }
}
