package org.freeperiod.engine.backup

import java.util.Locale
import kotlinx.datetime.LocalDate
import org.freeperiod.engine.*

/** Validates an entire snapshot before any restore can mutate storage. */
fun validBackup(data: BackupData, today: LocalDate): Boolean {
    if (data.schemaVersion !in 2..4 || data.settings.typicalCycleLength?.let { it !in 15..90 } == true) return false
    if (!uniquePositiveIds(data.periods.map { it.id }) || !uniquePositiveIds(data.tags.map { it.id }) ||
        !uniquePositiveIds(data.customCategories.map { it.id }) || !uniquePositiveIds(data.reminders.map { it.id })) return false
    if (data.dayLogs.map { it.date }.toSet().size != data.dayLogs.size) return false
    val tagIds = data.tags.map { it.id }.toSet()
    val categoryIds = data.customCategories.map { it.id }.toSet()
    val periodIds = data.periods.map { it.id }.toSet()
    if (data.dayLogs.any { !tagIds.containsAll(it.tagIds) } || !periodIds.containsAll(data.hintDismissals)) return false
    if (data.tags.any { it.categoryId != null && it.categoryId !in categoryIds }) return false
    if (data.dayLogs.any { !EntrySelection.valid(it, data.tags, data.customCategories) }) return false
    val markers = data.customCategories.mapNotNull { it.builtInField() }
    if (markers.distinct().size != markers.size) return false
    if (data.tags.any { it.name.isBlank() || it.iconKey.isBlank() } ||
        data.customCategories.any { it.name.isBlank() || it.iconKey.isBlank() }) return false
    if (data.tags.map { it.categoryId to it.name.lowercase(Locale.ROOT) }.toSet().size != data.tags.size) return false
    if (data.customCategories.map { it.name.lowercase(Locale.ROOT) }.toSet().size != data.customCategories.size) return false
    if (data.overrides.map { it.key }.toSet().size != data.overrides.size ||
        data.overrides.any { !validOverrideKey(it.key, categoryIds, tagIds) ||
            it.label?.isBlank() == true || it.iconKey?.isBlank() == true }) return false
    if (data.reminders.any {
        if (it.kind == ReminderKind.PERIOD_DUE) it.daysBefore == null || it.daysBefore < 0 else it.daysBefore != null
    }) return false
    // PillSchedule and Recurrence validate their complete parameters during deserialization.
    var previous: Period? = null
    for (period in data.periods.sortedBy { it.start }) {
        if (PeriodRules.validate(listOfNotNull(previous), period, today) != null) return false
        previous = period
    }
    return true
}

private fun uniquePositiveIds(ids: List<Long>): Boolean = ids.all { it > 0 } && ids.toSet().size == ids.size

private val categories = setOf("flow", "mood", "pain", "symptoms", "sex", "discharge", "tags", "note", "ovulation_test", "medication",
    "appetite", "libido")
private val items: Map<String, Set<String>> = mapOf(
    "flow" to FlowLevel.entries.map { it.name }.toSet(), "mood" to Mood.entries.map { it.name }.toSet(),
    "pain" to Pain.entries.map { it.name }.toSet(), "symptoms" to Symptom.entries.map { it.name }.toSet(),
    "sex" to Sex.entries.map { it.name }.toSet(), "discharge" to Discharge.entries.map { it.name }.toSet(),
    "ovulation_test" to OvulationTest.entries.map { it.name }.toSet(),
    "appetite" to Appetite.entries.map { it.name }.toSet(), "libido" to Libido.entries.map { it.name }.toSet(),
)

private fun validOverrideKey(key: String, categoryIds: Set<Long>, tagIds: Set<Long>): Boolean {
    val parts = key.split(':')
    return when (parts.first()) {
        "category" -> parts.size == 2 && parts[1] in categories
        "item" -> parts.size == 3 && parts[2] in items[parts[1]].orEmpty()
        "customCategory" -> parts.size == 2 && parts[1].toLongOrNull() in categoryIds
        "tag" -> parts.size == 2 && parts[1].toLongOrNull() in tagIds
        else -> false
    }
}
