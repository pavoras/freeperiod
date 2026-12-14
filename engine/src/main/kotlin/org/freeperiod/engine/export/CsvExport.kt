package org.freeperiod.engine.export

import java.util.Locale
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.freeperiod.engine.*
import org.freeperiod.engine.CustomCategory
import org.freeperiod.engine.Period
import org.freeperiod.engine.Tag

/**
 * Unencrypted RFC 4180 export in one file: one row per period day or logged day, ISO dates and stable
 * lowercase enum names. FreePeriod.'s own CSV import reads the period days back from `period_day`.
 */
object CsvExport {
    private val header = listOf("date", "period_day", "flow", "mood", "pain", "sex", "discharge", "symptoms", "tags", "note",
        "ovulation_test", "custom_items", "medication", "appetite", "libido")

    /**
     * An ongoing period counts up to [today]; items of custom categories are written as category:item.
     * Counted items get ":n" when logged more than once that day (medication and counted categories).
     */
    fun export(periods: List<Period>, logs: List<DayLog>, tags: List<Tag>, customCategories: List<CustomCategory> = emptyList(),
        today: LocalDate): String {
        val periodDays = periods.flatMap { period ->
            generateSequence(period.start) { it.plus(1, DAY) }.takeWhile { it <= (period.end ?: today) }.toList()
        }.toSet()
        val byDate = logs.associateBy { it.date }
        val byId = tags.associateBy { it.id }
        val categoryNames = customCategories.associate { it.id to it.name }
        val markers = customCategories.mapNotNull { category -> category.builtInField()?.let { category.id to it } }.toMap()
        return buildString {
            appendRow(header)
            (periodDays + byDate.keys).sorted().forEach { date ->
                val log = byDate[date] ?: DayLog(date)
                val selected = log.tagIds.sorted().mapNotNull(byId::get)
                fun own(field: String) = selected.filter { markers[it.categoryId] == field }
                fun single(field: String, value: Enum<*>?) = value?.let(::name)
                    ?: own(field).firstOrNull()?.let { csvItemName(it.name, builtInNames(field)) }.orEmpty()
                fun several(field: String, values: Set<Enum<*>>) = (values.sortedBy { it.ordinal }.map(::name) +
                    own(field).map { csvItemName(it.name, builtInNames(field)) }).joinToString(";")
                appendRow(listOf(
                    date.isoDate(), if (date in periodDays) "yes" else "", name(log.flow), single("mood", log.mood), single("pain", log.pain),
                    several("sex", log.sex), several("discharge", log.discharge),
                    (log.symptoms.sortedBy { it.name }.map(::name) + own("symptoms").map { csvItemName(it.name, builtInNames("symptoms")) }).joinToString(";"),
                    log.tagIds.sorted().mapNotNull { byId[it]?.takeIf { it.categoryId == null }?.name?.let { csvItemName(it) } }.joinToString(";"), log.note.orEmpty(),
                    name(log.ovulationTest), log.tagIds.sorted().mapNotNull { id ->
                        val tag = byId[id] ?: return@mapNotNull null
                        if (tag.categoryId in markers) return@mapNotNull null
                        val category = categoryNames[tag.categoryId] ?: return@mapNotNull null
                        "${csvItemName(category)}:${csvCountedName(tag.name, log.count(id))}"
                    }.joinToString(";"),
                    own("medication").joinToString(";") { csvCountedName(it.name, log.count(it.id)) },
                    name(log.appetite), name(log.libido),
                ))
            }
        }
    }

    private fun name(value: Enum<*>?): String = value?.name?.lowercase(Locale.ROOT).orEmpty()

    private fun StringBuilder.appendRow(fields: List<String>) {
        append(fields.joinToString(",") { field ->
            if (field.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) "\"${field.replace("\"", "\"\"")}\"" else field
        })
        append("\r\n")
    }
}
