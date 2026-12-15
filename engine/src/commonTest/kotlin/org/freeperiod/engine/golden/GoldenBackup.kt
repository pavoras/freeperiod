package org.freeperiod.engine.golden

import org.freeperiod.engine.*
import org.freeperiod.engine.backup.BackupCodec
import org.freeperiod.engine.backup.BackupData

internal val goldenPassword get() = "Pässwörd-🔒".toCharArray()
internal const val GOLDEN_ITERATIONS = 600_000

internal fun goldenSalt(version: Int) = ByteArray(16) { (version * 32 + it).toByte() }
internal fun goldenNonce(version: Int) = ByteArray(12) { (version * 32 + 16 + it).toByte() }

internal fun goldenHeader(version: Int): ByteArray =
    "FPBK".encodeToByteArray() + byteArrayOf(1, 0, 9, 0x27, 0xc0.toByte()) + goldenSalt(version) + goldenNonce(version)

internal fun encodeGoldenBackup(value: BackupData): ByteArray =
    BackupCodec.encode(value, goldenPassword, GOLDEN_ITERATIONS) { bytes ->
        when (bytes.size) {
            16 -> goldenSalt(4).copyInto(bytes)
            12 -> goldenNonce(4).copyInto(bytes)
            else -> error("Unexpected random byte count ${bytes.size}")
        }
    }

internal fun expectedGoldenData(version: Int): BackupData {
    val data = GoldenDiary.data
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
