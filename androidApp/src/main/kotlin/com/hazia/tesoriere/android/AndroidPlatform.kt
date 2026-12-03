package com.hazia.tesoriere.android

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.PickerBridge
import com.hazia.tesoriere.ui.state.Platform
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The phone, as the screens see it. The language is read each time it is asked for, so a change in
 * the system settings is followed on the next screen; the theme is set by the Activity, which the
 * system recreates when it changes.
 */
class AndroidPlatform(private val context: Context) : Platform {
    override val deviceLanguage: String
        get() = context.resources.configuration.locales[0]?.language ?: "en"

    override val deviceDark = MutableStateFlow(isNight(context.resources.configuration))

    /** Animations switched off in the system settings (SPEC R16 Motion). */
    override val reducedMotion: Boolean
        get() = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    /**
     * The system's folder picker (ACTION_OPEN_DOCUMENT_TREE), opened by the Activity in front and
     * awaited here, as [documents] is, so a pick survives the Activity recreated.
     */
    val trees = PickerBridge<Uri?, Uri>()

    /**
     * The receipt folder picked as a document tree (SPEC R28), with a persisted read permission taken
     * on it so it is read again after a restart; the reference stored is the tree's URI. A tree whose
     * permission cannot be kept counts as none picked.
     */
    override suspend fun pickFolder(): String? {
        val tree = trees.pick(null) ?: return null
        return try {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            tree.toString()
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * The document tree [ref] names, while the app still holds its read permission and the tree is
     * there; otherwise null, which This month shows as the folder gone (SPEC R30).
     */
    override fun receiptFolder(ref: String): ReceiptFolder? = try {
        val tree = Uri.parse(ref)
        val allowed = context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val there = allowed && context.contentResolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() } == true
        if (there) SafReceiptFolder(context, tree) else null
    } catch (_: Exception) {
        null
    }

    /**
     * The tree's document id after its volume (owner's standing defaults, 2026-12-03):
     * `primary:Documents/Chatelaine` reads `Documents/Chatelaine`; a folder on another volume keeps
     * that volume's label in front, as the system names it (`SD card/Receipts`), or its id when the
     * volume is not mounted.
     */
    override fun folderName(ref: String): String {
        val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(ref)) }.getOrNull() ?: return ref
        val volume = id.substringBefore(':', "")
        val path = id.substringAfter(':')
        if (volume == "primary" && path.isNotEmpty()) return path
        if (volume.isEmpty()) return id
        val storage = context.getSystemService(StorageManager::class.java)
        val label = runCatching {
            val v = if (volume == "primary") storage?.primaryStorageVolume else storage?.storageVolumes?.firstOrNull { it.uuid.equals(volume, ignoreCase = true) }
            v?.getDescription(context)
        }.getOrNull() ?: volume
        return if (path.isEmpty()) label else "$label/$path"
    }

    /**
     * The system's document picker (ACTION_OPEN_DOCUMENT), opened by the Activity in front, its result
     * awaited here, above the Activity, so a pick survives the Activity recreated (PR D review, M1).
     */
    val documents = PickerBridge<Array<String>, Uri>()

    /**
     * A Sci-Fin backup (SPEC R19) picked through the system's document picker and read whole. Any
     * file is offered: what is no backup the import refuses itself.
     */
    override suspend fun openFile(kind: FileKind): OpenedFile? {
        if (kind != FileKind.SCIFIN_BACKUP) return null
        val uri = documents.pick(arrayOf("*/*")) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                var size: Long? = null
                val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    if (!c.isNull(1)) size = c.getLong(1)
                    c.getString(0)
                } ?: uri.lastPathSegment.orEmpty()
                // over the cap the file is refused unread (PR D review)
                if ((size ?: 0L) > MAX_OPENED_BYTES) return@runCatching OpenedFile(name, ByteArray(0), tooLarge = true)
                val bytes = resolver.openInputStream(uri)?.use(::readCapped) ?: return@runCatching null
                if (bytes.size > MAX_OPENED_BYTES) OpenedFile(name, ByteArray(0), tooLarge = true) else OpenedFile(name, bytes)
            }.getOrNull()
        }
    }

    /** At most [MAX_OPENED_BYTES] and one byte of [input]: one more tells the file is over the cap, whatever its size said. */
    private fun readCapped(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() <= MAX_OPENED_BYTES) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), MAX_OPENED_BYTES + 1 - out.size()).toInt())
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        fun isNight(c: Configuration) = (c.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
