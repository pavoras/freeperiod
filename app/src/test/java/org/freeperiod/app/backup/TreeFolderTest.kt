package org.freeperiod.app.backup

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A folder provider that, like the system ones, renames a new file whose name is taken to "name (1)". */
class RenamingDocumentsProvider : DocumentsProvider() {
    private val dir by lazy { File(context!!.cacheDir, "docs").apply { deleteRecursively(); mkdirs() } }
    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)

    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf(DocumentsContract.Root.COLUMN_ROOT_ID))
    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor = MatrixCursor(columns).apply {
        addRow(arrayOf(documentId, documentId, if (documentId == ROOT) Document.MIME_TYPE_DIR else "application/octet-stream"))
    }
    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        MatrixCursor(projection ?: columns).apply {
            dir.listFiles().orEmpty().forEach { file ->
                addRow((projection ?: columns).map { if (it == Document.COLUMN_MIME_TYPE) "application/octet-stream" else file.name }.toTypedArray())
            }
        }
    override fun isChildDocument(parentDocumentId: String, documentId: String) = true
    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        var name = displayName
        var n = 0
        while (File(dir, name).exists()) name = displayName.replace(".fpbackup", " (${++n}).fpbackup")
        File(dir, name).createNewFile()
        return name
    }
    override fun deleteDocument(documentId: String) { File(dir, documentId).delete() }
    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(dir, documentId), ParcelFileDescriptor.parseMode(mode))

    companion object {
        const val AUTHORITY = "org.freeperiod.test.documents"
        const val ROOT = "root"
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TreeFolderTest {
    private lateinit var folder: TreeFolder

    @Before fun setUp() {
        Robolectric.buildContentProvider(RenamingDocumentsProvider::class.java).create(ProviderInfo().apply {
            authority = RenamingDocumentsProvider.AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        })
        val tree = DocumentsContract.buildTreeDocumentUri(RenamingDocumentsProvider.AUTHORITY, RenamingDocumentsProvider.ROOT)
        folder = TreeFolder(ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver, tree)
    }

    @Test fun writingAnExistingNameReplacesTheFileInsteadOfAddingACopy() = runBlocking {
        val name = "freeperiod-auto-2026-04-12-0900.fpbackup"
        folder.write(name, byteArrayOf(1, 2, 3))
        folder.write(name, byteArrayOf(4, 5))
        assertEquals(listOf(name), folder.names())
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "docs")
        assertArrayEquals(byteArrayOf(4, 5), File(dir, name).readBytes())
    }
}
