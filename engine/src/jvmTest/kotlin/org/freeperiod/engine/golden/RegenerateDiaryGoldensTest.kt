package org.freeperiod.engine.golden

import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.export.CsvExport

class RegenerateDiaryGoldensTest {
    private val data = GoldenDiary.data
    private val json = Json { encodeDefaults = true }
    private val password = goldenPassword
    private val backupDirectory get() = goldenDirectory.resolve("backup")

    // Normal JVM runs only read the fixtures.
    @Test fun regenerateBackupAndCsvWhenRequested() {
        if (System.getenv("FREEPERIOD_REGENERATE_DIARY_GOLDENS") != "1") return
        backupDirectory.mkdirs()
        for (version in 1..4) {
            val plaintext = if (version == 4) json.encodeToString(data) else historicalPayload(version).toString()
            val bytes = plaintext.encodeToByteArray()
            val header = goldenHeader(version)
            val encrypted = if (version == 4) encodeGoldenBackup(data) else header + crypt(Cipher.ENCRYPT_MODE, bytes, header)
            backupDirectory.resolve("v$version.json").writeBytes(bytes)
            backupDirectory.resolve("v$version.fpbackup").writeBytes(encrypted)
        }
        val csv = goldenDirectory.resolve("csv/diary.csv")
        csv.parentFile.mkdirs()
        csv.writeText(CsvExport.export(data.periods, data.dayLogs, data.tags, data.customCategories, GoldenDiary.today))
    }

    // Writer shapes from fb51848 (v1), bbb3f73 (v2) and fc9e197^ (last v3 writer).
    private fun historicalPayload(version: Int): JsonObject {
        val oldData = expectedGoldenData(version).copy(schemaVersion = version)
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

    private fun crypt(mode: Int, bytes: ByteArray, header: ByteArray): ByteArray {
        val keySpec = PBEKeySpec(password, header.copyOfRange(9, 25), GOLDEN_ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header.copyOfRange(25, 37)))
            updateAAD(header)
            doFinal(bytes)
        }
    }
}
