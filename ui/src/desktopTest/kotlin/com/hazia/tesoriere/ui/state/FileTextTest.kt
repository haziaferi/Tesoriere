package com.hazia.tesoriere.ui.state

import kotlin.test.Test
import kotlin.test.assertEquals

class FileTextTest {
    // SPEC:R19 SPEC:R26
    @Test
    fun `a BOM is dropped and a Windows-1252 file reads CAFFÈ`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals("{\"app\": \"sci-fin\"}", decodeText(bom + "{\"app\": \"sci-fin\"}".encodeToByteArray()))
        assertEquals("CAFFÈ 2,50 €", decodeText("CAFFÈ 2,50 €".encodeToByteArray()), "UTF-8 reads as it is")
        // È is 0xC8 and € 0x80 in Windows-1252: no valid UTF-8 sequence
        val cp1252 = "CAFF".encodeToByteArray() + byteArrayOf(0xC8.toByte()) + " 2,50 ".encodeToByteArray() + byteArrayOf(0x80.toByte())
        assertEquals("CAFFÈ 2,50 €", decodeText(cp1252))
        assertEquals("", decodeText(ByteArray(0)))
    }
}
