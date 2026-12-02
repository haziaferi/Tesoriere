package com.hazia.tesoriere.desktop

import com.hazia.tesoriere.receipts.FileReceiptFolder
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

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

    // The folder and file pickers come with phase 2's Tasks 14, 15 and 17.
    override suspend fun pickFolder(): String? = null

    override fun receiptFolder(ref: String): ReceiptFolder? = File(ref).takeIf { it.isDirectory }?.let(::FileReceiptFolder)

    override suspend fun openFile(kind: FileKind): OpenedFile? = null

    private fun query(key: String, value: String): String? = runCatching {
        val p = ProcessBuilder("reg.exe", "query", key, "/v", value).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor(5, TimeUnit.SECONDS)
        out
    }.getOrNull()

    private fun regDword(key: String, value: String): Int? =
        query(key, value)?.let { Regex("""$value\s+REG_DWORD\s+0x([0-9a-fA-F]+)""").find(it) }?.groupValues?.get(1)?.toIntOrNull(16)

    private fun regString(key: String, value: String): String? =
        query(key, value)?.let { Regex("""$value\s+REG_SZ\s+(\S*)""").find(it) }?.groupValues?.get(1)
}
