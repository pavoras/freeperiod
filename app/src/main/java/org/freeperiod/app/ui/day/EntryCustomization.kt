package org.freeperiod.app.ui.day

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import org.freeperiod.app.ui.components.FpIcons
import org.freeperiod.engine.*

data class EntryCategory(val key: String, val label: StringResource, val icon: DrawableResource, val order: Int,
    val category: CustomCategory? = null, val hidden: Boolean = false, val defaultHidden: Boolean = false) {
    val overrideKey get() = category?.let { "customCategory:${it.id}" } ?: "category:$key"
}

// Medication, appetite and sex drive are off until the user turns them on (Customize day entry or My situation).
internal val builtInCategories = listOf(
    EntryCategory("mood", Res.string.entry_mood, Res.drawable.ic_mood_okay, 0),
    EntryCategory("flow", Res.string.entry_flow, Res.drawable.ic_item_drop, 1),
    EntryCategory("pain", Res.string.entry_pain, Res.drawable.ic_item_pain, 2),
    EntryCategory("symptoms", Res.string.entry_symptoms, Res.drawable.ic_item_thermometer, 3),
    EntryCategory("appetite", Res.string.entry_appetite, Res.drawable.ic_item_cutlery, 4, defaultHidden = true),
    EntryCategory("sex", Res.string.entry_sex, Res.drawable.ic_fp_sex, 5),
    EntryCategory("libido", Res.string.entry_libido, Res.drawable.ic_item_sparkles, 6, defaultHidden = true),
    EntryCategory("discharge", Res.string.entry_discharge, Res.drawable.ic_fp_discharge, 7),
    EntryCategory("note", Res.string.entry_note, Res.drawable.ic_fp_note, 8),
    EntryCategory("tags", Res.string.entry_tags, Res.drawable.ic_fp_tags, 9),
    EntryCategory("ovulation_test", Res.string.entry_ovulation_test, Res.drawable.ic_item_test_strip, 10),
    EntryCategory("medication", Res.string.entry_medication, Res.drawable.ic_item_pill, 11, defaultHidden = true),
)

data class EntryItem(val key: String, val name: String?, val label: StringResource, val icon: DrawableResource,
    val tag: Tag? = null, val order: Int = 0, val hidden: Boolean = false)
/** [chosen]: the user picked this icon (or made the category), so headings show it; built-in headings stay text only. */
internal data class ResolvedEntryAppearance(val label: String, val icon: DrawableResource, val iconKey: String, val chosen: Boolean = false) {
    val headerIcon: DrawableResource? get() = icon.takeIf { chosen }
}

/** Android defaults feed the same pure resolver used for built-ins and own rows. */
@Composable
internal fun entryAppearance(key: String, label: StringResource, icon: DrawableResource, overrides: List<UiOverride>,
    tag: Tag? = null, category: CustomCategory? = null): ResolvedEntryAppearance {
    val defaultIconKey = FpIcons.byKey.entries.find { it.value == icon }?.key ?: "default:$icon"
    val resolved = resolveEntryAppearance(key, category?.name ?: stringResource(label),
        category?.iconKey ?: defaultIconKey, overrides, tag)
    val chosen = category != null || tag != null || overrides.any { it.key == key && it.iconKey != null }
    return ResolvedEntryAppearance(resolved.label, FpIcons.byKey[resolved.iconKey] ?: icon, resolved.iconKey, chosen)
}

@Composable
internal fun EntryCategory.appearance(state: DayEntryUiState) =
    entryAppearance(overrideKey, label, icon, if (category == null) state.overrides else emptyList(), category = category)
@Composable
internal fun EntryItem.appearance(state: DayEntryUiState) = entryAppearance(key, label, icon, state.overrides, tag)

internal fun builtInEntryItems(field: String): List<EntryItem> {
    val values: List<Triple<String, StringResource, DrawableResource>> = when (field) {
        "mood" -> listOf(Mood.BAD, Mood.LOW, Mood.OKAY, Mood.GOOD, Mood.GREAT).map { Triple(it.name, moodLabel(it), moodIcon(it)) }
        "flow" -> FlowLevel.entries.map { Triple(it.name, flowLabel(it), Res.drawable.ic_item_drop) }
        "pain" -> Pain.entries.map { Triple(it.name, painLabel(it), Res.drawable.ic_item_pain) }
        // Cramps, bloating, headache lead, as in the short list since 1.0.
        "symptoms" -> Symptom.entries.sortedBy { listOf(Symptom.CRAMPS, Symptom.BLOATING, Symptom.HEADACHE).indexOf(it).let { i -> if (i < 0) 3 else i } }.map { Triple(it.name, symptomLabel(it), symptomIcon(it)) }
        "sex" -> Sex.entries.map { Triple(it.name, sexLabel(it), Res.drawable.ic_fp_sex) }
        "discharge" -> Discharge.entries.map { Triple(it.name, dischargeLabel(it), Res.drawable.ic_fp_discharge) }
        "appetite" -> Appetite.entries.map { Triple(it.name, appetiteLabel(it), Res.drawable.ic_item_cutlery) }
        "libido" -> Libido.entries.map { Triple(it.name, libidoLabel(it), Res.drawable.ic_item_sparkles) }
        "ovulation_test" -> OvulationTest.entries.map { Triple(it.name,
            if (it == OvulationTest.POSITIVE) Res.string.ovulation_positive else Res.string.ovulation_negative, Res.drawable.ic_fp_today) }
        else -> emptyList()
    }
    return values.mapIndexed { index, (name, label, icon) -> EntryItem("item:$field:$name", name, label, icon, order = index) }
}

internal fun DayEntryUiState.selected(item: EntryItem): Boolean = log.has(item)

internal fun DayLog.has(item: EntryItem): Boolean = item.tag?.let { it.id in tagIds } ?: when (item.key.split(':')[1]) {
    "mood" -> mood?.name == item.name
    "flow" -> flow?.name == item.name
    "pain" -> pain?.name == item.name
    "sex" -> sex.any { it.name == item.name }
    "discharge" -> discharge.any { it.name == item.name }
    "symptoms" -> symptoms.any { it.name == item.name }
    "ovulation_test" -> ovulationTest?.name == item.name
    "appetite" -> appetite?.name == item.name
    "libido" -> libido?.name == item.name
    else -> false
}

/** Built-in pick-one fields; their items are levels from low (first) to high (last). */
internal val levelFields = setOf("mood", "flow", "pain", "sex", "discharge", "ovulation_test", "appetite", "libido")
/** Charts History shows until the user switches them off. */
private val defaultChartFields = setOf("mood", "flow", "pain", "appetite", "libido")

/** Pick-one categories (levels) and counted ones (number per day) can be a chart in History; pick-several can't. */
internal fun EntryCategory.chartable(): Boolean = counted() || key in levelFields || category?.singleChoice == true
internal fun EntryCategory.charted(overrides: List<UiOverride>): Boolean =
    chartable() && overrides.find { it.key == overrideKey }?.chart ?: (key in defaultChartFields)

internal fun DayEntryUiState.categoryTags(category: EntryCategory): List<Tag> {
    val id = when {
        category.key in ownItemFields -> customCategories.find { it.builtInField() == category.key }?.id ?: return emptyList()
        category.category != null -> category.category.id
        category.key == "tags" -> null
        else -> return emptyList()
    }
    return tags.filter { it.categoryId == id }
}

internal fun DayEntryUiState.entryItems(category: EntryCategory, includeHidden: Boolean = false): List<EntryItem> {
    val builtIns = builtInEntryItems(category.key)
    val own = categoryTags(category).mapIndexed { index, tag ->
        EntryItem("tag:${tag.id}", null, Res.string.item_name, FpIcons.byKey[tag.iconKey] ?: Res.drawable.ic_fp_tags,
            tag, order = builtIns.size + index)
    }
    return (builtIns + own).map { item ->
        val override = overrides.find { it.key == item.key }
        item.copy(order = override?.sortOrder ?: item.order, hidden = override?.hidden == true || item.tag?.archived == true)
    }.filter { item -> if (includeHidden) item.tag?.archived != true else !item.hidden || selected(item) }
        .sortedWith(compareBy({ it.order }, { it.key }))
}

/** Hidden until the user turns it on: the extras that start off, and the ovulation test outside trying to conceive. */
internal fun EntryCategory.hiddenByDefault(situation: Situation): Boolean =
    defaultHidden || key == "ovulation_test" && situation.phase != LifePhase.TRYING_TO_CONCEIVE

internal fun entryCategories(state: DayEntryUiState, includeHidden: Boolean = false): List<EntryCategory> {
    val custom = state.customCategories.filter { it.builtInField() == null && (!it.archived ||
        !includeHidden && state.tags.any { tag -> tag.categoryId == it.id && tag.id in state.log.tagIds }) }.map {
        EntryCategory("custom:${it.id}", Res.string.entry_tags, FpIcons.byKey[it.iconKey] ?: Res.drawable.ic_fp_tags, it.sortOrder, it)
    }
    return (builtInCategories + custom).map { category ->
        val override = state.overrides.find { it.key == category.overrideKey }
        category.copy(order = override?.sortOrder ?: category.order, hidden = override?.hidden ?: category.hiddenByDefault(state.situation))
    }.filter { category ->
        val used = state.entryItems(category).any { state.selected(it) } || category.key == "note" && !state.log.note.isNullOrBlank()
        includeHidden || used || !category.hidden
    }.sortedWith(compareBy({ it.order }, { it.key }))
}

internal fun DayEntryUiState.itemVisible(field: String, name: String): Boolean =
    overrides.none { it.key == "item:$field:$name" && it.hidden } || selected(builtInEntryItems(field).single { it.name == name })
internal fun DayEntryUiState.visibleTags(category: EntryCategory): List<Tag> = entryItems(category).mapNotNull { it.tag }
/** Only offered in peri-/menopause (or when already logged). */
internal val menopauseSymptoms = setOf(Symptom.HOT_FLUSHES, Symptom.NIGHT_SWEATS, Symptom.BRAIN_FOG, Symptom.JOINT_PAIN,
    Symptom.VAGINAL_DRYNESS, Symptom.HEART_RACING)
/** Shown up front in peri-/menopause; mood swings and low sex drive are also under "More" for everyone. */
private val menopauseShortList = menopauseSymptoms + setOf(Symptom.MOOD_SWINGS, Symptom.LOW_LIBIDO)
internal fun DayEntryUiState.visibleSymptoms(more: Boolean): List<Symptom> {
    val phaseItems = if (situation.phase in setOf(LifePhase.PERIMENOPAUSE, LifePhase.MENOPAUSE)) menopauseShortList else emptySet()
    val base = if (more) Symptom.entries.filter { it !in menopauseSymptoms || it in phaseItems || it in log.symptoms }
        else listOf(Symptom.CRAMPS, Symptom.BLOATING, Symptom.HEADACHE) + phaseItems + log.symptoms
    return base.distinct().filter { itemVisible("symptoms", it.name) }
        .sortedBy { symptom -> overrides.find { it.key == "item:symptoms:${symptom.name}" }?.sortOrder ?: Symptom.entries.indexOf(symptom) }
}
