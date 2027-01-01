package com.hazia.tesoriere.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class WindowIconTest {
    // SPEC:R16
    @Test
    fun `the window's icon is there at every size, with its top right corner cut`() {
        val icons = windowIcons()
        assertEquals(ICON_SIZES, icons.map { it.width })
        assertEquals(ICON_SIZES, icons.map { it.height })
        for (i in icons) {
            fun alpha(x: Int, y: Int) = i.getRGB(x, y) ushr 24
            assertEquals(listOf(0, 255, 255, 255), listOf(alpha(i.width - 1, 0), alpha(0, 0), alpha(0, i.height - 1), alpha(i.width / 2, i.height / 2)), "${i.width} px")
        }
    }
}
