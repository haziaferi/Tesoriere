package com.hazia.tesoriere.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class TextScaleTest {
    private fun reg(value: String) =
        "\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\Accessibility\r\n    TextScaleFactor    REG_DWORD    $value\r\n\r\n"

    // SPEC:R16
    @Test
    fun `Windows text size 100 reads as 1, 200 as 2, 225 is held at 2, and none as 1`() {
        assertEquals(1.0f, parseTextScale(reg("0x64")))
        assertEquals(2.0f, parseTextScale(reg("0xc8")))
        assertEquals(2.0f, parseTextScale(reg("0xe1")))
        assertEquals(1.0f, parseTextScale("ERROR: The system was unable to find the specified registry key or value.\r\n"))
    }

    // SPEC:R16
    @Test
    fun `a text size between reads as its share`() {
        assertEquals(1.5f, parseTextScale(reg("0x96")))
        assertEquals(1.0f, parseTextScale(reg("0x32")), "below 100 is not a Windows text size: read as 100")
    }
}
