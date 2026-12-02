package com.hazia.tesoriere.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** The accent the user picks in the settings; Steel on a fresh install (SPEC R149). Stored in the app state. */
typealias Accent = com.hazia.tesoriere.model.Accent

/** Light, dark, or as the device (SPEC R16 Themes). Stored in the app state. */
typealias ThemeChoice = com.hazia.tesoriere.model.ThemeChoice

/**
 * Every colour a screen may use (SPEC R149): cold blue-greys and one accent. There is one [bar]
 * colour, drawn whether a category is over or under its plan (SPEC R10).
 */
@Immutable
data class Palette(
    val page: Color,
    val surface: Color,
    val ink: Color,
    val secondary: Color,
    val edge: Color,
    val rule: Color,
    val bar: Color,
    val track: Color,
    /** Only the one primary action, the focus ring and the selected place (SPEC R149). */
    val accent: Color,
    val onAccent: Color,
    val selected: Color,
    val pressed: Color,
    val scrim: Color,
)

object Palettes {
    private fun rgb(hex: Long) = Color(0xFF000000 or hex)

    private val light = Palette(
        page = rgb(0xeef2f6), surface = rgb(0xfafcfd), ink = rgb(0x10182a), secondary = rgb(0x3a4658),
        edge = rgb(0x7a8696), rule = rgb(0xcfd3d9), bar = rgb(0x576f8b), track = rgb(0xdadee4),
        accent = rgb(0x21518f), onAccent = rgb(0xeef2f6), selected = rgb(0xdee3e8), pressed = rgb(0x1c457a),
        scrim = rgb(0x10182a).copy(alpha = 0.32f),
    )

    private val dark = Palette(
        page = rgb(0x0f141b), surface = rgb(0x171d26), ink = rgb(0xd8dee7), secondary = rgb(0xb9c3d1),
        edge = rgb(0x74808f), rule = rgb(0x2b3038), bar = rgb(0x6886a9), track = rgb(0x21262d),
        accent = rgb(0x77aaee), onAccent = rgb(0x0f141b), selected = rgb(0x1d2229), pressed = rgb(0x8bb7f1),
        scrim = Color.Black.copy(alpha = 0.60f),
    )

    /** R149's palette for [dark] or light, with [accent]; the accent changes nothing else. */
    fun of(dark: Boolean, accent: Accent): Palette {
        val base = if (dark) this.dark else light
        return when (accent) {
            Accent.STEEL -> base
            Accent.MAUVE -> base.copy(
                accent = if (dark) rgb(0xcc98b8) else rgb(0x704260),
                pressed = if (dark) rgb(0xd4a7c3) else rgb(0x5f3852),
            )
        }
    }
}
