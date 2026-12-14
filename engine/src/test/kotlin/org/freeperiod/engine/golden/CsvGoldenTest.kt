package org.freeperiod.engine.golden

import org.freeperiod.engine.CycleUse
import org.freeperiod.engine.export.CsvExport
import org.freeperiod.engine.importing.CsvImport
import org.freeperiod.engine.importing.CsvImportResult
import org.junit.Assert.*
import org.junit.Test

class CsvGoldenTest {
    private val data = GoldenDiary.data
    private val fixture get() = goldenDirectory.resolve("csv/diary.csv")

    @Test fun exportsTheSameBytes() {
        val exported = CsvExport.export(data.periods, data.dayLogs, data.tags, data.customCategories, GoldenDiary.today)
        assertArrayEquals(fixture.readBytes(), exported.encodeToByteArray())
    }

    @Test fun importsAllCsvFieldsWithTheExistingCatalog() {
        val imported = CsvImport.parse(fixture.readText(), tags = data.tags,
            customCategories = data.customCategories) as CsvImportResult.Parsed
        val expectedPeriods = data.periods.map {
            it.copy(id = 0, end = it.end ?: GoldenDiary.today, cycleUse = CycleUse.AUTO)
        }
        assertEquals(expectedPeriods, imported.periods)
        assertEquals(data.dayLogs, imported.dayLogs)
        assertEquals(data.tags, imported.tags)
        assertEquals(data.customCategories, imported.customCategories)
    }

    @Test fun importsIntoAnEmptyDiaryAndReexportsIdenticalBytes() {
        val imported = CsvImport.parse(fixture.readText()) as CsvImportResult.Parsed
        val exported = CsvExport.export(imported.periods, imported.dayLogs, imported.tags,
            imported.customCategories, GoldenDiary.today)
        assertArrayEquals(fixture.readBytes(), exported.encodeToByteArray())
    }
}
