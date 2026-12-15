package org.freeperiod.engine.backup

internal const val BACKUP_KEY_BYTES = 32
internal const val BACKUP_SALT_BYTES = 16
internal const val BACKUP_NONCE_BYTES = 12
internal const val BACKUP_TAG_BYTES = 16

internal interface BackupCrypto {
    /** PBKDF2-HMAC-SHA256 with a UTF-8 password and a 256-bit result. */
    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray

    /** AES-256-GCM output is ciphertext followed by the tag. AAD is supplied separately. */
    fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plaintext: ByteArray): ByteArray

    /** Returns null when the ciphertext, tag or AAD fails authentication. */
    fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertextAndTag: ByteArray): ByteArray?
}

internal expect val backupCrypto: BackupCrypto
internal expect fun fillSecureRandom(bytes: ByteArray)

internal class BackupKeyDerivationException(cause: Throwable? = null) : Exception("Backup key derivation failed", cause)

internal fun requireGcmParameters(key: ByteArray, nonce: ByteArray) {
    require(key.size == BACKUP_KEY_BYTES) { "Expected a 256-bit AES key" }
    require(nonce.size == BACKUP_NONCE_BYTES) { "Expected a 96-bit GCM nonce" }
}
