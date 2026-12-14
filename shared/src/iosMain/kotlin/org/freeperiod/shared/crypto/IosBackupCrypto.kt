@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.shared.crypto

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import org.freeperiod.shared.crypto.interop.FPBackupCrypto
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

internal actual val backupCrypto: BackupCrypto = IosBackupCrypto

private object IosBackupCrypto : BackupCrypto {
    override fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        require(salt.size == BACKUP_SALT_BYTES) { "Expected a 16-byte backup salt" }
        require(iterations > 0) { "Expected a positive iteration count" }
        val text = password.concatToString()
        val utf8 = text.encodeToByteArray()
        val passwordLength = utf8.size
        utf8.fill(0)
        val key = ByteArray(BACKUP_KEY_BYTES)
        val status = salt.usePinned { pinnedSalt ->
            key.usePinned { pinnedKey ->
                CCKeyDerivationPBKDF(
                    kCCPBKDF2.convert(), text, passwordLength.convert(),
                    pinnedSalt.addressOf(0).reinterpret(), salt.size.convert(),
                    kCCPRFHmacAlgSHA256.convert(), iterations.convert(),
                    pinnedKey.addressOf(0).reinterpret(), key.size.convert(),
                )
            }
        }
        check(status == 0) { "CommonCrypto PBKDF2 failed with status $status" }
        return key
    }

    override fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plaintext: ByteArray): ByteArray {
        requireGcmParameters(key, nonce)
        val sealed = FPBackupCrypto.sealWithKey(key.toNSData(), nonce.toNSData(), aad.toNSData(), plaintext.toNSData())
        return checkNotNull(sealed) { "CryptoKit AES-GCM seal failed" }.toByteArray()
    }

    override fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertextAndTag: ByteArray): ByteArray? {
        requireGcmParameters(key, nonce)
        if (ciphertextAndTag.size < BACKUP_TAG_BYTES) return null
        return FPBackupCrypto.openWithKey(
            key.toNSData(), nonce.toNSData(), aad.toNSData(), ciphertextAndTag.toNSData(),
        )?.toByteArray()
    }
}

private fun ByteArray.toNSData(): NSData = usePinned {
    NSData.create(bytes = if (isEmpty()) null else it.addressOf(0), length = size.convert())
}

private fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { result ->
    if (result.isNotEmpty()) {
        result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    }
}
