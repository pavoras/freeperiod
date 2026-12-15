package org.freeperiod.engine.backup

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.freeperiod.engine.builtInField
import org.freeperiod.engine.readIntBigEndian
import org.freeperiod.engine.systemDate
import org.freeperiod.engine.writeIntBigEndian

/** A complete decode outcome; failures never expose partially restored data. */
sealed interface DecodeResult {
    /** An authenticated, fully validated payload ready for restore confirmation. */
    data class Ok(val data: BackupData) : DecodeResult
    /** The file does not contain a complete FreePeriod backup header. */
    data object NotABackup : DecodeResult
    /** The header format or payload schema version is unsupported. */
    data object UnsupportedVersion : DecodeResult
    /** Authentication failed because of the password or damaged ciphertext/header. */
    data object WrongPasswordOrCorrupt : DecodeResult
    /** Bounds, JSON, relationships, or domain rules are invalid. */
    data object InvalidContent : DecodeResult
}

/** Synchronous backup encryption and validation; callers run it on Dispatchers.Default. */
object BackupCodec {
    /** Default PBKDF2 work factor for exported backups. */
    const val ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 10_000_000
    private const val VERSION_OFFSET = 4
    private const val ITERATIONS_OFFSET = 5
    private const val SALT_OFFSET = 9
    private const val NONCE_OFFSET = SALT_OFFSET + BACKUP_SALT_BYTES
    private const val HEADER_BYTES = NONCE_OFFSET + BACKUP_NONCE_BYTES
    private const val MAX_FILE_BYTES = 20_000_000
    private const val MAX_JSON_BYTES = 50_000_000
    private val magic = "FPBK".encodeToByteArray()
    private val json = Json { encodeDefaults = true }

    /** Encrypts a payload with fresh salt and nonce, preserving the caller's password array. */
    fun encode(
        data: BackupData,
        password: CharArray,
        iterations: Int = ITERATIONS,
    ): ByteArray = encode(data, password, iterations, ::fillSecureRandom)

    internal fun encode(
        data: BackupData,
        password: CharArray,
        iterations: Int,
        fillRandom: (ByteArray) -> Unit,
    ): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Invalid KDF iterations" }
        val plaintext = json.encodeToString(data.currentSchema()).encodeToByteArray()
        try {
            require(plaintext.size <= MAX_JSON_BYTES && plaintext.size <= MAX_FILE_BYTES - HEADER_BYTES - BACKUP_TAG_BYTES) {
                "Backup exceeds size limit"
            }
            val salt = ByteArray(BACKUP_SALT_BYTES).also(fillRandom)
            val nonce = ByteArray(BACKUP_NONCE_BYTES).also(fillRandom)
            val header = ByteArray(HEADER_BYTES)
            magic.copyInto(header)
            header[VERSION_OFFSET] = 1
            header.writeIntBigEndian(ITERATIONS_OFFSET, iterations)
            salt.copyInto(header, SALT_OFFSET)
            nonce.copyInto(header, NONCE_OFFSET)
            val key = backupCrypto.deriveKey(password, salt, iterations)
            try {
                return header + backupCrypto.seal(key, nonce, header, plaintext)
            } finally {
                key.fill(0)
            }
        } finally {
            plaintext.fill(0)
        }
    }

    /** Decodes using the system calendar date; use the clock overload for injected app time. */
    fun decode(bytes: ByteArray, password: CharArray): DecodeResult = decode(bytes, password) { systemDate() }

    /** Decodes and validates against the date supplied by the caller's clock. */
    fun decode(bytes: ByteArray, password: CharArray, clock: () -> LocalDate): DecodeResult =
        decode(bytes, password, clock())

    internal fun decode(
        bytes: ByteArray,
        password: CharArray,
        today: LocalDate,
        maxFileBytes: Int = MAX_FILE_BYTES,
        maxJsonBytes: Int = MAX_JSON_BYTES,
    ): DecodeResult {
        if (bytes.size > maxFileBytes) return DecodeResult.InvalidContent
        if (bytes.size < HEADER_BYTES || !bytes.copyOfRange(0, 4).contentEquals(magic)) return DecodeResult.NotABackup
        val header = bytes.copyOfRange(0, HEADER_BYTES)
        if (header[VERSION_OFFSET].toInt() != 1) return DecodeResult.UnsupportedVersion
        val iterations = header.readIntBigEndian(ITERATIONS_OFFSET)
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS || bytes.size < HEADER_BYTES + BACKUP_TAG_BYTES) {
            return DecodeResult.InvalidContent
        }
        val nonce = header.copyOfRange(NONCE_OFFSET, HEADER_BYTES)
        val key = try {
            backupCrypto.deriveKey(password, header.copyOfRange(SALT_OFFSET, NONCE_OFFSET), iterations)
        } catch (_: BackupKeyDerivationException) {
            return DecodeResult.WrongPasswordOrCorrupt
        }
        val plaintext = try {
            backupCrypto.open(key, nonce, header, bytes.copyOfRange(HEADER_BYTES, bytes.size))
        } finally {
            key.fill(0)
        } ?: return DecodeResult.WrongPasswordOrCorrupt
        try {
            if (plaintext.size > maxJsonBytes) return DecodeResult.InvalidContent
            // GCM authentication has succeeded before any UTF-8 or JSON parsing.
            val text = plaintext.decodeToString(throwOnInvalidSequence = true)
            val payload = json.parseToJsonElement(text).jsonObject
            val version = payload["schemaVersion"]?.jsonPrimitive?.intOrNull ?: return DecodeResult.InvalidContent
            val data = when (version) {
                1 -> json.decodeFromJsonElement<BackupDataV1>(payload).toV2()
                2, 3, BACKUP_SCHEMA_VERSION -> json.decodeFromJsonElement<BackupData>(payload)
                else -> return DecodeResult.UnsupportedVersion
            }
            val current = data.currentSchema()
            return if (validBackup(current, today)) DecodeResult.Ok(current) else DecodeResult.InvalidContent
        } catch (_: SerializationException) {
            return DecodeResult.InvalidContent
        } catch (_: CharacterCodingException) {
            return DecodeResult.InvalidContent
        } catch (_: IllegalArgumentException) {
            return DecodeResult.InvalidContent
        } finally {
            plaintext.fill(0)
        }
    }

    private fun BackupData.currentSchema(): BackupData {
        if (schemaVersion == BACKUP_SCHEMA_VERSION) return this
        val categories = if (schemaVersion < BACKUP_SCHEMA_VERSION) customCategories.map {
            if (it.builtInField() == "sex") it.copy(singleChoice = true) else it
        } else customCategories
        return copy(schemaVersion = BACKUP_SCHEMA_VERSION, customCategories = categories)
    }
}
