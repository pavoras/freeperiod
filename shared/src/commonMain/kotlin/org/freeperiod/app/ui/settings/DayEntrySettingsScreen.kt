package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.freeperiod.app.ui.components.*
import org.freeperiod.app.ui.day.*
import org.freeperiod.app.ui.theme.*
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupData

private data class EntryEditor(val key: String, val appearance: ResolvedEntryAppearance,
    val override: UiOverride, val tag: Tag? = null)

/** Archived things and the whole customization; past days keep their entries until deleted for good. */
data class ArchiveActions(val deleteCategory: (CustomCategory) -> Unit = {}, val restoreItem: (Tag) -> Unit = {},
    val deleteItemForever: (Tag) -> Unit = {}, val resetAll: () -> Unit = {})

/** A permanent deletion or reset waiting for confirmation. */
private data class Pending(val title: String, val body: StringResource, val confirm: StringResource, val action: () -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayEntrySettingsScreen(data: BackupData, today: LocalDate, onBack: () -> Unit,
    onOverride: (String, Boolean, Int) -> Unit, onReorder: (List<String>) -> Unit,
    onCategory: (CustomCategory) -> Unit, onArchive: (CustomCategory) -> Unit,
    onItem: (String, String, Long?, String?) -> Unit, onRestore: (CustomCategory) -> Unit = {},
    onAppearance: (UiOverride) -> Unit = {}, onEditItem: (Tag) -> Unit = {}, onDeleteItem: (Long) -> Unit = {},
    archive: ArchiveActions = ArchiveActions(), onChart: (EntryCategory, Boolean) -> Unit = { _, _ -> },
    onChoice: (String, Boolean, String) -> Unit = { _, _, _ -> }) {
    val state = dayEntryState(data, today, today)
    val categories = entryCategories(state, includeHidden = true)
    var expanded by rememberSaveable { mutableStateOf("") }
    var reorder by rememberSaveable { mutableStateOf(false) }
    var itemCategory by remember { mutableStateOf<EntryCategory?>(null) }
    var categoryEditor by remember { mutableStateOf<CustomCategory?>(null) }
    var categoryDialog by rememberSaveable { mutableStateOf(false) }
    var editor by remember { mutableStateOf<EntryEditor?>(null) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var archivedItem by remember { mutableStateOf<Tag?>(null) }
    val deleteTitle = stringResource(Res.string.delete_forever_title)
    val t = LocalDaylight.current
    LazyColumn(Modifier.fillMaxSize().background(t.background), contentPadding = PaddingValues(FpSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { FpTopBar(stringResource(Res.string.customize_day_entry), onBack) }
        item { Text(stringResource(Res.string.entry_customization_intro), style = MaterialTheme.typography.bodyMedium, color = t.muted) }
        item {
            TextButton(onClick = { reorder = !reorder; expanded = "" }) {
                Text(stringResource(if (reorder) Res.string.reorder_done else Res.string.reorder_categories))
            }
        }
        items(categories.size, key = { categories[it].overrideKey }) { index ->
            val category = categories[index]
            val appearance = category.appearance(state)
            val items = state.entryItems(category, includeHidden = true)
            val open = expanded == category.key && !reorder
            Column {
                Row(Modifier.fillMaxWidth().clickable(enabled = !reorder) { expanded = if (open) "" else category.key }
                    .heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(appearance.icon), null, Modifier.size(24.dp), tint = if (category.hidden) t.muted else t.ink)
                    Column(Modifier.weight(1f)) {
                        Text(appearance.label, style = MaterialTheme.typography.bodyLarge, color = if (category.hidden) t.muted else t.ink)
                        if (items.isNotEmpty()) Text(stringResource(Res.string.entry_items_shown, items.count { !it.hidden }, items.size),
                            style = MaterialTheme.typography.bodySmall, color = t.muted)
                    }
                    if (reorder) MoveButtons(index, categories.map { it.overrideKey }, appearance.label, onReorder)
                    else {
                        Icon(painterResource(if (open) Res.drawable.ic_fp_up else Res.drawable.ic_fp_down), null, Modifier.size(20.dp), tint = t.muted)
                        VisibilitySwitch(appearance.label, !category.hidden) { onOverride(category.overrideKey, !it, category.order) }
                    }
                }
                if (open) Column(Modifier.padding(start = 16.dp, bottom = 8.dp)) {
                    val charted = category.charted(data.overrides)
                    if (category.chartable()) FpSwitchRow(stringResource(Res.string.chart_in_history), charted, onChange = { onChart(category, it) })
                    // A chart's levels read like the chart: highest on top. Stored (and in the day entry) lowest first.
                    val scale = charted && !category.counted()
                    if (scale) Text(stringResource(Res.string.chart_order_hint), Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall, color = t.muted)
                    val shown = if (scale) items.asReversed() else items
                    // One row per item: tap the name to rename (and delete own items), arrows to reorder.
                    shown.forEachIndexed { itemIndex, item ->
                        val itemAppearance = item.appearance(state)
                        val renameItem = stringResource(Res.string.rename_entry_description, itemAppearance.label)
                        val override = data.overrides.find { it.key == item.key } ?: UiOverride(item.key, item.hidden, item.order)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).heightIn(min = 48.dp)
                                .clickable(onClickLabel = renameItem) { editor = EntryEditor(item.key, itemAppearance, override, item.tag) },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(painterResource(itemAppearance.icon), null, Modifier.size(20.dp), tint = if (item.hidden) t.muted else t.ink)
                                Text(itemAppearance.label, color = if (item.hidden) t.muted else t.ink)
                            }
                            MoveButtons(itemIndex, shown.map { it.key }, itemAppearance.label) { onReorder(if (scale) it.asReversed() else it) }
                            VisibilitySwitch(itemAppearance.label, !item.hidden) { onOverride(item.key, !it, item.order) }
                        }
                    }
                    // Archived own items stay for past days until the user deletes them for good.
                    state.categoryTags(category).filter { it.archived }.forEach { tag ->
                        val itemAppearance = entryAppearance("tag:${tag.id}", Res.string.item_name, Res.drawable.ic_fp_tags, data.overrides, tag)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { archivedItem = tag },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painterResource(itemAppearance.icon), null, Modifier.size(20.dp), tint = t.muted)
                            Text(itemAppearance.label, Modifier.weight(1f), color = t.muted)
                            Text(stringResource(Res.string.archived_item), Modifier.padding(end = 12.dp),
                                style = MaterialTheme.typography.bodySmall, color = t.muted)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (category.key in ownItemFields || category.key == "tags" || category.category != null)
                            TextButton(onClick = { itemCategory = category }) { Text(stringResource(Res.string.add_entry_item)) }
                        val renameCategory = stringResource(Res.string.rename_entry_description, appearance.label)
                        TextButton(onClick = {
                            category.category?.let { categoryEditor = it; categoryDialog = true } ?: run {
                                editor = EntryEditor(category.overrideKey, appearance,
                                    data.overrides.find { it.key == category.overrideKey } ?: UiOverride(category.overrideKey, category.hidden, category.order))
                            }
                        }) { Text(renameCategory) }
                        category.category?.let { custom ->
                            TextButton(onClick = { onArchive(custom) }) { Text(stringResource(Res.string.archive_category)) }
                        }
                    }
                }
                HorizontalDivider(color = t.line)
            }
        }
        item { FpButton({ categoryEditor = null; categoryDialog = true }, Modifier.fillMaxWidth()) { Text(stringResource(Res.string.add_category)) } }
        val archived = data.customCategories.filter { it.archived && it.builtInField() == null }
        if (archived.isNotEmpty()) item {
            Text(stringResource(Res.string.archived_categories), Modifier.padding(top = 24.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.archived_categories_hint), style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
        items(archived.size, key = { "archived:${archived[it].id}" }) { index ->
            val category = archived[index]
            val appearance = entryAppearance("customCategory:${category.id}", Res.string.entry_tags, Res.drawable.ic_fp_tags, emptyList(), category = category)
            Column(Modifier.padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(appearance.icon), null, Modifier.size(24.dp), tint = t.muted)
                    Text(appearance.label, style = MaterialTheme.typography.bodyLarge, color = t.muted)
                }
                FlowRow(Modifier.padding(start = 24.dp)) {
                    TextButton(onClick = { onRestore(category) }) { Text(stringResource(Res.string.restore_category)) }
                    TextButton(onClick = { pending = Pending(deleteTitle.replace("%1\$s", appearance.label), Res.string.delete_category_body,
                        Res.string.delete_forever) { archive.deleteCategory(category) } }) {
                        Text(stringResource(Res.string.delete_forever), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        item {
            val title = stringResource(Res.string.restore_defaults)
            TextButton(onClick = { pending = Pending(title, Res.string.restore_defaults_body, Res.string.restore_defaults, archive.resetAll) },
                Modifier.padding(top = 24.dp)) { Text(title) }
        }
    }
    archivedItem?.let { tag ->
        val label = entryAppearance("tag:${tag.id}", Res.string.item_name, Res.drawable.ic_fp_tags, data.overrides, tag).label
        AlertDialog(onDismissRequest = { archivedItem = null }, title = { Text(label) },
            text = { Text(stringResource(Res.string.archived_item_body)) },
            confirmButton = { TextButton(onClick = { archive.restoreItem(tag); archivedItem = null }) { Text(stringResource(Res.string.restore_category)) } },
            dismissButton = { TextButton(onClick = {
                archivedItem = null
                pending = Pending(deleteTitle.replace("%1\$s", label), Res.string.delete_item_body, Res.string.delete_forever) { archive.deleteItemForever(tag) }
            }) { Text(stringResource(Res.string.delete_forever), color = MaterialTheme.colorScheme.error) } })
    }
    pending?.let { confirm ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text(confirm.title) }, text = { Text(stringResource(confirm.body)) },
            confirmButton = { TextButton(onClick = { confirm.action(); pending = null }) { Text(stringResource(confirm.confirm)) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(Res.string.cancel)) } })
    }
    itemCategory?.let { category -> AddItemDialog({ itemCategory = null }) { name, icon ->
        onItem(name, icon, category.category?.id, category.key.takeIf { it in ownItemFields }); itemCategory = null
    } }
    editor?.let { editing ->
        val field = editing.key.removePrefix("category:").takeIf { it in configurableChoiceFields }
        val initialChoice = field?.let { data.customCategories.isSingleChoice(it) }
        var pickOne by rememberSaveable(editing.key) { mutableStateOf(initialChoice == true) }
        RenameEntryDialog(editing.appearance.label, editing.appearance.iconKey, { editor = null }, { name, icon ->
            if (field != null && pickOne != initialChoice) onChoice(field, pickOne, name)
            editing.tag?.let { onEditItem(it.copy(name = name, iconKey = icon)) }
                ?: onAppearance(editing.override.copy(
                    label = name.takeUnless { editing.override.label == null && it == editing.appearance.label },
                    iconKey = icon.takeUnless { it.startsWith("default:") || editing.override.iconKey == null && it == editing.appearance.iconKey }))
            editor = null
        }, if (editing.tag == null) ({ onAppearance(editing.override.copy(label = null, iconKey = null)); editor = null }) else null,
            editing.tag?.let { tag -> { onDeleteItem(tag.id); editor = null } },
            choices = if (field == null) null else { {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Res.string.pick_one, Res.string.pick_several).forEach { option ->
                        FpChip(pickOne == (option == Res.string.pick_one), { pickOne = option == Res.string.pick_one },
                            stringResource(option), Modifier.weight(1f))
                    }
                }
            } })
    }
    if (categoryDialog) {
        var name by rememberSaveable(categoryEditor?.id) { mutableStateOf(categoryEditor?.name.orEmpty()) }
        var icon by rememberSaveable(categoryEditor?.id) { mutableStateOf(categoryEditor?.iconKey ?: "tag") }
        // Pick one, pick several, or count how often per day.
        var type by rememberSaveable(categoryEditor?.id, stateSaver = CategoryTypeSaver) { mutableStateOf(categoryEditor?.let {
            if (it.counted) Res.string.category_count else if (it.singleChoice) Res.string.pick_one else Res.string.pick_several } ?: Res.string.pick_several) }
        SettingsEditorDialog(stringResource(if (categoryEditor == null) Res.string.add_category else Res.string.edit_category),
            { categoryDialog = false }, {
                onCategory((categoryEditor ?: CustomCategory(0, "", "tag", 0, false)).copy(name = name.trim(), iconKey = icon,
                    singleChoice = type == Res.string.pick_one, counted = type == Res.string.category_count))
                categoryDialog = false
            }, name.isNotBlank()) {
            SettingsTextField(name, { name = it }, stringResource(Res.string.category_name))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Res.string.pick_one, Res.string.pick_several, Res.string.category_count).forEach { option ->
                    FpChip(type == option, { type = option }, stringResource(option), Modifier.weight(1f))
                }
            }
            IconPicker(icon, { icon = it })
        }
    }
}

@Composable
private fun VisibilitySwitch(title: String, visible: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalDaylight.current
    Switch(visible, onChange, Modifier.semantics { contentDescription = title },
        colors = SwitchDefaults.colors(checkedTrackColor = t.accent.accent, checkedThumbColor = t.accent.onAccent,
            checkedBorderColor = t.accent.periodBorder, uncheckedTrackColor = t.surface,
            uncheckedThumbColor = t.muted, uncheckedBorderColor = t.control))
}

@Composable
private fun MoveButtons(index: Int, keys: List<String>, title: String, onReorder: (List<String>) -> Unit) {
    fun move(other: Int) {
        val reordered = keys.toMutableList()
        reordered[index] = reordered[other].also { reordered[other] = reordered[index] }
        onReorder(reordered)
    }
    IconButton(enabled = index > 0, onClick = { move(index - 1) }) {
        Icon(painterResource(Res.drawable.ic_fp_up), stringResource(Res.string.category_move_up, title))
    }
    IconButton(enabled = index < keys.lastIndex, onClick = { move(index + 1) }) {
        Icon(painterResource(Res.drawable.ic_fp_down), stringResource(Res.string.category_move_down, title))
    }
}

@Composable
fun RenameEntryDialog(initialName: String, initialIcon: String, onDismiss: () -> Unit,
    onSave: (String, String) -> Unit, onReset: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
    choices: (@Composable () -> Unit)? = null) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var icon by rememberSaveable(initialIcon) { mutableStateOf(initialIcon) }
    SettingsEditorDialog(stringResource(Res.string.rename_entry), onDismiss, { onSave(name.trim(), icon) }, name.isNotBlank()) {
        SettingsTextField(name, { name = it }, stringResource(Res.string.item_name))
        choices?.invoke()
        onReset?.let { TextButton(onClick = it) { Text(stringResource(Res.string.reset_entry_appearance)) } }
        onDelete?.let { TextButton(onClick = it) { Text(stringResource(Res.string.delete_entry_item), color = MaterialTheme.colorScheme.error) } }
        IconPicker(icon, { icon = it })
    }
}

@Composable
fun AddItemDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var icon by rememberSaveable { mutableStateOf("tag") }
    SettingsEditorDialog(stringResource(Res.string.add_entry_item), onDismiss, { onSave(name.trim(), icon) }, name.isNotBlank()) {
        SettingsTextField(name, { name = it }, stringResource(Res.string.item_name))
        IconPicker(icon, { icon = it })
    }
}

/** Saved instance state keeps the chosen category type by its resource key. */
private val CategoryTypeSaver = Saver<StringResource, String>({ it.key },
    { key -> listOf(Res.string.pick_several, Res.string.pick_one, Res.string.category_count).first { it.key == key } })
