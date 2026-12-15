package org.freeperiod.shared.crypto

import kotlin.test.Test
import kotlin.test.assertEquals
import org.freeperiod.engine.backup.DecodeResult
import org.freeperiod.engine.backup.BackupCodec
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings

class BackupCodecCompatibilityTest {
    @Test
    fun roundTripsBackupThroughEngineDependency() {
        val password = "Pässwörd-🔒".toCharArray()
        val data = BackupData(
            periods = emptyList(),
            dayLogs = emptyList(),
            tags = emptyList(),
            settings = BackupSettings(typicalCycleLength = null, predictionsPaused = false),
        )
        val iterations = 100_000
        val backup = BackupCodec.encode(data, password, iterations = iterations)
        assertEquals(DecodeResult.Ok(data), BackupCodec.decode(backup, password))
    }
}
