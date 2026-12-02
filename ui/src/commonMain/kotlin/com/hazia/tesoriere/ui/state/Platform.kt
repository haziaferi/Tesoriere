package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.receipts.ReceiptFolder
import kotlinx.coroutines.flow.StateFlow

/** The kinds of file the user opens by hand: a bank statement (SPEC R26) or a Sci-Fin backup (SPEC R19). */
enum class FileKind { STATEMENT, SCIFIN_BACKUP }

/** A file the user picked, read whole. */
class OpenedFile(val name: String, val bytes: ByteArray)

/**
 * What the screens need from the device, given by each host: Android and Windows. Read-only but
 * for the system pickers, which the user drives.
 */
interface Platform {
    /** The device's language, such as `it` or `en-GB` (SPEC R07). */
    val deviceLanguage: String

    /** Whether the device is in its dark theme now (SPEC R16 Themes: as the device). */
    val deviceDark: StateFlow<Boolean>

    /** The device asks for no motion (SPEC R16 Motion). */
    val reducedMotion: Boolean

    /** The system's folder picker; the folder's reference, or null when none was picked (SPEC R28). */
    suspend fun pickFolder(): String?

    /** The receipt folder [ref] names, or null when it cannot be reached here (SPEC R28, R30). */
    fun receiptFolder(ref: String): ReceiptFolder?

    /** The system's file picker for [kind]; the file read whole, or null when none was picked. */
    suspend fun openFile(kind: FileKind): OpenedFile?
}
