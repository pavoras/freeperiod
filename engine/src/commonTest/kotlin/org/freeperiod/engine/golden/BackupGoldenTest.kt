package org.freeperiod.engine.golden

import kotlinx.serialization.json.*
import org.freeperiod.engine.backup.BackupCodec
import org.freeperiod.engine.backup.DecodeResult
import org.freeperiod.engine.backup.backupCrypto
import kotlin.test.*

class BackupGoldenTest {
    private val json = Json { encodeDefaults = true }
    private val password = goldenPassword

    @Test fun allSchemasRestoreTheExpectedFields() {
        for (version in 1..4) {
            val label = "Backup schema $version"
            val plaintext = readGolden("backup/v$version.json")
            val encrypted = readGolden("backup/v$version.fpbackup")
            val header = goldenHeader(version)
            assertContentEquals(header, encrypted.copyOf(header.size), label)
            val key = backupCrypto.deriveKey(password, goldenSalt(version), GOLDEN_ITERATIONS)
            try {
                assertContentEquals(plaintext,
                    backupCrypto.open(key, goldenNonce(version), header, encrypted.copyOfRange(header.size, encrypted.size)), label)
            } finally {
                key.fill(0)
            }
            assertEquals(version, json.parseToJsonElement(plaintext.decodeToString()).jsonObject
                .getValue("schemaVersion").jsonPrimitive.int, label)

            val result = BackupCodec.decode(encrypted, password) { GoldenDiary.today }
            val actual = assertIs<DecodeResult.Ok>(result, "$label decoded as $result").data
            val expected = expectedGoldenData(version)
            assertEquals(4, actual.schemaVersion, label)
            assertEquals(expected.periods, actual.periods, "$label periods")
            assertEquals(expected.dayLogs, actual.dayLogs, "$label day logs")
            assertEquals(expected.tags, actual.tags, "$label tags")
            assertEquals(expected.settings, actual.settings, "$label settings")
            assertEquals(expected.situation, actual.situation, "$label situation")
            assertEquals(expected.customCategories, actual.customCategories, "$label categories")
            assertEquals(expected.overrides, actual.overrides, "$label overrides")
            assertEquals(expected.reminders, actual.reminders, "$label reminders")
            assertEquals(expected.hintDismissals, actual.hintDismissals, "$label hint dismissals")
        }
    }

    @Test fun currentWriterReencodesTheGoldenBackupByteForByte() {
        val encrypted = readGolden("backup/v4.fpbackup")
        val restored = BackupCodec.decode(encrypted, password) { GoldenDiary.today } as DecodeResult.Ok
        assertContentEquals(encrypted, encodeGoldenBackup(restored.data))
        assertContentEquals(encrypted, encodeGoldenBackup(restored.data.copy(schemaVersion = 3)))
    }
}
