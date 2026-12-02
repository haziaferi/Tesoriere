package com.hazia.tesoriere.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/** The palette in force; screens read colours from here only (SPEC R149). */
val LocalPalette: ProvidableCompositionLocal<Palette> = staticCompositionLocalOf { Palettes.of(false, Accent.STEEL) }

/** R149's palette for [dark] and [accent] around [content]. */
@Composable
fun TesoriereTheme(dark: Boolean, accent: Accent, content: @Composable () -> Unit) {
    val p = Palettes.of(dark, accent)
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalTextSelectionColors provides TextSelectionColors(handleColor = p.ink, backgroundColor = p.selected),
        LocalIndication provides FocusRingIndication(p.accent),
        content = content,
    )
}
