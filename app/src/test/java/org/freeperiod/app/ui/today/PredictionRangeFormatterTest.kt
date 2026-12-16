package org.freeperiod.app.ui.today

import org.freeperiod.shared.format.AndroidFormats
import org.freeperiod.shared.format.predictionRange
import org.freeperiod.shared.format.spokenDate
import java.util.Locale
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PredictionRangeFormatterTest {
    private val today = LocalDate(2026, 4, 12)

    @Test fun sameMonthEnglish() = assertEquals("Apr 28–30", range("2026-04-28", "2026-04-30", Locale.US))
    @Test fun sameMonthGerman() = assertEquals("28.–30. Apr.", range("2026-04-28", "2026-04-30", Locale.GERMANY))
    @Test fun acrossMonthsEnglish() = assertEquals("Apr 29 – May 2", range("2026-04-29", "2026-05-02", Locale.US))
    @Test fun acrossMonthsGerman() = assertEquals("29. Apr. – 2. Mai", range("2026-04-29", "2026-05-02", Locale.GERMANY))
    @Test fun outsideCurrentYearEnglish() = assertEquals("Dec 29, 2025 – Jan 2", range("2025-12-29", "2026-01-02", Locale.US))
    @Test fun outsideCurrentYearGerman() = assertEquals("29. Dez. 2025 – 2. Jan.", range("2025-12-29", "2026-01-02", Locale.GERMANY))
    @Test fun portuguese() {
        val pt = Locale.forLanguageTag("pt-BR")
        assertEquals("28–30 de abr.", range("2026-04-28", "2026-04-30", pt))
        assertEquals("29 de abr. – 2 de mai.", range("2026-04-29", "2026-05-02", pt))
        assertEquals("29 de dez. de 2025 – 2 de jan.", range("2025-12-29", "2026-01-02", pt))
        assertEquals("12 de abril", AndroidFormats(pt).spokenDate(today, today))
    }

    private fun range(start: String, end: String, locale: Locale) =
        AndroidFormats(locale).predictionRange(LocalDate.parse(start), LocalDate.parse(end), today)
}
