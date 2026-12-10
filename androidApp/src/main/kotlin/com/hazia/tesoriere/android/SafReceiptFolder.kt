package com.hazia.tesoriere.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.hazia.tesoriere.receipts.ReceiptFileFormat
import com.hazia.tesoriere.receipts.ReceiptFolder
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * The receipt folder on Android (SPEC R27, R28): the document tree the user picked in the system's
 * folder picker, read through [DocumentsContract] with the persisted read permission taken then.
 * It lists the tree's own children whose names end `.json`, never a sub-folder, and reads them;
 * it opens nothing for writing.
 */
class SafReceiptFolder(private val context: Context, private val tree: Uri) : ReceiptFolder {
    /** The document id of each name the last listing found. */
    @Volatile private var ids: Map<String, String> = emptyMap()

    /**
     * The `.json` files directly in the tree, by name. A tree that cannot be listed, gone or no
     * longer allowed, throws: the scan then reads the folder as not reachable (SPEC R30).
     */
    override fun names(): List<String> {
        val found = list()
        ids = found
        return found.keys.sorted()
    }

    private fun list(): Map<String, String> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val cursor = context.contentResolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE), null, null, null)
            ?: throw IOException("the receipt folder cannot be listed")
        val out = LinkedHashMap<String, String>()
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (c.getString(2) == Document.MIME_TYPE_DIR || !name.endsWith(".json")) continue
                // two files of one name (a provider may allow it): the first is the one read
                out.putIfAbsent(name, id)
            }
        }
        return out
    }

    /** The bytes of file [name] of this folder; null when it is not one, is over the parser's cap, or cannot be read (SPEC R117). */
    override fun read(name: String): ByteArray? = try {
        val id = ids[name] ?: list()[name]
        if (id == null) null else readDocument(DocumentsContract.buildDocumentUriUsingTree(tree, id))
    } catch (_: Exception) {
        null
    }

    private fun readDocument(doc: Uri): ByteArray? {
        val resolver = context.contentResolver
        val size = resolver.query(doc, arrayOf(Document.COLUMN_SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
        if ((size ?: 0L) > ReceiptFileFormat.MAX_BYTES) return null
        return resolver.openInputStream(doc)?.use { input ->
            // never more than the cap and one byte, whatever the size said
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (out.size() <= ReceiptFileFormat.MAX_BYTES) {
                val n = input.read(buffer, 0, minOf(buffer.size, ReceiptFileFormat.MAX_BYTES + 1 - out.size()))
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            if (out.size() > ReceiptFileFormat.MAX_BYTES) null else out.toByteArray()
        }
    }
}
