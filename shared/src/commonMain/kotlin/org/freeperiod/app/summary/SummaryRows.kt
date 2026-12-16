package org.freeperiod.app.summary

import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.day.builtInCategories
import org.freeperiod.app.ui.day.builtInEntryItems
import org.freeperiod.app.ui.day.countedLabel
import org.freeperiod.app.ui.day.DayEntryUiState
import org.freeperiod.app.ui.day.entryItems
import org.freeperiod.app.ui.day.has
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

/** One day of the summary as text: built-ins in the app language, renames and own items as the user wrote them. */
data class SummaryRow(val date: LocalDate, val bleeding: String, val pain: String, val medication: String,
    val other: String, val note: String?)

fun summaryRows(summary: Summary, data: BackupData, text: (StringResource) -> String, notes: Boolean): List<SummaryRow> {
    val categories = data.customCategories.associateBy { it.id }
    fun title(field: String) = resolveEntryAppearance("category:$field",
        text(builtInCategories.first { it.key == field }.label), "", data.overrides).label
    fun builtIn(field: String, name: String): String {
        val item = builtInEntryItems(field).first { it.name == name }
        return resolveEntryAppearance(item.key, text(item.label), "", data.overrides).label
    }
    return summary.days.map { day ->
        val log = day.log
        val tags = data.tags.filter { it.id in log.tagIds }
        fun own(field: String) = tags.filter { categories[it.categoryId]?.builtInField() == field }
            .map { countedLabel(it.name, log.count(it.id)) }
        fun field(field: String, vararg values: String?) =
            (values.filterNotNull() + own(field)).takeIf { it.isNotEmpty() }?.let { "${title(field)}: ${it.joinToString()}" }
        fun choices(field: String): String? {
            val entry = DayEntryUiState(day.date, day.date, log, data.tags,
                customCategories = data.customCategories, overrides = data.overrides)
            val values = entry.entryItems(builtInCategories.first { it.key == field }).filter { log.has(it) }.map { item ->
                resolveEntryAppearance(item.key, item.tag?.name ?: text(item.label), "", data.overrides, item.tag).label
            }
            return values.takeIf { it.isNotEmpty() }?.let { "${title(field)}: ${it.joinToString()}" }
        }
        val other = listOfNotNull(
            field("mood", log.mood?.let { builtIn("mood", it.name) }),
            log.appetite?.let { "${title("appetite")}: ${builtIn("appetite", it.name)}" },
            log.libido?.let { "${title("libido")}: ${builtIn("libido", it.name)}" },
            field("symptoms", *log.symptoms.sortedBy { it.ordinal }.map { builtIn("symptoms", it.name) }.toTypedArray()),
            choices("sex"),
            choices("discharge"),
            log.ovulationTest?.let { "${title("ovulation_test")}: ${builtIn("ovulation_test", it.name)}" },
            tags.filter { it.categoryId == null }.map { it.name }.takeIf { it.isNotEmpty() }?.let { "${title("tags")}: ${it.joinToString()}" },
        ) + tags.filter { categories[it.categoryId]?.let { category -> category.builtInField() == null } == true }
            .groupBy { requireNotNull(it.categoryId) }
            .map { (id, items) -> "${categories.getValue(id).name}: ${items.joinToString { countedLabel(it.name, log.count(it.id)) }}" }
        SummaryRow(day.date,
            log.flow?.let { builtIn("flow", it.name) } ?: if (day.periodDay) text(Res.string.summary_period_day) else "",
            (listOfNotNull(log.pain?.let { builtIn("pain", it.name) }) + own("pain")).joinToString(),
            own("medication").joinToString(), other.joinToString("; "),
            log.note?.trim()?.takeIf { notes && it.isNotEmpty() })
    }
}
