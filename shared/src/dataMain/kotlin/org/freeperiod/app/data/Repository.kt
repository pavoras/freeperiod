package org.freeperiod.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.freeperiod.app.data.db.*
import org.freeperiod.app.currentDate
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.*
import org.freeperiod.engine.importing.*


class Repository(
    private val db: FreePeriodDatabase,
    private val afterRestore: suspend (BackupData) -> Unit = {},
    private val clock: () -> LocalDate = { currentDate() },
) {
    constructor(db: FreePeriodDatabase, clock: () -> LocalDate) : this(db, afterRestore = {}, clock = clock)

    private val writes = Mutex()
    private val periodsDao = db.periodDao()
    private val logsDao = db.dayLogDao()
    private val tagsDao = db.tagDao()
    private val settingsDao = db.domainSettingsDao()
    private val categoriesDao = db.customCategoryDao()
    private val overridesDao = db.uiOverrideDao()
    private val situationDao = db.situationDao()
    private val remindersDao = db.reminderDao()
    private val dismissalsDao = db.hintDismissalDao()

    val periods: Flow<List<Period>> = periodsDao.observeAll().map { rows -> rows.map { it.domain() } }
    val dayLogs: Flow<Map<LocalDate, DayLog>> = logsDao.observeWithTags().map { rows ->
        rows.map { it.domain() }.associateBy { it.date }
    }
    val tags: Flow<List<Tag>> = tagsDao.observeAll().map { rows -> rows.map { it.domain() } }
    val domainSettings: Flow<BackupSettings> = settingsDao.observe().map { it.domain() }
    val situation: Flow<Situation> = situationDao.observe().map { it.domain() }
    val customCategories: Flow<List<CustomCategory>> = categoriesDao.observeAll().map { rows -> rows.map { it.domain() } }
    val overrides: Flow<List<UiOverride>> = overridesDao.observeAll().map { rows -> rows.map { it.domain() } }
    val reminders: Flow<List<Reminder>> = remindersDao.observeAll().map { rows -> rows.map { it.domain() } }
    val hintDismissals: Flow<Set<Long>> = dismissalsDao.observeAll().map { it.toSet() }

    /** Inserts a batch atomically, returning overlapping blocks in input order. Other errors roll back. */
    suspend fun addPeriods(periods: List<Period>): List<Period> = write { insertPeriods(periods) }

    private suspend fun insertPeriods(periods: List<Period>): List<Period> {
        val accepted = periodsDao.getAll().map { it.domain() }.toMutableList()
        val skipped = mutableListOf<Period>()
        val today = clock()
        for (period in periods) {
            val candidate = period.copy(id = 0)
            when (val error = PeriodRules.validate(accepted, candidate, today)) {
                PeriodError.OVERLAP -> skipped += period
                null -> accepted += candidate.copy(id = periodsDao.insert(candidate.entity()))
                else -> throw PeriodValidationException(error)
            }
        }
        return skipped
    }

    suspend fun importCsv(text: String, format: CsvDateFormat?): Pair<Int, Int> = write {
        val existingTags = tagsDao.getAll().map { it.domain() }
        val existingCategories = categoriesDao.getAll().map { it.domain() }
        val parsed = CsvImport.parse(text, format, existingTags, existingCategories) as? CsvImportResult.Parsed
            ?: error("Invalid CSV")
        require(parsed.dayLogs.all { it.date <= clock() })
        val skipped = insertPeriods(parsed.periods).size
        parsed.customCategories.filter { category -> existingCategories.none { it.id == category.id } }
            .forEach { categoriesDao.insert(it.entity()) }
        parsed.tags.filter { tag -> existingTags.none { it.id == tag.id } }.forEach { tagsDao.insert(it.entity()) }
        parsed.dayLogs.forEach { saveLog(it) }
        parsed.periods.size - skipped to skipped
    }

    /**
     * Periods and diary days from another app (Clue, Bluemoon, Flo, Period Calendar). Overlapping periods are skipped; days you
     * already logged keep their values and only gain what is missing. The app's options without a counterpart
     * become tags: in a built-in category's own items when it takes several a day, else in an own category of
     * the app's name (an existing category or tag of the same name is reused). Returns imported to skipped periods.
     */
    suspend fun importApp(data: AppImport): Pair<Int, Int> = write {
        require(data.dayLogs.all { it.date <= clock() } && data.tagNames.keys.all { it <= clock() } &&
            data.items.keys.all { it <= clock() })
        val skipped = insertPeriods(data.periods).size
        val tags = tagsDao.getAll().map { it.domain() }.toMutableList()
        val categories = categoriesDao.getAll().map { it.domain() }.toMutableList()
        val logs = data.dayLogs.associateBy { it.date }.toMutableMap()
        data.tagNames.forEach { (date, names) ->
            val ids = names.map { name ->
                BleedingDays.tagNamed(tags, name)?.id ?: Tag(0, name.trim()).let { tag ->
                    tag.copy(id = tagsDao.insert(tag.entity())).also { tags += it }.id
                }
            }
            logs[date] = (logs[date] ?: DayLog(date)).let { it.copy(tagIds = it.tagIds + ids) }
        }
        suspend fun category(item: AppItem): Long {
            val field = item.field?.takeIf { it in ownItemFields && !categories.isSingleChoice(it) }
            categories.find { if (field != null) it.builtInField() == field
                else it.builtInField() == null && it.name.equals(item.category.trim(), ignoreCase = true) }?.let { return it.id }
            // Markers stay out of sight; their name only has to stay clear of your own categories (as in the CSV import).
            val name = field?.let { "builtin:$it" } ?: item.category.trim()
            var unique = name
            var suffix = 2
            while (categories.any { it.name.equals(unique, ignoreCase = true) }) unique = "$name ${suffix++}"
            val created = CustomCategory(0, unique, field?.let { "builtin:$it" } ?: "tag", 100 + categories.size, false)
            return created.copy(id = categoriesDao.insert(created.entity())).also { categories += it }.id
        }
        val itemIds = data.items.mapValues { (date, items) ->
            items.map { item ->
                val categoryId = category(item)
                tags.find { it.categoryId == categoryId && it.name.equals(item.name.trim(), ignoreCase = true) }?.id
                    ?: Tag(0, item.name.trim(), categoryId = categoryId).let { tag ->
                        tag.copy(id = tagsDao.insert(tag.entity())).also { tags += it }.id
                    }
            }.toSet().also { ids -> logs[date] = (logs[date] ?: DayLog(date)).let { it.copy(tagIds = it.tagIds + ids) } }
        }
        val existing = logsDao.getWithTags().map { it.domain() }.associateBy { it.date }
        logs.values.forEach { log ->
            // An item in a category that takes one choice a day may clash with the day's entry: then it stays out.
            val before = existing[log.date]
            val merged = BleedingDays.merge(before, log, tags, categories)
                .takeIf { EntrySelection.valid(it, tags, categories) && (before == null || it != before) }
                ?: BleedingDays.merge(before, log.withoutTags(itemIds[log.date].orEmpty()), tags, categories)
            // A day that still is no valid entry is left out rather than failing the whole import.
            if (!merged.isEmpty() && EntrySelection.valid(merged, tags, categories)) saveLog(merged)
        }
        data.periods.size - skipped to skipped
    }

    suspend fun addPeriod(start: LocalDate, end: LocalDate?): Result<Period> = periodResult {
        write {
            val candidate = Period(0, start, end)
            validatePeriod(candidate)
            candidate.copy(id = periodsDao.insert(candidate.entity()))
        }
    }

    suspend fun endPeriod(id: Long, end: LocalDate): Result<Period> = periodResult {
        write { updateValidated(requireNotNull(periodsDao.get(id)).domain().copy(end = end)) }
    }

    suspend fun updatePeriod(period: Period): Result<Period> = periodResult {
        write {
            requireNotNull(periodsDao.get(period.id))
            updateValidated(period)
        }
    }

    suspend fun deletePeriod(id: Long) { write { periodsDao.delete(id) } }

    /**
     * Saves a period edit or its undo in one transaction: [target] replaces the periods, which must still be
     * [expected] (same days), else nothing changes. Periods with id 0 are new; a period with an id that no longer
     * exists comes back under that id (undo of a removal). The result is validated as a whole.
     */
    suspend fun replacePeriods(expected: List<Period>, target: List<Period>): Result<List<Period>> = periodResult {
        write {
            val current = periodsDao.getAll().map { it.domain() }
            check(PeriodEdit.sameDays(current, expected)) { "Periods changed meanwhile" }
            val byId = current.associateBy { it.id }
            val kept = target.map { it.id }.toSet()
            current.filter { it.id !in kept }.forEach { periodsDao.delete(it.id) }
            val saved = target.map { period ->
                when (byId[period.id]) {
                    null -> period.copy(id = periodsDao.insert(period.entity()))
                    period -> period
                    else -> period.also { periodsDao.update(it.entity()) }
                }
            }
            saved.forEach { period -> PeriodRules.validate(saved, period, clock())?.let { throw PeriodValidationException(it) } }
            saved
        }
    }

    suspend fun saveDayLog(log: DayLog) { write { saveLog(log) } }

    suspend fun addTag(name: String, categoryId: Long? = null, iconKey: String = "tag"): Tag = write {
        val tag = Tag(0, name.trim(), categoryId = categoryId, iconKey = iconKey)
        validateTag(tag)
        tag.copy(id = tagsDao.insert(tag.entity()))
    }

    suspend fun updateTag(tag: Tag) { write {
        require(tagsDao.getAll().any { it.id == tag.id })
        val normalized = tag.copy(name = tag.name.trim())
        validateTag(normalized)
        tagsDao.update(normalized.entity())
    } }

    suspend fun renameTag(id: Long, name: String) {
        write {
            val tag = requireNotNull(tagsDao.getAll().find { it.id == id }).domain().copy(name = name.trim())
            validateTag(tag)
            tagsDao.update(tag.entity())
        }
    }

    suspend fun archiveTag(id: Long) { write { tagsDao.archive(id) } }

    suspend fun deleteItem(id: Long) { write {
        if (tagsDao.isUsed(id)) tagsDao.archive(id)
        else { overridesDao.delete("tag:$id"); tagsDao.delete(id) }
    } }

    /** Deletes archived own items for good, also from past days; a day left without any entry disappears. */
    suspend fun deleteItemsForever(ids: Set<Long>) { write { purgeTags(ids) } }

    /** Deletes an own category with its items, also from past days. */
    suspend fun deleteCustomCategory(id: Long) { write {
        purgeTags(tagsDao.getAll().filter { it.categoryId == id }.map { it.id }.toSet())
        overridesDao.delete("customCategory:$id")
        categoriesDao.delete(id)
    } }

    /** Back to built-in names, icons, order, visibility and choice defaults; diary entries stay. */
    suspend fun resetCustomization() { write {
        overridesDao.deleteAll()
        categoriesDao.getAll().map { it.domain() }.filter { it.builtInField() in configurableChoiceFields }
            .forEach { categoriesDao.update(it.copy(singleChoice = it.builtInField() == "sex").entity()) }
    } }

    private suspend fun purgeTags(ids: Set<Long>) {
        logsDao.getWithTags().map { it.domain() }.filter { log -> log.tagIds.any { it in ids } }
            .forEach { saveLog(it.withoutTags(ids)) }
        ids.forEach { overridesDao.delete("tag:$it"); tagsDao.delete(it) }
    }

    /** Pain diary on: shows pain and medication ([show]), brings back or creates its categories; entries stay untouched. */
    suspend fun turnOnPainDiary(categories: List<ItemSetCategory>, show: List<UiOverride>) { write {
        situationDao.upsert(situationDao.get().domain().copy(painDiary = true).entity())
        show.forEach { overridesDao.upsert(it.entity()) }
        val existing = categoriesDao.getAll().map { it.domain() }.toMutableList()
        categories.forEach { set ->
            val found = existing.find { it.itemSet == set.key }
            if (found != null) {
                if (found.archived) categoriesDao.update(found.copy(archived = false).entity())
                return@forEach
            }
            var name = set.name
            var suffix = 2
            while (existing.any { it.name.equals(name, ignoreCase = true) }) name = "${set.name} ${suffix++}"
            val category = CustomCategory(0, name, set.iconKey, 100 + existing.size, false, itemSet = set.key)
            val id = categoriesDao.insert(category.entity())
            if (set.hidden) overridesDao.upsert(UiOverride("customCategory:$id", true, category.sortOrder).entity())
            existing += category.copy(id = id)
            set.items.forEach { (item, icon) -> tagsDao.insert(Tag(0, item, categoryId = id, iconKey = icon).entity()) }
        }
    } }

    /** Pain diary off; its categories are archived only when the user asks. */
    suspend fun turnOffPainDiary(archiveCategories: Boolean) { write {
        situationDao.upsert(situationDao.get().domain().copy(painDiary = false).entity())
        if (archiveCategories) categoriesDao.getAll().map { it.domain() }.filter { it.itemSet?.startsWith(PAIN_DIARY) == true }
            .forEach { categoriesDao.update(it.copy(archived = true).entity()) }
    } }

    /** Creates a marker and its first item in one transaction, without exposing it as a category. */
    suspend fun addBuiltInItem(field: String, name: String, icon: String, categoryName: String): Tag = write {
        val categoryId = builtInCategory(field, categoryName).id
        val tag = Tag(0, name.trim(), categoryId = categoryId, iconKey = icon)
        validateTag(tag)
        tag.copy(id = tagsDao.insert(tag.entity()))
    }

    /** Choice settings live in the same marker as own items; existing diary entries stay untouched. */
    suspend fun setBuiltInChoice(field: String, singleChoice: Boolean, categoryName: String) { write {
        require(field in configurableChoiceFields)
        val category = builtInCategory(field, categoryName)
        categoriesDao.update(category.copy(singleChoice = singleChoice).entity())
    } }

    private suspend fun builtInCategory(field: String, categoryName: String): CustomCategory {
        require(field in ownItemFields)
        val categories = categoriesDao.getAll().map { it.domain() }
        val existing = categories.find { it.builtInField() == field }
        if (existing != null) return existing
        var uniqueName = categoryName
        var suffix = 2
        while (categories.any { it.name.equals(uniqueName, ignoreCase = true) }) uniqueName = "$categoryName ${suffix++}"
        val category = CustomCategory(0, uniqueName, "builtin:$field", 0, false, singleChoice = field == "sex")
        return category.copy(id = categoriesDao.insert(category.entity()))
    }

    suspend fun addCustomCategory(name: String, iconKey: String = "tag", sortOrder: Int = 0, singleChoice: Boolean = false,
        counted: Boolean = false): CustomCategory = write {
        val category = CustomCategory(0, name.trim(), iconKey, sortOrder, false, singleChoice, counted)
        validateCategory(category)
        category.copy(id = categoriesDao.insert(category.entity()))
    }

    suspend fun updateCustomCategory(category: CustomCategory) { write {
        requireNotNull(categoriesDao.getAll().find { it.id == category.id })
        val normalized = category.copy(name = category.name.trim())
        validateCategory(normalized)
        categoriesDao.update(normalized.entity())
    } }

    suspend fun setUiOverride(override: UiOverride) { write {
        val data = snapshot()
        require(validBackup(data.copy(overrides = data.overrides.filter { it.key != override.key } + override), clock()))
        overridesDao.upsert(override.entity())
    } }
    suspend fun deleteUiOverride(key: String) { write { overridesDao.delete(key) } }
    suspend fun updateSituation(situation: Situation) { write { situationDao.upsert(situation.entity()) } }

    suspend fun saveReminder(reminder: Reminder): Reminder = write {
        require(reminder.id >= 0)
        require(if (reminder.kind == ReminderKind.PERIOD_DUE) reminder.daysBefore?.let { it >= 0 } == true else reminder.daysBefore == null)
        if (reminder.id == 0L) reminder.copy(id = remindersDao.insert(reminder.entity())) else {
            val existing = requireNotNull(remindersDao.get(reminder.id))
            remindersDao.update(reminder.entity(existing.lastDeliveredDate))
            reminder
        }
    }
    suspend fun deleteReminder(id: Long) { write { remindersDao.delete(id) } }
    suspend fun markReminderDelivered(id: Long, date: LocalDate) { write { remindersDao.markDelivered(id, date.toEpochDay()) } }
    suspend fun lastDeliveredDate(id: Long): LocalDate? = remindersDao.get(id)?.lastDeliveredDate?.let(::dateFromEpochDay)
    suspend fun dismissLongCycleHint(startPeriodId: Long) { write { dismissalsDao.insert(HintDismissalEntity(startPeriodId)) } }

    /** A retry after a crash between Room commit and the DataStore flag keeps existing rows. */
    suspend fun ensureLegacyReminders(settings: AppSettings) { write {
        val existing = remindersDao.getAll().map { it.domain() }
        if (existing.none { it.kind == ReminderKind.PERIOD_DUE }) remindersDao.insert(
            Reminder(0, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(20, 0),
                settings.periodReminder, settings.periodReminderDaysBefore).entity())
        if (existing.none { it.kind == ReminderKind.DAILY_LOG }) remindersDao.insert(
            Reminder(0, ReminderKind.DAILY_LOG, null, Recurrence.Daily, settings.dailyReminderTime, settings.dailyReminder).entity())
    } }

    /** Transitional old controls only update a preset when its corresponding preference changes. */
    suspend fun updateLegacyReminders(before: AppSettings, after: AppSettings) { write {
        val rows = remindersDao.getAll()
        if (before.periodReminder != after.periodReminder || before.periodReminderDaysBefore != after.periodReminderDaysBefore) {
            require(after.periodReminderDaysBefore >= 0)
            val existing = rows.firstOrNull { it.kind == ReminderKind.PERIOD_DUE.name }
            val reminder = existing?.domain()?.copy(enabled = after.periodReminder, daysBefore = after.periodReminderDaysBefore)
                ?: Reminder(0, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(20, 0), after.periodReminder, after.periodReminderDaysBefore)
            if (existing == null) remindersDao.insert(reminder.entity()) else remindersDao.update(reminder.entity(existing.lastDeliveredDate))
        }
        if (before.dailyReminder != after.dailyReminder || before.dailyReminderTime != after.dailyReminderTime) {
            val existing = rows.firstOrNull { it.kind == ReminderKind.DAILY_LOG.name }
            val reminder = existing?.domain()?.copy(time = after.dailyReminderTime, enabled = after.dailyReminder)
                ?: Reminder(0, ReminderKind.DAILY_LOG, null, Recurrence.Daily, after.dailyReminderTime, after.dailyReminder)
            if (existing == null) remindersDao.insert(reminder.entity()) else remindersDao.update(reminder.entity(existing.lastDeliveredDate))
        }
    } }

    suspend fun updateDomainSettings(settings: BackupSettings) {
        write {
            validateSettings(settings)
            settingsDao.upsert(settings.entity())
        }
    }

    suspend fun snapshot(): BackupData = db.transaction {
        BackupData(periods = periodsDao.getAll().map { it.domain() },
            dayLogs = logsDao.getWithTags().map { it.domain() },
            tags = tagsDao.getAll().map { it.domain() }, settings = settingsDao.get().domain(),
            situation = situationDao.get().domain(), customCategories = categoriesDao.getAll().map { it.domain() },
            overrides = overridesDao.getAll().map { it.domain() }, reminders = remindersDao.getAll().map { it.domain() },
            hintDismissals = dismissalsDao.getAll().toSet())
    }

    suspend fun replaceAll(data: BackupData) {
        write {
            validateReplacement(data)
            dismissalsDao.deleteAll()
            overridesDao.deleteAll()
            remindersDao.deleteAll()
            logsDao.deleteAll()
            tagsDao.deleteAll()
            categoriesDao.deleteAll()
            periodsDao.deleteAll()
            data.periods.forEach { periodsDao.insert(it.entity()) }
            data.customCategories.forEach { categoriesDao.insert(it.entity()) }
            data.tags.forEach { tagsDao.insert(it.entity()) }
            data.dayLogs.forEach { saveLog(it) }
            settingsDao.upsert(data.settings.entity())
            situationDao.upsert(data.situation.entity())
            data.overrides.forEach { overridesDao.upsert(it.entity()) }
            data.reminders.forEach { remindersDao.insert(it.entity()) }
            data.hintDismissals.forEach { dismissalsDao.insert(HintDismissalEntity(it)) }
        }
        afterRestore(snapshot())
    }

    private suspend fun validatePeriod(period: Period) {
        PeriodRules.validate(periodsDao.getAll().map { it.domain() }, period, clock())
            ?.let { throw PeriodValidationException(it) }
    }

    private suspend fun updateValidated(period: Period): Period {
        validatePeriod(period)
        periodsDao.update(period.entity())
        return period
    }

    private suspend fun saveLog(log: DayLog) {
        require(EntrySelection.valid(log, tagsDao.getAll().map { it.domain() }, categoriesDao.getAll().map { it.domain() }))
        val date = log.date.toEpochDay()
        if (log.isEmpty()) {
            logsDao.delete(date)
        } else {
            logsDao.upsert(log.entity())
            logsDao.deleteLinks(date)
            logsDao.insertLinks(log.tagIds.map { DayTagEntity(date, it, log.tagCounts[it] ?: 1) })
        }
    }

    private fun validateSettings(settings: BackupSettings) {
        require(settings.typicalCycleLength == null || settings.typicalCycleLength in 15..90)
    }

    private fun validateReplacement(data: BackupData) {
        require(validBackup(data, clock())) { "Invalid replacement data" }
    }

    private suspend fun validateTag(tag: Tag) {
        require(tag.name.isNotBlank() && tag.iconKey.isNotBlank())
        require(tag.categoryId == null || categoriesDao.getAll().any { it.id == tag.categoryId })
        require(tagsDao.getAll().none { it.id != tag.id && it.categoryId == tag.categoryId &&
            it.name.lowercase() == tag.name.lowercase() })
    }

    private suspend fun validateCategory(category: CustomCategory) {
        require(category.name.isNotBlank() && category.iconKey.isNotBlank())
        require(categoriesDao.getAll().none { it.id != category.id && it.name.lowercase() == category.name.lowercase() })
    }

    private suspend fun <T> write(block: suspend () -> T): T = writes.withLock { db.transaction { block() } }

    private suspend fun <T> periodResult(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }
}
