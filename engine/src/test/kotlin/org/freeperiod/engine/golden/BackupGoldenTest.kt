package org.freeperiod.engine.golden

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupCodec
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.DecodeResult
import org.freeperiod.engine.export.CsvExport
import org.junit.Assert.*
import org.junit.Test

class BackupGoldenTest {
    private val data = GoldenDiary.data
    private val json = Json { encodeDefaults = true }
    private val password = "Pässwörd-🔒".toCharArray()
    private val iterations = 600_000
    private val backupDirectory get() = goldenDirectory.resolve("backup")

    @Test fun allSchemasRestoreTheExpectedFields() {
        for (version in 1..4) {
            val label = "Backup schema $version"
            val plaintext = backupDirectory.resolve("v$version.json").readBytes()
            val encrypted = backupDirectory.resolve("v$version.fpbackup").readBytes()
            val header = header(version)
            assertArrayEquals(label, header, encrypted.copyOf(header.size))
            assertArrayEquals(label, plaintext, crypt(Cipher.DECRYPT_MODE, encrypted.copyOfRange(header.size, encrypted.size), header))
            assertEquals(label, version, json.parseToJsonElement(plaintext.decodeToString()).jsonObject
                .getValue("schemaVersion").jsonPrimitive.int)

            val result = BackupCodec.decode(encrypted, password) { GoldenDiary.today }
            assertTrue("$label decoded as $result", result is DecodeResult.Ok)
            val actual = (result as DecodeResult.Ok).data
            val expected = expectedData(version)
            assertEquals(label, 4, actual.schemaVersion)
            assertEquals("$label periods", expected.periods, actual.periods)
            assertEquals("$label day logs", expected.dayLogs, actual.dayLogs)
            assertEquals("$label tags", expected.tags, actual.tags)
            assertEquals("$label settings", expected.settings, actual.settings)
            assertEquals("$label situation", expected.situation, actual.situation)
            assertEquals("$label categories", expected.customCategories, actual.customCategories)
            assertEquals("$label overrides", expected.overrides, actual.overrides)
            assertEquals("$label reminders", expected.reminders, actual.reminders)
            assertEquals("$label hint dismissals", expected.hintDismissals, actual.hintDismissals)
        }
    }

    @Test fun currentWriterReencodesTheGoldenBackupByteForByte() {
        val encrypted = backupDirectory.resolve("v4.fpbackup").readBytes()
        val restored = BackupCodec.decode(encrypted, password) { GoldenDiary.today } as DecodeResult.Ok
        assertArrayEquals(encrypted, encodeCurrent(restored.data))
    }

    // This test class is also the opt-in generator; normal runs only read the files.
    @Test fun regenerateBackupAndCsvWhenRequested() {
        if (System.getenv("FREEPERIOD_REGENERATE_DIARY_GOLDENS") != "1") return
        backupDirectory.mkdirs()
        for (version in 1..4) {
            val plaintext = if (version == 4) json.encodeToString(data) else historicalPayload(version).toString()
            val bytes = plaintext.encodeToByteArray()
            val header = header(version)
            val encrypted = if (version == 4) encodeCurrent(data) else header + crypt(Cipher.ENCRYPT_MODE, bytes, header)
            backupDirectory.resolve("v$version.json").writeBytes(bytes)
            backupDirectory.resolve("v$version.fpbackup").writeBytes(encrypted)
        }
        val csv = goldenDirectory.resolve("csv/diary.csv")
        csv.parentFile.mkdirs()
        csv.writeText(CsvExport.export(data.periods, data.dayLogs, data.tags, data.customCategories, GoldenDiary.today))
    }

    private fun expectedData(version: Int): BackupData {
        if (version == 4) return data
        val logs = data.dayLogs.mapIndexed { index, log ->
            log.copy(
                sex = if (index == 0) setOf(Sex.PROTECTED) else log.sex,
                discharge = if (index == 0) setOf(Discharge.CREAMY) else log.discharge,
                ovulationTest = log.ovulationTest.takeIf { version >= 2 },
                tagIds = when (version) {
                    1 -> log.tagIds.intersect(setOf(11))
                    2 -> log.tagIds - setOf(14L, 15L)
                    else -> log.tagIds
                },
                tagCounts = if (version == 3) log.tagCounts else emptyMap(),
                appetite = log.appetite.takeIf { version == 3 },
                libido = log.libido.takeIf { version == 3 },
            )
        }
        return data.copy(
            dayLogs = logs,
            tags = when (version) {
                1 -> listOf(data.tags.first())
                2 -> data.tags.filter { it.id <= 13L }
                else -> data.tags
            },
            situation = if (version == 1) Situation() else data.situation.copy(painDiary = version == 3),
            customCategories = if (version == 1) emptyList() else data.customCategories
                .filter { version == 3 || it.id <= 22L }
                .map { it.copy(singleChoice = it.id == 25L || version == 3 && it.singleChoice,
                    counted = it.counted && version == 3, itemSet = it.itemSet.takeIf { version == 3 }) },
            overrides = when (version) {
                1 -> emptyList()
                2 -> data.overrides.map { UiOverride(it.key, it.hidden, it.sortOrder) }
                else -> data.overrides
            },
            reminders = if (version == 1) emptyList() else data.reminders,
            hintDismissals = if (version == 1) emptySet() else data.hintDismissals,
        )
    }

    // Writer shapes from fb51848 (v1), bbb3f73 (v2) and fc9e197^ (last v3 writer).
    private fun historicalPayload(version: Int): JsonObject {
        val oldData = expectedData(version).copy(schemaVersion = version)
        val current = json.encodeToJsonElement(BackupData.serializer(), oldData).jsonObject
        fun project(value: JsonElement, vararg fields: String): JsonObject =
            JsonObject(fields.associateWith(value.jsonObject::getValue))
        val commonLogFields = arrayOf("date", "flow", "mood", "symptoms", "pain", "sex", "discharge", "note", "tagIds")
        val logFields = commonLogFields + when (version) {
            1 -> emptyArray()
            2 -> arrayOf("ovulationTest")
            else -> arrayOf("ovulationTest", "tagCounts", "appetite", "libido")
        }
        return buildJsonObject {
            put("schemaVersion", version)
            put("periods", current.getValue("periods"))
            put("dayLogs", JsonArray(current.getValue("dayLogs").jsonArray.map { project(it, *logFields) }))
            put("tags", JsonArray(current.getValue("tags").jsonArray.map {
                if (version == 1) project(it, "id", "name", "archived") else it
            }))
            put("settings", current.getValue("settings"))
            if (version >= 2) {
                val situation = current.getValue("situation")
                put("situation", if (version == 2) project(situation, "phase", "method", "pill", "fertileWindowEnabled") else situation)
                put("customCategories", JsonArray(current.getValue("customCategories").jsonArray.map {
                    if (version == 2) project(it, "id", "name", "iconKey", "sortOrder", "archived")
                    else if (it.jsonObject.getValue("id").jsonPrimitive.long == 25L) {
                        // The stored v3 marker had the category default; the reader repairs it.
                        JsonObject(it.jsonObject + ("singleChoice" to JsonPrimitive(false)))
                    } else it
                }))
                put("overrides", JsonArray(current.getValue("overrides").jsonArray.map {
                    if (version == 2) project(it, "key", "hidden", "sortOrder") else it
                }))
                put("reminders", current.getValue("reminders"))
                put("hintDismissals", current.getValue("hintDismissals"))
            }
        }
    }

    private fun salt(version: Int) = ByteArray(16) { (version * 32 + it).toByte() }
    private fun nonce(version: Int) = ByteArray(12) { (version * 32 + 16 + it).toByte() }

    private fun encodeCurrent(value: BackupData): ByteArray = BackupCodec.encode(value, password, object : SecureRandom() {
        override fun nextBytes(bytes: ByteArray) {
            when (bytes.size) {
                16 -> salt(4).copyInto(bytes)
                12 -> nonce(4).copyInto(bytes)
                else -> error("Unexpected random byte count ${bytes.size}")
            }
        }
    })

    private fun header(version: Int): ByteArray = ByteBuffer.allocate(37)
        .put("FPBK".encodeToByteArray()).put(1.toByte()).putInt(iterations).put(salt(version)).put(nonce(version)).array()

    private fun crypt(mode: Int, bytes: ByteArray, header: ByteArray): ByteArray {
        val keySpec = PBEKeySpec(password, header.copyOfRange(9, 25), iterations, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header.copyOfRange(25, 37)))
            updateAAD(header)
            doFinal(bytes)
        }
    }
}
