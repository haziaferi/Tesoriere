package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * A field that opens a picker: [value] on the surface with an ink underline and a caret, 48 dp
 * high (SPEC R16). Its label, where the mockups show one, sits above it as small text. While
 * [enabled] is false it opens nothing.
 */
@Composable
fun Field(value: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val shape = TesoriereShapes.field
    Row(
        modifier.fillMaxWidth().heightIn(min = Dims.control).clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .fieldName(value).clip(shape).background(p.surface)
            .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(value, modifier = Modifier.weight(1f))
        Txt("▾", color = p.secondary)
    }
}

/** A segmented choice, such as the accent (SPEC R16, R149): the chosen one on the selected colour with an ink underline. [wide] shares the whole width between them. */
@Composable
fun Seg(options: List<String>, selected: Int, modifier: Modifier = Modifier, tags: List<String> = emptyList(), wide: Boolean = false, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    val shape = TesoriereShapes.control
    // the row is not clipped, or it would cut a focused option's ring; each option is clipped to
    // its own share of the corners instead
    Row(modifier.border(1.dp, p.edge, shape).selectableGroup()) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val r = 6.dp
            val own = RoundedCornerShape(
                topStart = if (i == 0) r else 0.dp, bottomStart = if (i == 0) r else 0.dp,
                topEnd = if (i == options.lastIndex) r else 0.dp, bottomEnd = if (i == options.lastIndex) r else 0.dp,
            )
            Box(
                (if (wide) Modifier.weight(1f) else Modifier).sizeIn(minWidth = 72.dp, minHeight = Dims.minTarget)
                    .then(tags.getOrNull(i)?.let { Modifier.testTag(it) } ?: Modifier)
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }
                    .clip(own)
                    .then(if (on) Modifier.background(p.selected).drawBehind {
                        val h = 3.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - h), size.copy(height = h))
                    } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(label, TesoriereType.small.copy(fontWeight = TesoriereType.strong.fontWeight), p.ink, align = TextAlign.Center) }
        }
    }
}

/**
 * A row's tick, 48 dp with a 24 dp box (SPEC R16 Statement import): ticked, an ink box with a
 * check in the page colour; [duplicate], a dashed box for a row recorded already. Off while [enabled] is false.
 */
@Composable
fun Tick(checked: Boolean, modifier: Modifier = Modifier, duplicate: Boolean = false, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Box(modifier.size(Dims.control).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(24.dp).drawBehind {
                val r = CornerRadius(4.dp.toPx())
                if (checked) {
                    drawRoundRect(p.ink, cornerRadius = r)
                    val check = Path().apply {
                        moveTo(size.width * 0.25f, size.height * 0.52f)
                        lineTo(size.width * 0.43f, size.height * 0.70f)
                        lineTo(size.width * 0.76f, size.height * 0.32f)
                    }
                    drawPath(check, p.page, style = Stroke(3.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
                } else {
                    val s = 2.dp.toPx()
                    drawRoundRect(
                        p.edge, Offset(s / 2, s / 2), size.copy(size.width - s, size.height - s), r,
                        Stroke(s, pathEffect = if (duplicate) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null),
                    )
                }
            },
        )
    }
}
