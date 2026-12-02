package com.hazia.tesoriere.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaletteTest {
    private fun rgb(hex: Long) = Color(0xFF000000 or hex)

    /** R149's table, row by row, in the order Palette names its roles. */
    private fun expected(dark: Boolean, accent: Accent): Palette = if (!dark) Palette(
        page = rgb(0xeef2f6), surface = rgb(0xfafcfd), ink = rgb(0x10182a), secondary = rgb(0x3a4658),
        edge = rgb(0x7a8696), rule = rgb(0xcfd3d9), bar = rgb(0x576f8b), track = rgb(0xdadee4),
        accent = if (accent == Accent.STEEL) rgb(0x21518f) else rgb(0x704260),
        onAccent = rgb(0xeef2f6), selected = rgb(0xdee3e8),
        pressed = if (accent == Accent.STEEL) rgb(0x1c457a) else rgb(0x5f3852),
        scrim = rgb(0x10182a).copy(alpha = 0.32f),
    ) else Palette(
        page = rgb(0x0f141b), surface = rgb(0x171d26), ink = rgb(0xd8dee7), secondary = rgb(0xb9c3d1),
        edge = rgb(0x74808f), rule = rgb(0x2b3038), bar = rgb(0x6886a9), track = rgb(0x21262d),
        accent = if (accent == Accent.STEEL) rgb(0x77aaee) else rgb(0xcc98b8),
        onAccent = rgb(0x0f141b), selected = rgb(0x1d2229),
        pressed = if (accent == Accent.STEEL) rgb(0x8bb7f1) else rgb(0xd4a7c3),
        scrim = Color.Black.copy(alpha = 0.60f),
    )

    // SPEC:R149
    @Test
    fun `the light Steel palette is R149's table`() = assertEquals(expected(false, Accent.STEEL), Palettes.of(false, Accent.STEEL))

    // SPEC:R149
    @Test
    fun `the dark Steel palette is R149's table`() = assertEquals(expected(true, Accent.STEEL), Palettes.of(true, Accent.STEEL))

    // SPEC:R149
    @Test
    fun `the light Mauve palette is R149's table`() = assertEquals(expected(false, Accent.MAUVE), Palettes.of(false, Accent.MAUVE))

    // SPEC:R149
    @Test
    fun `the dark Mauve palette is R149's table`() = assertEquals(expected(true, Accent.MAUVE), Palettes.of(true, Accent.MAUVE))

    // SPEC:R149
    @Test
    fun `switching the accent changes only the accent and its pressed colour`() {
        for (dark in listOf(false, true)) {
            val steel = Palettes.of(dark, Accent.STEEL)
            val mauve = Palettes.of(dark, Accent.MAUVE)
            val differ = Palette::class.memberProperties.filter { it.get(steel) != it.get(mauve) }.map { it.name }.toSet()
            assertEquals(setOf("accent", "pressed"), differ, "dark=$dark")
        }
    }

    // SPEC:R10
    @Test
    fun `no theme has a second bar colour`() {
        val names = Palette::class.memberProperties.map { it.name.lowercase() }
        assertTrue(names.none { n -> listOf("over", "under", "positive", "negative", "warning", "good", "bad").any { it in n } }, names.toString())
        assertEquals(1, names.count { it == "bar" })
    }
}
