package org.freeperiod.app

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** Today in the device's time zone. */
@OptIn(ExperimentalTime::class)
fun currentDate(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

// Keep the full Long epoch day used by Room, saved state and WorkManager.
fun LocalDate.toEpochDay(): Long = toEpochDays()

fun dateFromEpochDay(epochDay: Long): LocalDate = LocalDate.fromEpochDays(epochDay)

fun daysBetween(start: LocalDate, end: LocalDate): Long = end.toEpochDay() - start.toEpochDay()
