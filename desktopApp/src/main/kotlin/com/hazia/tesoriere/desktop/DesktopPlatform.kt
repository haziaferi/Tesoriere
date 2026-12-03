package com.hazia.tesoriere.desktop

import com.hazia.tesoriere.receipts.FileReceiptFolder
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

/**
 * The PC, as the screens see it: the language of the user's Windows, and its app theme and
 * animation setting read once at start from the registry, read-only.
 */
class DesktopPlatform : Platform {
    override val deviceLanguage: String = Locale.getDefault().language

    /** Windows' "Choose your app mode": `AppsUseLightTheme` 0 is dark. */
    override val deviceDark = MutableStateFlow(
        regDword("""HKCU\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize""", "AppsUseLightTheme") == 0,
    )

    /** Windows' "Animation effects" off (SPEC R16 Motion). */
    override val reducedMotion: Boolean =
        regString("""HKCU\Control Panel\Desktop\WindowMetrics""", "MinAnimate") == "0"

    // The folder picker and the statement's file picker come with phase 2's Tasks 15 and 17.
    override suspend fun pickFolder(): String? = null

    override fun receiptFolder(ref: String): ReceiptFolder? = File(ref).takeIf { it.isDirectory }?.let(::FileReceiptFolder)

    /**
     * Windows' own Open dialog, on the window's thread, for a Sci-Fin backup (SPEC R19): a .json file,
     * read whole, or marked too large unread. Its title is Windows' own, so it carries no word of the app's.
     */
    override suspend fun openFile(kind: FileKind): OpenedFile? {
        if (kind != FileKind.SCIFIN_BACKUP) return null
        val picked = withContext(Dispatchers.Swing) {
            val dialog = FileDialog(null as Frame?, "", FileDialog.LOAD)
            dialog.file = "*.json"
            dialog.setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
            dialog.isVisible = true
            dialog.files.firstOrNull().also { dialog.dispose() }
        } ?: return null
        return withContext(Dispatchers.IO) { openedFile(picked) }
    }

    private fun query(key: String, value: String): String? = regQuery(key, value)

    private fun regDword(key: String, value: String): Int? =
        query(key, value)?.let { Regex("""$value\s+REG_DWORD\s+0x([0-9a-fA-F]+)""").find(it) }?.groupValues?.get(1)?.toIntOrNull(16)

    private fun regString(key: String, value: String): String? =
        query(key, value)?.let { Regex("""$value\s+REG_SZ\s+(\S*)""").find(it) }?.groupValues?.get(1)
}

/**
 * [file] read whole; over [MAX_OPENED_BYTES] it is marked too large and left unread (PR D review);
 * null when it cannot be read.
 */
internal fun openedFile(file: File): OpenedFile? = runCatching {
    if (file.length() > MAX_OPENED_BYTES) OpenedFile(file.name, ByteArray(0), tooLarge = true)
    else file.inputStream().use { input ->
        // read no more than the cap, should the file have grown since its length was read
        val bytes = input.readNBytes((MAX_OPENED_BYTES + 1).toInt())
        if (bytes.size > MAX_OPENED_BYTES) OpenedFile(file.name, ByteArray(0), tooLarge = true) else OpenedFile(file.name, bytes)
    }
}.getOrNull()
