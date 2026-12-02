package com.hazia.tesoriere.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Chatelaine's type sizes on the system font (14, 16, 20), plus Tesoriere's large size for
 * headline figures (SPEC R16 Look). Colours are applied by the components from [Palette].
 */
object TesoriereType {
    val small = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 20.sp)
    val body = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp, lineHeight = 24.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontFamily = FontFamily.Default, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val figure = TextStyle(
        fontFamily = FontFamily.Default, fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5 / 44).em,
    )
    /** Section heads above a list: the small size, semibold, in the secondary colour. */
    val section = small.copy(fontWeight = FontWeight.SemiBold)
}
