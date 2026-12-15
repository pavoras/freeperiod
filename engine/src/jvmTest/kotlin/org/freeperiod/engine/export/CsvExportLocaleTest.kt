package org.freeperiod.engine.export

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.freeperiod.engine.DayLog
import org.freeperiod.engine.FlowLevel

class CsvExportLocaleTest {
    @Test fun csvUsesLocaleIndependentLowercase() {
        val date = LocalDate(2026, 3, 1)
        val log = DayLog(date, flow = FlowLevel.LIGHT)
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertTrue(CsvExport.export(emptyList(), listOf(log), emptyList(), emptyList(), today = date).contains(",light,"))
        } finally { Locale.setDefault(previous) }
    }
}
