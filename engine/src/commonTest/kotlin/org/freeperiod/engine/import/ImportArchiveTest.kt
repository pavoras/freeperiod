package org.freeperiod.engine.importing

import kotlinx.datetime.LocalDate
import org.freeperiod.engine.FlowLevel
import org.freeperiod.engine.Mood
import org.freeperiod.engine.Period
import org.freeperiod.engine.Symptom
import kotlin.test.*

class ImportArchiveTest {
    @Test fun readsHuffmanCompressedDataAndChecksCrc() {
        val content = "Raw DEFLATE is used in ZIP. ".repeat(20).encodeToByteArray()
        val deflated = "0b4a2c57707175f3710c7155c82c56282d4e4d51c8cc5388f20cd053081a951b952b46950300".hexToByteArray()
        val bytes = testZip("export.txt", content, null, compressed = deflated)
        assertContentEquals(content, ImportArchive.files(bytes).single())
        assertEquals(0xcbf43926.toInt(), zipCrc32("123456789".encodeToByteArray()))

        val wrongCrc = testZip("export.txt", ByteArray(content.size), null, compressed = deflated)
        assertTrue(ImportArchive.files(wrongCrc).isEmpty())
    }

    @Test fun rejectsTruncatedDeflateEvenWhenOutputHasTheExpectedCrc() {
        val content = "abc".encodeToByteArray()
        // A non-final stored block with the entire payload, followed by no final block.
        val truncated = "000300fcff".hexToByteArray() + content
        val bytes = testZip("export.txt", content, null, compressed = truncated)
        assertTrue(ImportArchive.files(bytes).isEmpty())
        val complete = testZip("export.txt", content, null, compressed = truncated + "010000ffff".hexToByteArray())
        assertContentEquals(content, ImportArchive.files(complete).single())
    }

    @Test fun rejectsDeflateOutputLargerThanTheDeclaredSize() {
        val content = "abc".encodeToByteArray()
        val oversized = "010400fbff".hexToByteArray() + "abcd".encodeToByteArray()
        val bytes = testZip("export.txt", content, null, compressed = oversized)
        assertTrue(ImportArchive.files(bytes).isEmpty())
    }

    private val today = LocalDate.parse("2026-11-13")
    // Made-up days in the shape of Clue's backup.
    private val clue = """{"data": [{"day": "2026-10-02T00:00:00Z", "period": "heavy"},
        {"day": "2026-10-03T00:00:00Z", "period": "light"}]}""".encodeToByteArray()

    @Test fun aFileThatIsNoZipIsItself() {
        val bytes = "Start,End".encodeToByteArray()
        assertSame(bytes, ImportArchive.files(bytes).single())
    }

    @Test fun passwordProtectedClueDownloadIsReadAfterThePassword() {
        val zip = testZip("ClueDataExport.json", clue, "clue-test-pw")
        assertFailsWith<ZipPasswordRequired> { ImportArchive.files(zip) }
        assertFailsWith<ZipWrongPassword> { ImportArchive.files(zip, "wrong".toCharArray()) }
        val file = ImportArchive.files(zip, "clue-test-pw".toCharArray()).single()
        val imported = requireNotNull(ClueImport.parse(file, today))
        assertEquals(listOf(Period(0, LocalDate.parse("2026-10-02"), LocalDate.parse("2026-10-03"))), imported.periods)
        assertEquals(FlowLevel.HEAVY, imported.dayLogs.first().flow)
    }

    @Test fun clueDataDownloadIsRead() {
        // Made-up entries in the shape of measurements.json from Clue's "Download my data" ZIP.
        val download = """[{"type": "period", "date": "2026-10-02", "id": "a", "value": {"option": "heavy"}},
            {"type": "period", "date": "2026-10-03", "id": "b", "value": {"option": "light"}},
            {"type": "pain", "date": "2026-10-02", "id": "c", "value": [{"option": "cramps"}, {"option": "lower_back"}]},
            {"type": "feelings", "date": "2026-10-03", "id": "d", "value": [{"option": "happy"}]},
            {"type": "skin", "date": "2026-10-03", "id": "e", "value": [{"option": "ok"}]},
            {"type": "spotting", "date": "2026-10-20", "id": "f", "value": [{"option": "red"}]}]""".encodeToByteArray()
        // Clue's ZIP puts CRC and sizes after the data, so ZipCrypto checks the password against the file time.
        val zip = testZip("measurements.json", download, "clue-test-pw", descriptor = true)
        assertFailsWith<ZipWrongPassword> { ImportArchive.files(zip, "wrong".toCharArray()) }
        val imported = requireNotNull(ClueImport.parse(ImportArchive.files(zip, "clue-test-pw".toCharArray()).single(), today))
        assertEquals(listOf(Period(0, LocalDate.parse("2026-10-02"), LocalDate.parse("2026-10-03"))), imported.periods)
        val logs = imported.dayLogs.associateBy { it.date.toString() }
        assertEquals(setOf(Symptom.CRAMPS, Symptom.BACKACHE), logs.getValue("2026-10-02").symptoms)
        assertEquals(Mood.GOOD, logs.getValue("2026-10-03").mood)
        assertEquals(FlowLevel.SPOTTING, logs.getValue("2026-10-20").flow)
        // Options without a counterpart are kept under Clue's names; mapped ones are not repeated.
        assertEquals(mapOf("2026-10-03" to setOf(AppItem("Ok", "Skin")), "2026-10-20" to setOf(AppItem("Red", "Spotting"))),
            imported.items.mapKeys { it.key.toString() })
    }

    @Test fun plainZipNeedsNoPassword() {
        assertContentEquals(clue, ImportArchive.files(testZip("backup.cluedata", clue, null)).single())
    }

    @Test fun aDamagedZipFails() {
        assertFailsWith<Exception> { ImportArchive.files(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4, 0)) }
    }
}
