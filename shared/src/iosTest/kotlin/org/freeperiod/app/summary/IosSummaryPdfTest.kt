package org.freeperiod.app.summary

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.freeperiod.app.backup.toNSData
import org.freeperiod.engine.Summary
import platform.PDFKit.PDFDocument

class IosSummaryPdfTest {
    private val day = LocalDate(2026, 3, 1)

    private fun pages(note: String): Long {
        val rows = listOf(SummaryRow(day, "", "", "", "", note))
        val pdf = IosSummaryPdf.render(Summary(day, day, emptyList(), emptyList()), rows, { "Text %1\$s" }, day)
        return requireNotNull(PDFDocument(data = pdf.toNSData())).pageCount.toLong()
    }

    @Test
    fun aNoteTallerThanAPageContinuesOnTheNextPagesInsteadOfBeingCut() {
        // One page holds about 70 note lines: a single row with 250 lines needs at least 4 pages.
        assertTrue(pages("short") == 1L)
        assertTrue(pages((1..250).joinToString("\n") { "line $it" }) >= 4L)
    }
}
