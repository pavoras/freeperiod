package org.freeperiod.app.data

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalTime
import org.freeperiod.app.data.db.*
import org.freeperiod.app.dateFromEpochDay
import org.freeperiod.app.toEpochDay
import org.freeperiod.engine.*

internal fun CustomCategoryEntity.domain() = CustomCategory(id, name, iconKey, sortOrder, archived, singleChoice, counted, itemSet)
internal fun CustomCategory.entity() = CustomCategoryEntity(id, name, iconKey, sortOrder, archived, singleChoice, counted, itemSet)
internal fun UiOverrideEntity.domain() = UiOverride(key, hidden, sortOrder, label, iconKey, chart)
internal fun UiOverride.entity() = UiOverrideEntity(key, hidden, sortOrder, label, iconKey, chart)
internal fun SituationEntity?.domain(): Situation = if (this == null) Situation() else Situation(
    LifePhase.valueOf(phase), Method.valueOf(method), pillPackStartEpochDay?.let {
        PillSchedule(dateFromEpochDay(it), requireNotNull(pillActiveDays), requireNotNull(pillBreakDays))
    }, fertileWindowEnabled, painDiary,
)
internal fun Situation.entity() = SituationEntity(0, phase.name, method.name,
    pill?.packStart?.toEpochDay(), pill?.activeDays, pill?.breakDays, fertileWindowEnabled, painDiary)

internal fun Reminder.entity(lastDeliveredDate: Long? = null): ReminderEntity {
    val base = ReminderEntity(id = id, kind = kind.name, title = title, recurrenceKind = "DAILY",
        time = time.toJavaLocalTime().toString(), enabled = enabled, daysBefore = daysBefore, lastDeliveredDate = lastDeliveredDate)
    return when (val rule = recurrence) {
        Recurrence.Daily -> base
        is Recurrence.EveryNDays -> base.copy(recurrenceKind = "EVERY_N_DAYS", recurrenceN = rule.n, anchorEpochDay = rule.anchor.toEpochDay())
        is Recurrence.Weekly -> base.copy(recurrenceKind = "WEEKLY", weekday = rule.day.name)
        is Recurrence.MonthlyOnDay -> base.copy(recurrenceKind = "MONTHLY_ON_DAY", monthDay = rule.day)
        is Recurrence.EveryNMonths -> base.copy(recurrenceKind = "EVERY_N_MONTHS", recurrenceN = rule.n, anchorEpochDay = rule.anchor.toEpochDay())
        is Recurrence.Once -> base.copy(recurrenceKind = "ONCE", onceEpochDay = rule.date.toEpochDay())
    }
}

internal fun ReminderEntity.domain(): Reminder {
    val recurrence = when (recurrenceKind) {
        "DAILY" -> Recurrence.Daily
        "EVERY_N_DAYS" -> Recurrence.EveryNDays(requireNotNull(recurrenceN), dateFromEpochDay(requireNotNull(anchorEpochDay)))
        "WEEKLY" -> Recurrence.Weekly(DayOfWeek.valueOf(requireNotNull(weekday)))
        "MONTHLY_ON_DAY" -> Recurrence.MonthlyOnDay(requireNotNull(monthDay))
        "EVERY_N_MONTHS" -> Recurrence.EveryNMonths(requireNotNull(recurrenceN), dateFromEpochDay(requireNotNull(anchorEpochDay)))
        "ONCE" -> Recurrence.Once(dateFromEpochDay(requireNotNull(onceEpochDay)))
        else -> error("Unknown recurrence kind")
    }
    return Reminder(id, ReminderKind.valueOf(kind), title, recurrence,
        java.time.LocalTime.parse(time).toKotlinLocalTime(), enabled, daysBefore)
}
