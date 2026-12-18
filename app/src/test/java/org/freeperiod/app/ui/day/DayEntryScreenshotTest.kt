package org.freeperiod.app.ui.day

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.getString
import androidx.compose.material3.Surface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.freeperiod.app.R
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
class DayEntryScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun setHostTheme() { compose.activity.setTheme(R.style.Theme_FreePeriod) }
    private val originalLocale = Locale.getDefault()
    private val clock: () -> LocalDate = { LocalDate(2026, 4, 12) }
    @After fun restoreLocale() { Locale.setDefault(originalLocale) }

    @Test fun sixMoods_enLargeLight() = captureSixMoods("sixMoods_enLargeLight", false)
    @Test @Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-night-xxhdpi")
    fun sixMoods_enLargeDark() = captureSixMoods("sixMoods_enLargeDark", true)

    private fun captureSixMoods(name: String, dark: Boolean) {
        Locale.setDefault(Locale.US)
        val today = clock()
        val state = DayEntryUiState(today, today, loading = false, log = DayLog(today, tagIds = setOf(6)),
            tags = listOf(Tag(6, "Calm", categoryId = 1, iconKey = "calm")),
            customCategories = listOf(CustomCategory(1, "Mood items", "builtin:mood", 0, false)))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                FreePeriodTheme(darkTheme = dark) { Surface { DayEntrySheet(state, DayEntryActions(), {}, {}) } }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Calm").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/day/$name.png")
    }

    @Test @Config(sdk = [35], qualifiers = "en-rUS-w360dp-h1000dp-xxhdpi")
    fun medication_enLight() {
        Locale.setDefault(Locale.US)
        val today = clock()
        val state = DayEntryUiState(today, today, loading = false,
            log = DayLog(today, pain = Pain.MODERATE, tagIds = setOf(7, 8), tagCounts = mapOf(7L to 2)),
            tags = listOf(Tag(7, "My tablets", categoryId = 2, iconKey = "pill"), Tag(8, "Heat patch", categoryId = 2, iconKey = "hot_water_bottle"),
                Tag(9, "Tea", categoryId = 2, iconKey = "teacup")),
            customCategories = listOf(CustomCategory(2, "Medication", "builtin:medication", 0, false)),
            overrides = listOf(UiOverride("category:medication", false, 2)))
        compose.setContent { FreePeriodTheme(darkTheme = false) { Surface { DayEntrySheet(state, DayEntryActions(), {}, {}) } } }
        compose.waitForIdle()
        compose.onNodeWithText("Medication").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tea").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/day/medication_enLight.png")
    }

    // The end question after a new period entered for an older day (2026-12-18).
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun periodEnd_deLight() = captureEndSheet("periodEnd_deLight", false)
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-night-xxhdpi")
    fun periodEnd_deDark() = captureEndSheet("periodEnd_deDark", true)

    private fun captureEndSheet(name: String, dark: Boolean) {
        Locale.setDefault(Locale.GERMANY)
        val today = clock()
        compose.setContent { FreePeriodTheme(darkTheme = dark) { Surface {
            PeriodEndSheet(today.minus(20, DAY), today, ongoing = true, onDismiss = {}, onEnd = {})
        } } }
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(Res.string.period_still_ongoing)).assertExists()
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/day/$name.png")
    }

    @Test fun filled_enLight() = capture("filled_enLight", Locale.US)
    @Test fun menopause_enLight() = capture("menopause_enLight", Locale.US, menopause = true)
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun filled_deDark() = capture("filled_deDark", Locale.GERMANY, dark = true)
    @Test fun empty_enLarge() = capture("empty_enLarge", Locale.US, empty = true, fontScale = 1.5f)
    @Test fun filledInk_enDark() = capture("filledInk_enDark", Locale.US, dark = true, accent = Accent.INK)
    @Test @Config(sdk = [35], qualifiers = "de-rDE-w360dp-h800dp-xxhdpi")
    fun filledInk_deDark() = capture("filledInk_deDark", Locale.GERMANY, dark = true, accent = Accent.INK)

    @Test @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h800dp-xxhdpi")
    fun filledInk_ptBRDark() = capture("filledInk_ptBRDark", Locale.forLanguageTag("pt-BR"), dark = true, accent = Accent.INK)
    @Test @Config(sdk = [35], qualifiers = "es-rES-w360dp-h800dp-xxhdpi")
    fun filledInk_esDark() = capture("filledInk_esDark", Locale.forLanguageTag("es-ES"), dark = true, accent = Accent.INK)
    @Test @Config(sdk = [35], qualifiers = "in-rID-w360dp-h800dp-xxhdpi")
    fun filledInk_idDark() = capture("filledInk_idDark", Locale.forLanguageTag("id-ID"), dark = true, accent = Accent.INK)
    @Test @Config(sdk = [35], qualifiers = "tr-rTR-w360dp-h800dp-xxhdpi")
    fun filledInk_trDark() = capture("filledInk_trDark", Locale.forLanguageTag("tr-TR"), dark = true, accent = Accent.INK)
    @Test @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h800dp-xxhdpi")
    fun filledInk_frDark() = capture("filledInk_frDark", Locale.forLanguageTag("fr-FR"), dark = true, accent = Accent.INK)

    private fun capture(name: String, locale: Locale, dark: Boolean = false, empty: Boolean = false, fontScale: Float = 1f, menopause: Boolean = false,
        accent: Accent = Accent.CORAL) {
        Locale.setDefault(locale)
        val today = clock()
        val log = DayLog(today, FlowLevel.MEDIUM, Mood.GOOD, setOf(Symptom.CRAMPS, Symptom.FATIGUE),
            Pain.MILD, setOf(Sex.NONE), setOf(Discharge.CREAMY), when (locale.language) {
                "de" -> "Ein ruhiger Tag."
                "pt" -> "Um dia tranquilo."
                "es" -> "Un día tranquilo."
                "id", "in" -> "Hari yang tenang."
                "tr" -> "Sakin bir gün."
                "fr" -> "Une journée calme."
                else -> "A quiet day."
            }, setOf(1))
        val data = BackupData(periods = if (empty) emptyList() else listOf(Period(1, today.minus(2, DAY), null)),
            dayLogs = if (empty) emptyList() else listOf(log),
            tags = if (empty) emptyList() else listOf(Tag(1, when (locale.language) {
                "de" -> "Bewegung"
                "pt" -> "Exercício"
                "es" -> "Ejercicio"
                "id", "in" -> "Olahraga"
                "tr" -> "Egzersiz"
                "fr" -> "Activité physique"
                else -> "Exercise"
            })),
            settings = BackupSettings(null, false), situation = Situation(phase = if (menopause) LifePhase.MENOPAUSE else LifePhase.REGULAR))
        val state = dayEntryState(data, today, today)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                FreePeriodTheme(darkTheme = dark, accent = accent) {
                    Surface { DayEntrySheet(state, DayEntryActions(), {}, {}) }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(Res.string.day_entry)).assertExists()
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/day/$name.png")
    }
}
