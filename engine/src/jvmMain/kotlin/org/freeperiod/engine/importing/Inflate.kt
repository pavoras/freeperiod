package org.freeperiod.engine.importing

import java.util.zip.DataFormatException
import java.util.zip.Inflater

internal actual fun inflateRaw(data: ByteArray, size: Int): ByteArray {
    val inflater = Inflater(true)
    try {
        inflater.setInput(data)
        val out = ByteArray(size)
        var read = 0
        while (read < size && !inflater.finished()) {
            val n = inflater.inflate(out, read, size - read)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            read += n
        }
        return if (read == size) out else out.copyOf(read)
    } catch (_: DataFormatException) {
        throw ZipWrongPassword()
    } finally {
        inflater.end()
    }
}
