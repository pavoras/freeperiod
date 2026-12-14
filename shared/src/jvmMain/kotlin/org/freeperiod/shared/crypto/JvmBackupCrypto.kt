package org.freeperiod.shared.crypto

import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal actual val backupCrypto: BackupCrypto = JvmBackupCrypto

private object JvmBackupCrypto : BackupCrypto {
    override fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        require(salt.size == BACKUP_SALT_BYTES) { "Expected a 16-byte backup salt" }
        val spec = PBEKeySpec(password, salt, iterations, BACKUP_KEY_BYTES * Byte.SIZE_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    override fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plaintext: ByteArray): ByteArray =
        cipher(Cipher.ENCRYPT_MODE, key, nonce, aad).doFinal(plaintext)

    override fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertextAndTag: ByteArray): ByteArray? {
        val cipher = cipher(Cipher.DECRYPT_MODE, key, nonce, aad)
        if (ciphertextAndTag.size < BACKUP_TAG_BYTES) return null
        return try {
            cipher.doFinal(ciphertextAndTag)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray, aad: ByteArray): Cipher {
        requireGcmParameters(key, nonce)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(BACKUP_TAG_BYTES * Byte.SIZE_BITS, nonce))
            updateAAD(aad)
        }
    }
}
