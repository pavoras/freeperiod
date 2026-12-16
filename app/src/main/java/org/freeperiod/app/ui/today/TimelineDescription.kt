package org.freeperiod.app.ui.today

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.getString
import android.content.Context
import kotlinx.datetime.LocalDate
import org.freeperiod.engine.BracketKind
import org.freeperiod.engine.CycleTimeline
import org.freeperiod.shared.format.Formats
import org.freeperiod.shared.format.spokenDate

internal fun timelineDescription(timeline: CycleTimeline, context: Context, formats: Formats, pack: Boolean = false): String {
    fun date(value: LocalDate) = formats.spokenDate(value, timeline.today)
    fun range(value: ClosedRange<LocalDate>): String {
        if (value.start == value.endInclusive) return date(value.start)
        val sameMonth = value.start.year == value.endInclusive.year && value.start.month == value.endInclusive.month
        val start = if (sameMonth) formats.pattern(value.start, if (formats.language == "de") "d." else "d") else date(value.start)
        return context.getString(if (sameMonth) Res.string.timeline_range_same_month else Res.string.timeline_range_across_months, start, date(value.endInclusive))
    }
    return buildList {
        add(context.getString(if (pack || timeline.bracketKind == BracketKind.SCHEDULED_BREAK) Res.string.timeline_pack_from else Res.string.timeline_cycle_from, date(timeline.axisStart)))
        timeline.recordedPeriod?.let { add(context.getString(Res.string.timeline_recorded, range(it))) }
        timeline.expectedPeriodRest?.let { add(context.getString(Res.string.timeline_expected, date(it.endInclusive))) }
        add(context.getString(Res.string.timeline_today, date(timeline.today)))
        timeline.bracket?.let {
            add(context.getString(if (timeline.bracketKind == BracketKind.SCHEDULED_BREAK) Res.string.timeline_break else Res.string.timeline_next_period, range(it)))
        }
    }.joinToString(" ")
}
