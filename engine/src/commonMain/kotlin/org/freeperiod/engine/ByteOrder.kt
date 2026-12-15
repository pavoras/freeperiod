package org.freeperiod.engine

internal fun ByteArray.readIntBigEndian(offset: Int): Int =
    (unsignedByte(offset) shl 24) or (unsignedByte(offset + 1) shl 16) or
        (unsignedByte(offset + 2) shl 8) or unsignedByte(offset + 3)

internal fun ByteArray.writeIntBigEndian(offset: Int, value: Int) {
    this[offset] = (value ushr 24).toByte()
    this[offset + 1] = (value ushr 16).toByte()
    this[offset + 2] = (value ushr 8).toByte()
    this[offset + 3] = value.toByte()
}

internal fun ByteArray.readIntLittleEndian(offset: Int): Int =
    readShortLittleEndian(offset) or (readShortLittleEndian(offset + 2) shl 16)

internal fun ByteArray.readShortLittleEndian(offset: Int): Int =
    unsignedByte(offset) or (unsignedByte(offset + 1) shl 8)

private fun ByteArray.unsignedByte(offset: Int): Int = this[offset].toInt() and 0xff
