package org.freeperiod.engine.importing

/**
 * A one-entry ZIP like Flo's: deflated, and with ZipCrypto when a password is given. With [descriptor] the CRC and sizes
 * follow the data (flag 8) and the password check byte comes from the file time, as in Clue's download.
 */
internal fun testZip(
    name: String,
    content: ByteArray,
    password: String?,
    descriptor: Boolean = false,
    compressed: ByteArray = storedDeflateBlock(content),
): ByteArray {
    val time = 0x6A5C
    val crc = zipCrc32(content)
    val data = if (password == null) compressed else {
        val keys = ZipCryptoKeys(password.toCharArray())
        val check = if (descriptor) (time ushr 8).toByte() else (crc ushr 24).toByte()
        val header = ByteArray(12) { if (it == 11) check else (it * 37).toByte() }
        (header + compressed).map(keys::encrypt).toByteArray()
    }
    val flags = (if (password == null) 0x800 else 0x801) or (if (descriptor) 8 else 0)
    val nameBytes = name.encodeToByteArray()
    val local = le { putInt(0x04034b50); putShort(20); putShort(flags); putShort(8); putInt(time)
        if (descriptor) { putInt(0); putInt(0); putInt(0) } else { putInt(crc); putInt(data.size); putInt(content.size) }
        putShort(nameBytes.size); putShort(0) }
    val trailer = if (descriptor) le { putInt(0x08074b50); putInt(crc); putInt(data.size); putInt(content.size) } else ByteArray(0)
    val central = le { putInt(0x02014b50); putShort(20); putShort(20); putShort(flags); putShort(8); putInt(time)
        putInt(crc); putInt(data.size); putInt(content.size); putShort(nameBytes.size); putShort(0); putShort(0)
        putShort(0); putShort(0); putInt(0); putInt(0) }
    val centralStart = local.size + nameBytes.size + data.size + trailer.size
    val end = le { putInt(0x06054b50); putShort(0); putShort(0); putShort(1); putShort(1)
        putInt(central.size + nameBytes.size); putInt(centralStart); putShort(0) }
    return local + nameBytes + data + trailer + central + nameBytes + end
}

// A single final, uncompressed DEFLATE block, with little-endian LEN and NLEN.
private fun storedDeflateBlock(bytes: ByteArray): ByteArray {
    require(bytes.size <= 0xffff)
    return le {
        add(1)
        putShort(bytes.size)
        putShort(bytes.size.inv())
    } + bytes
}

private fun le(fill: MutableList<Byte>.() -> Unit) = buildList(fill).toByteArray()

private fun MutableList<Byte>.putShort(value: Int) {
    add(value.toByte())
    add((value ushr 8).toByte())
}

private fun MutableList<Byte>.putInt(value: Int) {
    putShort(value)
    putShort(value ushr 16)
}
