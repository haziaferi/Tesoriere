package com.hazia.tesoriere.ui.state

/**
 * A file the user opened, as text (SPEC R19, R26): UTF-8 less a leading byte-order mark, or, when
 * the bytes are not valid UTF-8, Windows-1252, as a bank's or an old editor's export may be.
 */
fun decodeText(bytes: ByteArray): String {
    val body = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) bytes.copyOfRange(3, bytes.size) else bytes
    return try {
        body.decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        buildString(body.size) { body.forEach { append(windows1252(it.toInt() and 0xFF)) } }
    }
}

/** Windows-1252's 0x80 to 0x9F; its five unassigned bytes keep their own code point, as the WHATWG decoder reads them. */
private val CP1252_80 = charArrayOf(
    '€', '\u0081', '‚', 'ƒ', '„', '…', '†', '‡', 'ˆ', '‰', 'Š', '‹', 'Œ', '\u008D', 'Ž', '\u008F',
    '\u0090', '‘', '’', '“', '”', '•', '–', '—', '˜', '™', 'š', '›', 'œ', '\u009D', 'ž', 'Ÿ',
)

/** Byte [b] of Windows-1252: Latin-1 but for 0x80 to 0x9F. */
private fun windows1252(b: Int): Char = if (b in 0x80..0x9F) CP1252_80[b - 0x80] else b.toChar()
