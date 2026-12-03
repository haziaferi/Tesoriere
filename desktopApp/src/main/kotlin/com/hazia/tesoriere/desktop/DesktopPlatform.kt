package com.hazia.tesoriere.desktop

import com.hazia.tesoriere.receipts.FileReceiptFolder
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Platform
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import java.awt.Component
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.UIManager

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

    /** The app's language in force, for the folder chooser's words; the host points it at the model. */
    var language: () -> Lang = { Lang.EN }

    /** The app's window, which owns the folder chooser once the host has set it. */
    var owner: Component? = null

    /**
     * Java's folder chooser, folders only, in the Windows look and the app's language, owned by the
     * app's window (SPEC R16 Chatelaine receipts setup, R28): the folder picked, by its absolute path,
     * or null. The look in force before it is put back once it closes.
     */
    override suspend fun pickFolder(): String? = withContext(Dispatchers.Swing) {
        val before = UIManager.getLookAndFeel()
        try {
            runCatching { UIManager.setLookAndFeel(WINDOWS_LOOK) }.recoverCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
            val chooser = JFileChooser()
            // the chooser's words come from its own locale, read as its look is installed
            chooser.locale = if (language() == Lang.IT) Locale.ITALIAN else Locale.ENGLISH
            chooser.updateUI()
            chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            chooser.isAcceptAllFileFilterUsed = false
            if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.absolutePath else null
        } finally {
            runCatching { UIManager.setLookAndFeel(before) }
        }
    }

    override fun receiptFolder(ref: String): ReceiptFolder? = File(ref).takeIf { it.isDirectory }?.let { ListedReceiptFolder(it) }

    /** The folder's path as Windows writes it, such as D:\Sync\Chatelaine (owner, 2026-12-03). */
    override fun folderName(ref: String): String = File(ref).absolutePath

    /**
     * Windows' own Open dialog, on the window's thread, for a Sci-Fin backup (SPEC R19), a .json file,
     * or a bank statement (SPEC R26, R103), any file, as on Android: what gives no bank row the import
     * refuses itself. The file is read whole, or marked too large unread. Its title is Windows' own,
     * so it carries no word of the app's.
     */
    override suspend fun openFile(kind: FileKind): OpenedFile? {
        val picked = withContext(Dispatchers.Swing) {
            val dialog = FileDialog(null as Frame?, "", FileDialog.LOAD)
            if (kind == FileKind.SCIFIN_BACKUP) {
                dialog.file = "*.json"
                dialog.setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
            }
            dialog.isVisible = true
            dialog.files.firstOrNull().also { dialog.dispose() }
        } ?: return null
        return withContext(Dispatchers.IO) { openedFile(picked) }
    }

    private fun query(key: String, value: String): String? = regQuery(key, value)

    private companion object {
        const val WINDOWS_LOOK = "com.sun.java.swing.plaf.windows.WindowsLookAndFeel"
    }

    private fun regDword(key: String, value: String): Int? =
        query(key, value)?.let { Regex("""$value\s+REG_DWORD\s+0x([0-9a-fA-F]+)""").find(it) }?.groupValues?.get(1)?.toIntOrNull(16)

    private fun regString(key: String, value: String): String? =
        query(key, value)?.let { Regex("""$value\s+REG_SZ\s+(\S*)""").find(it) }?.groupValues?.get(1)
}

/**
 * The receipt folder at [dir], through FileReceiptFolder, but a folder that cannot be listed (no
 * longer allowed, or gone while open) throws instead of reading as empty, so This month shows the
 * folder gone, not "No receipts waiting" (SPEC R30; Task 15 review, L4).
 */
internal class ListedReceiptFolder(private val dir: File, private val list: (File) -> Array<String>? = { it.list() }) : ReceiptFolder {
    private val files = FileReceiptFolder(dir)

    override fun names(): List<String> {
        if (list(dir) == null) throw IOException("the receipt folder cannot be listed")
        return files.names()
    }

    override fun read(name: String): ByteArray? = files.read(name)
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
