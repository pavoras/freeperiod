package org.freeperiod.shared.crypto

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import org.freeperiod.engine.backup.BackupCodec
import org.freeperiod.engine.backup.BackupData
import org.freeperiod.engine.backup.BackupSettings

class BackupCodecCompatibilityTest {
    @Test
    fun matchesBackupCodecEncryption() {
        val password = "Pässwörd-🔒".toCharArray()
        val data = BackupData(
            periods = emptyList(),
            dayLogs = emptyList(),
            tags = emptyList(),
            settings = BackupSettings(typicalCycleLength = null, predictionsPaused = false),
        )
        val iterations = 100_000
        val backup = BackupCodec.encode(data, password, iterations = iterations)
        val header = backup.copyOfRange(0, 37)
        val salt = header.copyOfRange(9, 25)
        val nonce = header.copyOfRange(25, 37)
        val encrypted = backup.copyOfRange(header.size, backup.size)
        val key = backupCrypto.deriveKey(password, salt, iterations)
        val plaintext = assertNotNull(backupCrypto.open(key, nonce, header, encrypted))

        assertContentEquals(encrypted, backupCrypto.seal(key, nonce, header, plaintext))
    }
}
