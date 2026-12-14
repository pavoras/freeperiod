package org.freeperiod.app

import java.time.LocalDate as JavaLocalDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

internal fun currentDate(): LocalDate = JavaLocalDate.now().toKotlinLocalDate()

// Keep the full Long epoch day used by Room, saved state and WorkManager.
internal fun LocalDate.toEpochDay(): Long = toJavaLocalDate().toEpochDay()

internal fun dateFromEpochDay(epochDay: Long): LocalDate = JavaLocalDate.ofEpochDay(epochDay).toKotlinLocalDate()

internal fun daysBetween(start: LocalDate, end: LocalDate): Long = end.toEpochDay() - start.toEpochDay()
