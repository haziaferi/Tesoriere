package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.LocalIndication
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
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/** Text in [style], coloured [color] (the ink by default). */
@Composable
fun Txt(text: String, style: TextStyle = TesoriereType.body, color: Color = LocalPalette.current.ink, modifier: Modifier = Modifier, align: TextAlign? = null) =
    BasicText(text, modifier, style.copy(color = color, textAlign = align ?: style.textAlign))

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
        // clickable before the clip, so the focus ring is drawn outside the cut shape
        modifier.then(LocalPrimaryWidth.current).heightIn(min = Dims.primaryHeight)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(look).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, TesoriereType.body.copy(fontWeight = if (enabled) FontWeight.Bold else FontWeight.SemiBold, lineHeight = TesoriereType.small.lineHeight),
            if (enabled) p.onAccent else p.ink, align = TextAlign.Center)
    }
}

/** An outlined button, 48 dp high (SPEC R16). */
@Composable
fun SecondaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = SecondaryButton(label, true, modifier, onClick)

/**
 * [SecondaryButton], doing nothing while [enabled] is false: its edge dashed and its label
 * secondary (mockup.css `.secondary.off`).
 */
@Composable
fun SecondaryButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val shape = TesoriereShapes.control
    val edge = if (enabled) Modifier.border(1.dp, p.edge, shape) else Modifier.drawBehind {
        drawRoundRect(p.edge, cornerRadius = CornerRadius(6.dp.toPx()),
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
    }
    Box(
        modifier.heightIn(min = Dims.control).clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(edge).clip(shape).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, TesoriereType.strong, if (enabled) p.ink else p.secondary) }
}

/** A text button, underlined, at least 40 dp both ways (SPEC R16 Tap targets). */
@Composable
fun QuietButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = QuietButton(label, true, modifier, onClick)

/** [QuietButton], doing nothing while [enabled] is false. */
@Composable
fun QuietButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.sizeIn(minWidth = Dims.minTarget, minHeight = Dims.minTarget)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, TesoriereType.strong.copy(textDecoration = TextDecoration.Underline), align = TextAlign.Center) }
}
