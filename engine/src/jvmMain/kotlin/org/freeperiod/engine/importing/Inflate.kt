package org.freeperiod.engine.importing

import java.util.zip.DataFormatException
import java.util.zip.Inflater

internal actual fun inflateRaw(data: ByteArray, size: Int): ByteArray? {
    val inflater = Inflater(true)
    try {
        inflater.setInput(data)
        val out = ByteArray(maxOf(size, 1))
        var read = 0
        while (read < out.size && !inflater.finished()) {
            val n = inflater.inflate(out, read, out.size - read)
            if (n == 0) break
            read += n
        }
        if (!inflater.finished()) return null
        return if (read == out.size) out else out.copyOf(read)
    } catch (_: DataFormatException) {
        throw ZipWrongPassword()
    } finally {
        inflater.end()
    }
}
