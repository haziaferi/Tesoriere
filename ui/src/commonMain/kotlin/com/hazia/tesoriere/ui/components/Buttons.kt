package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/** Text in [style], coloured [color] (the ink by default). */
@Composable
fun Txt(text: String, style: TextStyle = TesoriereType.body, color: Color = LocalPalette.current.ink, modifier: Modifier = Modifier, align: TextAlign? = null) =
    BasicText(text, modifier, style.copy(color = color, textAlign = align ?: style.textAlign))

/** The focus ring: 3 dp of the accent around a focused control (SPEC R149). */
@Composable
internal fun Modifier.focusRing(source: MutableInteractionSource, shape: Shape): Modifier {
    val focused by source.collectIsFocusedAsState()
    return if (focused) border(3.dp, LocalPalette.current.accent, shape) else this
}

/**
 * How wide the primary action stands where it is placed: the full width in the phone's bottom
 * spot and in a dialog, at least 344 dp in the PC header, as the mockups (SPEC R16).
 */
val LocalPrimaryWidth: ProvidableCompositionLocal<Modifier> = staticCompositionLocalOf { Modifier.fillMaxWidth() }

/**
 * The screen's one primary action (SPEC R16, R149): filled with the accent, the cut corner, 56 dp
 * high, its label naming the amount where the mockups do. While [enabled] is false it is an
 * outline of dashed edge with the label in ink, and does nothing.
 */
@Composable
fun PrimaryAction(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = TesoriereShapes.cutControl
    val look = if (enabled) {
        Modifier.clip(shape).background(if (pressed) p.pressed else p.accent)
    } else {
        Modifier.drawBehind {
            drawRoundRect(p.edge, cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
        }
    }
    Box(
        modifier.then(LocalPrimaryWidth.current).heightIn(min = 56.dp).focusRing(source, shape).then(look)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, TesoriereType.body.copy(fontWeight = if (enabled) FontWeight.Bold else FontWeight.SemiBold, lineHeight = TesoriereType.small.lineHeight),
            if (enabled) p.onAccent else p.ink, align = TextAlign.Center)
    }
}

/** An outlined button, 48 dp high (SPEC R16). */
@Composable
fun SecondaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val shape = TesoriereShapes.control
    Box(
        modifier.heightIn(min = 48.dp).focusRing(source, shape).border(1.dp, p.edge, shape).clip(shape)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, TesoriereType.strong) }
}

/** A text button, underlined, at least 40 dp both ways (SPEC R16 Tap targets). */
@Composable
fun QuietButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = TesoriereShapes.control
    Box(
        modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp).focusRing(source, shape)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, TesoriereType.strong.copy(textDecoration = TextDecoration.Underline), align = TextAlign.Center) }
}
