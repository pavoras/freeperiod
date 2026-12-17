@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.app.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.freeperiod.shared.exportToFiles
import platform.Foundation.NSData
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionComplete
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.posix.memcpy

actual abstract class DocumentUri {
    actual abstract override fun toString(): String
}

/**
 * A file from the document picker (a private copy the picker made), or, with [export], a new file the app writes into
 * its temporary folder first and the user then saves with the Files export picker.
 */
class IosDocument(val url: NSURL, val export: Boolean = false) : DocumentUri() {
    override fun toString(): String = url.absoluteString.orEmpty()
}

actual open class IoException actual constructor() : Exception()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

/** The same limit as Android's BackupIo. */
private const val MAX_DOCUMENT_BYTES = 20_000_000

/** Reads picked files and saves new ones through the Files export picker; temporary copies are removed afterwards. */
object IosDocumentIo : DocumentIo {
    override suspend fun read(uri: DocumentUri): ByteArray = withContext(ioDispatcher) {
        val url = (uri as IosDocument).url
        try {
            // The size first: any file can be picked, and a large one must not be loaded whole.
            val size = url.path?.let { NSFileManager.defaultManager.attributesOfItemAtPath(it, null)?.get(NSFileSize) as? NSNumber }
                ?: throw IoException()
            if (size.unsignedLongLongValue > MAX_DOCUMENT_BYTES.toULong()) throw BackupTooLargeException()
            val data = NSData.dataWithContentsOfURL(url) ?: throw IoException()
            if (data.length > MAX_DOCUMENT_BYTES.toULong()) throw BackupTooLargeException()
            data.toByteArray()
        } finally { NSFileManager.defaultManager.removeItemAtURL(url, null) }
    }

    override suspend fun write(uri: DocumentUri, bytes: ByteArray) {
        val document = uri as IosDocument
        try {
            val written = withContext(ioDispatcher) {
                bytes.toNSData().writeToURL(document.url, NSDataWritingAtomic or NSDataWritingFileProtectionComplete, null)
            }
            if (!written || !exportToFiles(document.url)) throw IoException()
        } finally {
            withContext(ioDispatcher) { NSFileManager.defaultManager.removeItemAtURL(document.url, null) }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}

@OptIn(ExperimentalForeignApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.dataWithBytes(it.addressOf(0), size.toULong()) }
