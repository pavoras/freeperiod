package org.freeperiod.app.backup

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TreeAccess(private val resolver: ContentResolver) : FolderAccess {
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    override fun keep(uri: String): String {
        val tree = Uri.parse(uri)
        resolver.takePersistableUriPermission(tree, flags)
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return resolver.query(folder, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: tree.lastPathSegment.orEmpty()
    }

    override fun release(uri: String) = resolver.releasePersistableUriPermission(Uri.parse(uri), flags)
    override fun open(uri: String): BackupFolder = TreeFolder(resolver, Uri.parse(uri))
}

/** A document tree granted through the system folder picker. */
class TreeFolder(private val resolver: ContentResolver, private val tree: Uri) : BackupFolder {
    private val parent get() = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun children(): Map<String, Uri> {
        val list = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        // The Bundle form is what document providers implement; the resolver turns the older form into it anyway.
        val cursor = resolver.query(list, columns, null, null) ?: throw IOException()
        return cursor.use {
            buildMap { while (it.moveToNext()) put(it.getString(1), DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))) }
        }
    }

    override suspend fun names() = withContext(Dispatchers.IO) { children().keys.toList() }

    override suspend fun write(name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        // Reuse a file of the same name: the provider would otherwise add "name (1)" next to it.
        val uri = children()[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
            ?: throw IOException()
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException()
        stream.use { it.write(bytes); it.flush() }
    }

    override suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        children()[name]?.let { DocumentsContract.deleteDocument(resolver, it) }
        Unit
    }
}
