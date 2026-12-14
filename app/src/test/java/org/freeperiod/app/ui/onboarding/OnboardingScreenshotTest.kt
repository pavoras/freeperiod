package org.freeperiod.app.ui.onboarding

import java.util.Locale
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.freeperiod.app.ui.settings.SettingsScreenshotFixture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class OnboardingScreenshotTest : SettingsScreenshotFixture() {
    @Test fun welcome_enLight() = capture("onboarding/welcome_enLight", "Welcome to Free\u2060Period") {
        OnboardingScreen(OnboardingUiState(today = clock()), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun welcome_deDark() = capture("onboarding/welcome_deDark", "Kein Medizinprodukt", Locale.GERMANY, dark = true) {
        OnboardingScreen(OnboardingUiState(today = clock()), OnboardingActions())
    }
    @Test fun phase_enLight() = capture("onboarding/phase_enLight", "Life phase") {
        OnboardingScreen(OnboardingUiState(page = 1, today = clock()), OnboardingActions())
    }
    @Test fun pastPeriods_enLight() = capture("onboarding/pastPeriods_enLight", "Past periods") {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun pastPeriods_deDark() = capture("onboarding/pastPeriods_deDark", "Bisherige Perioden", Locale.GERMANY, dark = true) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun pastPeriods_deLight() = capture("onboarding/pastPeriods_deLight", "Bisherige Perioden", Locale.GERMANY) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h800dp-xxhdpi")
    fun pastPeriods_ptBRLight() = capture("onboarding/pastPeriods_ptBRLight", "Menstruações anteriores", Locale.forLanguageTag("pt-BR")) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "es-rES-w360dp-h800dp-xxhdpi")
    fun pastPeriods_esLight() = capture("onboarding/pastPeriods_esLight", "Periodos anteriores", Locale.forLanguageTag("es-ES")) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "in-rID-w360dp-h800dp-xxhdpi")
    fun pastPeriods_idLight() = capture("onboarding/pastPeriods_idLight", "Haid sebelumnya", Locale.forLanguageTag("id-ID")) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "tr-rTR-w360dp-h800dp-xxhdpi")
    fun pastPeriods_trLight() = capture("onboarding/pastPeriods_trLight", "Geçmiş regl dönemleri", Locale.forLanguageTag("tr-TR")) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h800dp-xxhdpi")
    fun pastPeriods_frLight() = capture("onboarding/pastPeriods_frLight", "Règles passées", Locale.forLanguageTag("fr-FR")) {
        OnboardingScreen(pastPeriods(), OnboardingActions())
    }
    @Test fun reminders_enLight() = capture("onboarding/reminders_enLight", "Reminders") {
        OnboardingScreen(OnboardingUiState(page = 6, today = clock()), OnboardingActions())
    }
    @Test fun tracking_enLight() = capture("onboarding/tracking_enLight", "What do you want to track?") {
        OnboardingScreen(OnboardingUiState(page = 5, today = clock()), OnboardingActions())
    }
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun tracking_deDark() = capture("onboarding/tracking_deDark", "Was möchtest du erfassen?", Locale.GERMANY, dark = true) {
        OnboardingScreen(OnboardingUiState(page = 5, today = clock()), OnboardingActions())
    }
    @Test fun import_enLight() = capture("onboarding/import_enLight", "Import from another app") {
        OnboardingScreen(OnboardingUiState(page = 3, today = clock()), OnboardingActions())
    }
    private fun pastPeriods(): OnboardingUiState {
        val first = LocalDate(2026, 3, 29)
        return OnboardingUiState(page = 3, today = clock(), selectedDays = generateSequence(first) { it.plus(1, DAY) }.take(6).toSet())
    }
}
