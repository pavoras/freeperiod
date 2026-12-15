package org.freeperiod.engine.backup

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class BackupCryptoTest {
    // Generated with JDK 17 PBKDF2WithHmacSHA256 and AES/GCM/NoPadding.
    private val password = "Pässwörd-🔒".toCharArray()
    private val salt = "000102030405060708090a0b0c0d0e0f".hexToByteArray()
    private val iterations = 600_000
    private val key = "627300f4b77a468cd4d0d685f6f253901d1343c41ac5eb7bb65e6295df28dea8".hexToByteArray()
    private val nonce = "101112131415161718191a1b".hexToByteArray()
    private val aad = "4650424b01000927c0000102030405060708090a0b0c0d0e0f101112131415161718191a1b".hexToByteArray()
    private val plaintext = "FreePeriod backup".encodeToByteArray()
    private val ciphertextAndTag =
        "98168a68efb8f8563e91277e6e32f41023d92eefcd8fc27a5f35a224f3514465c9".hexToByteArray()

    @Test
    fun derivesKeyWithUtf8Password() {
        assertContentEquals(key, backupCrypto.deriveKey(password, salt, iterations))
    }

    @Test
    fun sealsAndOpensCiphertextWithAppendedTag() {
        assertContentEquals(ciphertextAndTag, backupCrypto.seal(key, nonce, aad, plaintext))
        assertContentEquals(plaintext, backupCrypto.open(key, nonce, aad, ciphertextAndTag))
    }

    @Test
    fun rejectsWrongTag() {
        val wrongTag = ciphertextAndTag.copyOf()
        wrongTag[wrongTag.lastIndex] = (wrongTag.last().toInt() xor 1).toByte()
        assertNull(backupCrypto.open(key, nonce, aad, wrongTag))
    }

    @Test
    fun rejectsWrongAad() {
        val wrongAad = aad.copyOf()
        wrongAad[0] = (wrongAad[0].toInt() xor 1).toByte()
        assertNull(backupCrypto.open(key, nonce, wrongAad, ciphertextAndTag))
    }

    @Test
    fun opensEmptyPlaintextAndRejectsTruncatedTag() {
        val empty = ByteArray(0)
        val tag = backupCrypto.seal(key, nonce, empty, empty)
        assertContentEquals(empty, backupCrypto.open(key, nonce, empty, tag))
        assertNull(backupCrypto.open(key, nonce, empty, tag.copyOf(tag.size - 1)))
    }
}
