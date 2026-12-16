package org.freeperiod.app.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.datetime.LocalDate
import org.freeperiod.engine.importing.AppImport

/** A document the user picked in the platform's file picker (android.net.Uri on Android). */
expect abstract class DocumentUri {
    // android.net.Uri declares toString abstract.
    abstract override fun toString(): String
}

/** Reads and writes documents the user picked. */
interface DocumentIo {
    suspend fun read(uri: DocumentUri): ByteArray
    suspend fun write(uri: DocumentUri, bytes: ByteArray)
}

/** java.io.IOException on Android. */
expect open class IoException() : Exception

class BackupTooLargeException : IoException()

/** The dispatcher for blocking file and database work (Dispatchers.IO). */
expect val ioDispatcher: CoroutineDispatcher

/** Reads another app's SQLite database (Bluemoon, Period Calendar). */
interface AppDatabases {
    /** Null when the file is neither or holds nothing to import. */
    fun read(bytes: ByteArray, today: LocalDate): AppImport?
}

private val SQLITE_MAGIC = "SQLite format 3\u0000".encodeToByteArray()

fun isSqliteDatabase(bytes: ByteArray) = bytes.size > 100 && SQLITE_MAGIC.indices.all { bytes[it] == SQLITE_MAGIC[it] }
