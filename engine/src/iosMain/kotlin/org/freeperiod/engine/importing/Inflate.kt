@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.engine.importing

import kotlinx.cinterop.alloc
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

internal actual fun inflateRaw(data: ByteArray, size: Int): ByteArray? = memScoped {
    if (data.isEmpty()) return@memScoped null
    val out = ByteArray(maxOf(size, 1))
    val stream = alloc<z_stream>()
    stream.zalloc = null
    stream.zfree = null
    stream.opaque = null
    // ZIP uses raw DEFLATE, with no zlib or gzip header.
    check(inflateInit2_(stream.ptr, -15, ZLIB_VERSION, sizeOf<z_stream>().convert()) == Z_OK)
    try {
        val status = data.usePinned { input ->
            out.usePinned { output ->
                stream.next_in = input.addressOf(0).reinterpret()
                stream.avail_in = data.size.convert()
                stream.next_out = output.addressOf(0).reinterpret()
                stream.avail_out = out.size.convert()
                inflate(stream.ptr, Z_FINISH)
            }
        }
        if (status == Z_BUF_ERROR) return@memScoped null
        if (status != Z_STREAM_END) throw ZipWrongPassword()
        val read = stream.total_out.toInt()
        if (read == out.size) out else out.copyOf(read)
    } finally {
        inflateEnd(stream.ptr)
    }
}
