package org.freeperiod.app.summary

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.datetime.LocalDate
import org.freeperiod.app.backup.toByteArray
import org.freeperiod.engine.Summary
import org.freeperiod.shared.format.DateStyle
import org.freeperiod.shared.format.IosFormats
import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.currentLocale
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.NSStringDrawingUsesLineFragmentOrigin
import platform.UIKit.UIBezierPath
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIGraphicsPDFRenderer
import platform.UIKit.UIGraphicsPDFRendererContext
import platform.UIKit.UIRectFill
import platform.UIKit.boundingRectWithSize
import platform.UIKit.drawWithRect

/** The same A4 summary as Android's SummaryPdf, drawn with UIKit; nothing leaves the device until the user saves the file. */
@OptIn(ExperimentalForeignApi::class)
internal object IosSummaryPdf {
    private const val WIDTH = 595.0
    private const val HEIGHT = 842.0
    private const val MARGIN = 40.0
    private const val FOOTER = 36.0
    private const val GAP = 6.0

    /** Fills the single %1$s or %1$d placeholder of a summary text. */
    private fun String.fill(value: Any): String = replace("%1\$s", value.toString()).replace("%1\$d", value.toString())

    fun render(summary: Summary, rows: List<SummaryRow>, text: (StringResource) -> String, created: LocalDate): ByteArray {
        val formats = IosFormats(NSLocale.currentLocale)
        fun dates(date: LocalDate) = formats.date(date, DateStyle.MEDIUM)
        val renderer = UIGraphicsPDFRenderer(bounds = CGRectMake(0.0, 0.0, WIDTH, HEIGHT))
        val data = renderer.PDFDataWithActions { context ->
            val writer = Writer(requireNotNull(context), text)
            writer.line(text(Res.string.summary_title), writer.title)
            writer.line("${dates(summary.from)} – ${dates(summary.to)}", writer.heading)
            writer.line(text(Res.string.summary_created).fill(dates(created)), writer.small)
            writer.space(12.0)

            writer.line(text(Res.string.summary_periods), writer.heading)
            if (summary.periods.isEmpty()) writer.line(text(Res.string.summary_no_periods), writer.body)
            else writer.table(listOf(110.0, 110.0, 80.0, 215.0),
                listOf(text(Res.string.summary_start), text(Res.string.summary_end), text(Res.string.summary_days), text(Res.string.summary_cycle)),
                summary.periods.map { period -> listOf(dates(period.start), period.end?.let { dates(it) } ?: text(Res.string.summary_ongoing),
                    period.days?.toString().orEmpty(), period.cycleDays?.toString().orEmpty()) to null })
            writer.space(12.0)

            writer.line(text(Res.string.summary_day_by_day), writer.heading)
            if (rows.isEmpty()) writer.line(text(Res.string.summary_no_days), writer.body)
            else writer.table(listOf(70.0, 66.0, 62.0, 112.0, 205.0),
                listOf(text(Res.string.summary_date), text(Res.string.summary_bleeding), text(Res.string.entry_pain),
                    text(Res.string.entry_medication), text(Res.string.summary_other)),
                rows.map { row -> listOf(dates(row.date), row.bleeding, row.pain, row.medication, row.other) to
                    row.note?.let { text(Res.string.summary_note).fill(it) } })
            writer.finish()
        }
        return data.toByteArray()
    }

    private class Style(val attributes: Map<Any?, Any?>)

    private class Writer(private val context: UIGraphicsPDFRendererContext, private val text: (StringResource) -> String) {
        private fun color(r: Int, g: Int, b: Int) = UIColor.colorWithRed(r / 255.0, g / 255.0, b / 255.0, 1.0)
        private fun style(size: Double, bold: Boolean = false, color: UIColor = color(40, 34, 32)) = Style(mapOf(
            NSFontAttributeName to if (bold) UIFont.boldSystemFontOfSize(size) else UIFont.systemFontOfSize(size),
            NSForegroundColorAttributeName to color))
        val title = style(18.0, bold = true)
        val heading = style(12.0, bold = true)
        val body = style(9.0)
        val bold = style(9.0, bold = true)
        val small = style(8.0, color = color(110, 100, 96))
        private val rule = color(220, 214, 210)
        private val shade = color(244, 240, 237)
        private var number = 0
        private var y = MARGIN

        init { newPage() }

        private class Block(val value: NSString, val style: Style, val width: Double, val height: Double)

        @Suppress("CAST_NEVER_SUCCEEDS")
        private fun layout(value: String, style: Style, width: Double): Block {
            val string = value as NSString
            val height = string.boundingRectWithSize(CGSizeMake(width, 10_000.0), NSStringDrawingUsesLineFragmentOrigin, style.attributes, null)
                .useContents { kotlin.math.ceil(size.height) }
            return Block(string, style, width, height)
        }

        private fun draw(block: Block, x: Double, top: Double = y) =
            block.value.drawWithRect(CGRectMake(x, top, block.width, block.height), NSStringDrawingUsesLineFragmentOrigin, block.style.attributes, null)

        private fun newPage() {
            if (number > 0) footer()
            number++
            context.beginPage()
            y = MARGIN
        }

        // Every page says where the content comes from and what FreePeriod is not.
        private fun footer() {
            val footer = layout("${text(Res.string.summary_footer)} · ${text(Res.string.summary_page).fill(number)}", small, WIDTH - 2 * MARGIN)
            draw(footer, MARGIN, HEIGHT - MARGIN - footer.height + 12.0)
        }

        private fun fits(height: Double) = y + height <= HEIGHT - MARGIN - FOOTER

        fun space(height: Double) { y += height }

        fun line(value: String, style: Style) {
            val block = layout(value, style, WIDTH - 2 * MARGIN)
            if (!fits(block.height)) newPage()
            draw(block, MARGIN)
            y += block.height + 4.0
        }

        /**
         * Rows move to the next page whole; the header repeats on each new page. Only a row taller than a page (a long
         * note) is split: its note continues below the header of the next pages.
         */
        fun table(widths: List<Double>, header: List<String>, rows: List<Pair<List<String>, String?>>) {
            var rowsTop = y
            fun drawHeader() {
                val cells = header.mapIndexed { i, value -> layout(value, bold, widths[i] - GAP) }
                val height = cells.maxOf { it.height } + 2 * GAP
                shade.setFill()
                UIRectFill(CGRectMake(MARGIN, y, WIDTH - 2 * MARGIN, height))
                y += GAP
                var x = MARGIN + GAP / 2
                cells.forEachIndexed { i, cell -> draw(cell, x); x += widths[i] }
                y += height - GAP
                rowsTop = y
            }
            if (!fits(60.0)) newPage()
            drawHeader()
            val noteX = MARGIN + GAP / 2 + widths[0]
            val noteWidth = WIDTH - 2 * MARGIN - widths[0] - GAP
            rows.forEach { (values, note) ->
                val cells = values.mapIndexed { i, value -> layout(value, body, widths[i] - GAP) }
                val noteBlock = note?.let { layout(it, small, noteWidth) }
                val cellHeight = cells.maxOf { it.height }
                val height = cellHeight + (noteBlock?.let { it.height + 2.0 } ?: 0.0) + 2 * GAP
                if (!fits(height) && y > rowsTop) { newPage(); drawHeader() }
                y += GAP
                var x = MARGIN + GAP / 2
                cells.forEachIndexed { i, cell -> draw(cell, x); x += widths[i] }
                if (note == null || noteBlock == null || fits(height - GAP)) {
                    noteBlock?.let { draw(it, noteX, y + cellHeight + 2.0) }
                    y += height - GAP
                } else {
                    var top = y + cellHeight + 2.0
                    var rest = note
                    var continued = false
                    while (true) {
                        val room = HEIGHT - MARGIN - FOOTER - GAP - top
                        val length = fittingLength(rest, room, continued) { layout(it, small, noteWidth).height }
                        if (length > 0) {
                            val piece = layout(rest.substring(0, length).trimEnd(), small, noteWidth)
                            draw(piece, noteX, top)
                            top += piece.height
                        }
                        rest = rest.substring(length).trimStart()
                        if (rest.isEmpty()) break
                        newPage()
                        drawHeader()
                        top = y + GAP
                        continued = true
                    }
                    y = top + GAP
                }
                val line = UIBezierPath()
                line.moveToPoint(platform.CoreGraphics.CGPointMake(MARGIN, y))
                line.addLineToPoint(platform.CoreGraphics.CGPointMake(WIDTH - MARGIN, y))
                line.lineWidth = 0.6
                rule.setStroke()
                line.stroke()
            }
        }

        fun finish() = footer()
    }
}
