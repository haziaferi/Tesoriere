package com.hazia.tesoriere.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A rectangle with its top-right corner cut at 45° by [cut], and its other three corners rounded
 * by [radius]: Tesoriere's chamfer (SPEC R16 Look).
 */
class ChamferShape(private val cut: Dp, private val radius: Dp = 0.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height))
        val r = with(density) { radius.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2)
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(r, 0f)
            lineTo(w - c, 0f)
            lineTo(w, c)
            lineTo(w, h - r)
            if (r > 0f) quadraticTo(w, h, w - r, h) else lineTo(w, h)
            lineTo(r, h)
            if (r > 0f) quadraticTo(0f, h, 0f, h - r) else lineTo(0f, h)
            lineTo(0f, r)
            if (r > 0f) quadraticTo(0f, 0f, r, 0f) else lineTo(0f, 0f)
            close()
        }
        return Outline.Generic(p)
    }
}

/** SPEC R16 Look: 6 dp corners on controls; a cut on the top-right corner of the money surfaces. */
object TesoriereShapes {
    val control = RoundedCornerShape(6.dp)
    /** The field: rounded on top only, over its ink underline. */
    val field = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
    /** The money surfaces (Savings, the receipt, the payment). */
    val cut = ChamferShape(12.dp)
    /** The primary action: a control's 6 dp corners with the 12 dp cut. */
    val cutControl = ChamferShape(12.dp, 6.dp)
    /** The selected place in the bottom bar and the side rail. */
    val cutSmall = ChamferShape(8.dp)
    /** The large placeholder monogram on first run (SPEC R16 App icon); the rail's 40 dp one takes [cutSmall], as the mockups. */
    val mark = ChamferShape(16.dp)
}
