package org.freeperiod.app.ui.today

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.getString
import android.content.Context
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import org.freeperiod.engine.BracketKind
import org.freeperiod.engine.CycleTimeline

internal fun timelineDescription(timeline: CycleTimeline, context: Context, locale: Locale, pack: Boolean = false): String {
    fun date(value: LocalDate) = formatSpokenDate(value, timeline.today, locale)
    fun range(value: ClosedRange<LocalDate>): String {
        if (value.start == value.endInclusive) return date(value.start)
        val sameMonth = YearMonth.from(value.start.toJavaLocalDate()) == YearMonth.from(value.endInclusive.toJavaLocalDate())
        val start = if (sameMonth) value.start.toJavaLocalDate().format(DateTimeFormatter.ofPattern(if (locale.language == "de") "d." else "d", locale)) else date(value.start)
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

internal fun formatSpokenDate(date: LocalDate, today: LocalDate, locale: Locale): String =
    date.toJavaLocalDate().format(DateTimeFormatter.ofPattern((if (locale.language == "en") "d MMMM" else dayMonthPattern(locale, long = true)) +
        if (date.year == today.year) "" else if (locale.language in setOf("pt", "es")) " 'de' yyyy" else " yyyy", locale))
