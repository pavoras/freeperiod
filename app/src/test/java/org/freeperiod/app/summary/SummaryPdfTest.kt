package org.freeperiod.app.summary

import android.content.Context
import org.freeperiod.shared.getString
import androidx.test.core.app.ApplicationProvider
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
/** Rows only: Robolectric has no working PdfDocument, so drawing is checked on a device. */
class SummaryPdfTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate(2026, 4, 12)
    private val data = BackupData(periods = listOf(Period(1, today.minus(3, DAY), today.minus(1, DAY))),
        dayLogs = listOf(DayLog(today.minus(2, DAY), flow = FlowLevel.MEDIUM, mood = Mood.GOOD, symptoms = setOf(Symptom.CRAMPS),
            pain = Pain.MILD, note = " Private ", tagIds = setOf(5, 6), tagCounts = mapOf(5L to 2))),
        tags = listOf(Tag(5, "My pills", categoryId = 1), Tag(6, "Back", categoryId = 2)), settings = BackupSettings(null, false),
        customCategories = listOf(CustomCategory(1, "Medication", "builtin:medication", 0, false),
            CustomCategory(2, "Where it hurts", "person", 100, false)),
        overrides = listOf(UiOverride("item:mood:GOOD", false, 3, label = "Content")))
    private val facts = summary(data.periods, data.dayLogs, today.minus(30, DAY), today)

    @Test fun rowsIncludeAllSexAndDischargeValuesAndOwnItemsInItemOrder() {
        val input = data.copy(dayLogs = listOf(DayLog(today, sex = setOf(Sex.UNPROTECTED, Sex.PROTECTED),
            discharge = setOf(Discharge.CREAMY, Discharge.UNUSUAL), tagIds = setOf(7))),
            tags = listOf(Tag(7, "Own", archived = true, categoryId = 3)),
            customCategories = listOf(CustomCategory(3, "Discharge", "builtin:discharge", 0, false, singleChoice = true)),
            overrides = listOf(UiOverride("tag:7", false, -2), UiOverride("item:discharge:UNUSUAL", true, -1)))
        val row = summaryRows(summary(input.periods, input.dayLogs, today, today), input, { context.getString(it) }, false).single()
        assertEquals("Sex: Protected, Unprotected; Discharge: Own, Unusual, Creamy", row.other)
    }

    @Test fun rowsUseTheUsersNamesAndCountsAndLeaveNotesOutUnlessAsked() {
        val rows = summaryRows(facts, data, { context.getString(it) }, notes = false)
        assertEquals(listOf(today.minus(3, DAY), today.minus(2, DAY), today.minus(1, DAY)), rows.map { it.date })
        assertEquals("Period", rows[0].bleeding)
        val row = rows[1]
        assertEquals("Medium", row.bleeding)
        assertEquals("Mild", row.pain)
        assertEquals("My pills ×2", row.medication)
        assertEquals("Mood: Content; Symptoms: Cramps; Where it hurts: Back", row.other)
        assertNull(row.note)
        assertEquals("Private", summaryRows(facts, data, { context.getString(it) }, notes = true)[1].note)
    }
}
