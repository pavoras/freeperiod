@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.engine.golden

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.getenv
import platform.posix.memcpy

internal actual fun readGolden(path: String): ByteArray {
    val directory = checkNotNull(getenv("FREEPERIOD_GOLDEN_DIR")) { "Missing golden fixture directory" }.toKString()
    val data = checkNotNull(NSData.dataWithContentsOfFile("$directory/$path")) { "Missing golden fixture $path" }
    return ByteArray(data.length.toInt()).also { bytes ->
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    }
}
