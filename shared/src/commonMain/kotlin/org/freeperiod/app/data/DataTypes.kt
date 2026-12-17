package org.freeperiod.app.data

import org.freeperiod.engine.PeriodError

class PeriodValidationException(val error: PeriodError) : Exception(error.name)

/**
 * One category of an item set: created once, found again later by [key] (stored in CustomCategory.itemSet).
 * [hidden]: created switched off in the day entry.
 */
data class ItemSetCategory(val key: String, val name: String, val iconKey: String, val items: List<Pair<String, String>>,
    val hidden: Boolean = false)

const val PAIN_DIARY = "pain_diary:"
