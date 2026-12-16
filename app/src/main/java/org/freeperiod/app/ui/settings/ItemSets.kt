package org.freeperiod.app.ui.settings

import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import org.freeperiod.app.data.ItemSetCategory

/** Pain diary categories; keys are stored in CustomCategory.itemSet and never change. Icons are FpIcons keys. */
private val painDiary = listOf(
    Triple("pain_diary:where", Res.string.set_where to "person", listOf(
        Res.string.set_lower_belly to "cramps", Res.string.set_back to "backache", Res.string.set_pelvis to "circle",
        Res.string.set_legs to "footprints", Res.string.set_head to "headache", Res.string.set_breasts to "breast")),
    Triple("pain_diary:during", Res.string.set_during to "pulse", listOf(
        Res.string.set_sex to "sex", Res.string.set_bowel to "digestion", Res.string.set_peeing to "drop")),
    Triple("pain_diary:daily", Res.string.set_daily to "home", listOf(
        Res.string.set_missed to "briefcase", Res.string.set_cancelled to "people", Res.string.set_rested to "bed")),
)

/** Names come from the current language once; afterwards they are the user's own and can be renamed. */
internal fun painDiaryCategories(text: (StringResource) -> String): List<ItemSetCategory> = painDiary.map { (key, category, items) ->
    // Effect on your day starts off; the user turns it on in Customize day entry.
    ItemSetCategory(key, text(category.first), category.second, items.map { (label, icon) -> text(label) to icon },
        hidden = key == "pain_diary:daily")
}
