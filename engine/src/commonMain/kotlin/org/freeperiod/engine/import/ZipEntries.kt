package org.freeperiod.engine.importing

import org.freeperiod.engine.readIntLittleEndian
import org.freeperiod.engine.readShortLittleEndian

/** Thrown when an encrypted entry is read without a password. */
class ZipPasswordRequired : Exception()

/** Thrown when the password is wrong or the archive is damaged (the two can't be told apart). */
class ZipWrongPassword : Exception()

/**
 * Minimal ZIP reader for exports other apps send by e-mail: stored or deflated entries, optionally with
 * the traditional PKWARE encryption ("ZipCrypto") that Flo's support uses. No other ZIP features.
 */
class ZipEntries(private val bytes: ByteArray) {
    data class Entry(val name: String, internal val flags: Int, internal val method: Int, internal val crc: Int,
        internal val compressed: Int, val size: Int, internal val localOffset: Int, internal val time: Int = 0) {
        val encrypted get() = flags and 1 != 0
    }

    val entries: List<Entry> = readCentralDirectory()

    fun read(entry: Entry, password: CharArray? = null): ByteArray {
        require(entry.size in 0..MAX_ENTRY) { "Entry too large" }
        val offset = entry.localOffset
        require(offset in 0..bytes.size - 30 && bytes.readIntLittleEndian(offset) == LOCAL_HEADER) { "Not a local header" }
        val start = offset + 30 + bytes.readShortLittleEndian(offset + 26) + bytes.readShortLittleEndian(offset + 28)
        require(start in 0..bytes.size && entry.compressed in 0..bytes.size - start) { "Truncated entry" }
        var data = bytes.copyOfRange(start, start + entry.compressed)
        if (entry.encrypted) data = decrypt(data, password ?: throw ZipPasswordRequired(), entry)
        val plain = when (entry.method) {
            0 -> data
            8 -> inflateRaw(data, entry.size)
            else -> error("Unsupported compression")
        }
        if (plain == null || plain.size != entry.size || zipCrc32(plain) != entry.crc) {
            if (entry.encrypted) throw ZipWrongPassword() else error("Damaged entry")
        }
        return plain
    }

    private fun readCentralDirectory(): List<Entry> {
        val end = (bytes.size - 22 downTo maxOf(0, bytes.size - 22 - 65535)).firstOrNull {
            bytes.readIntLittleEndian(it) == END_RECORD
        }
            ?: error("Not a ZIP")
        val count = bytes.readShortLittleEndian(end + 10)
        var offset = bytes.readIntLittleEndian(end + 16)
        return List(count) {
            require(offset in 0..bytes.size - 46 && bytes.readIntLittleEndian(offset) == CENTRAL_HEADER) { "Damaged ZIP" }
            val nameStart = offset + 46
            val nameLength = bytes.readShortLittleEndian(offset + 28)
            val extraLength = bytes.readShortLittleEndian(offset + 30)
            val commentLength = bytes.readShortLittleEndian(offset + 32)
            require(nameLength + extraLength + commentLength <= bytes.size - nameStart) { "Truncated ZIP directory" }
            val entry = Entry(bytes.decodeToString(nameStart, nameStart + nameLength),
                bytes.readShortLittleEndian(offset + 8), bytes.readShortLittleEndian(offset + 10),
                bytes.readIntLittleEndian(offset + 16), bytes.readIntLittleEndian(offset + 20),
                bytes.readIntLittleEndian(offset + 24), bytes.readIntLittleEndian(offset + 42),
                bytes.readShortLittleEndian(offset + 12))
            offset = nameStart + nameLength + extraLength + commentLength
            entry
        }
    }

    private fun decrypt(data: ByteArray, password: CharArray, entry: Entry): ByteArray {
        if (data.size < 12) throw ZipWrongPassword()
        val keys = ZipCryptoKeys(password)
        val plain = ByteArray(data.size) { keys.decrypt(data[it]) }
        // The last header byte repeats the high byte of the CRC, or of the file time when sizes and CRC follow the
        // data (flag 8, as in Clue's download): a quick check before inflating.
        val check = if (entry.flags and 8 != 0) (entry.time ushr 8).toByte() else (entry.crc ushr 24).toByte()
        if (plain[11] != check) throw ZipWrongPassword()
        return plain.copyOfRange(12, plain.size)
    }

    private companion object {
        const val LOCAL_HEADER = 0x04034b50
        const val CENTRAL_HEADER = 0x02014b50
        const val END_RECORD = 0x06054b50
        const val MAX_ENTRY = 32 * 1024 * 1024
    }
}

/** The three-key stream cipher of the traditional PKWARE ZIP encryption. */
internal class ZipCryptoKeys(password: CharArray) {
    private var key0 = 305419896
    private var key1 = 591751049
    private var key2 = 878082192

    init {
        val bytes = password.concatToString().encodeToByteArray()
        bytes.forEach { update(it) }
        bytes.fill(0)
    }

    fun decrypt(cipher: Byte): Byte {
        val plain = (cipher.toInt() xor streamByte()).toByte()
        update(plain)
        return plain
    }

    fun encrypt(plain: Byte): Byte {
        val cipher = (plain.toInt() xor streamByte()).toByte()
        update(plain)
        return cipher
    }

    private fun streamByte(): Int {
        val temp = key2 or 2
        return ((temp * (temp xor 1)) ushr 8) and 0xff
    }

    private fun update(byte: Byte) {
        key0 = crc(key0, byte.toInt())
        key1 = (key1 + (key0 and 0xff)) * 134775813 + 1
        key2 = crc(key2, key1 ushr 24)
    }
}

/** Returns null if the stream cannot end within the declared output size. */
internal expect fun inflateRaw(data: ByteArray, size: Int): ByteArray?

internal fun zipCrc32(bytes: ByteArray): Int {
    var value = -1
    for (byte in bytes) value = crc(value, byte.toInt())
    return value.inv()
}

private fun crc(value: Int, byte: Int): Int = CRC_TABLE[(value xor byte) and 0xff] xor (value ushr 8)

private val CRC_TABLE = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) 0xEDB88320.toInt() xor (c ushr 1) else c ushr 1 }
    c
}
