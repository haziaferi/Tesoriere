package com.hazia.tesoriere.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Tesoriere's indication for every clickable, selectable and toggleable control (SPEC R149, R14):
 * a 3 dp ring of the accent drawn 2 dp outside a control while it has keyboard focus, as the
 * mockups' `outline: 3px solid var(--accent); outline-offset: 2px`, and no framework overlay on
 * press or hover, which no mockup shows. A control's own pressed look (the primary action's
 * pressed colour) is drawn by the control.
 */
class FocusRingIndication(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = RingNode(interactionSource, color)
    override fun equals(other: Any?) = other is FocusRingIndication && other.color == color
    override fun hashCode() = color.hashCode()
}

private class RingNode(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            val open = mutableSetOf<FocusInteraction.Focus>()
            source.interactions.collect { i ->
                when (i) {
                    is FocusInteraction.Focus -> open += i
                    is FocusInteraction.Unfocus -> open -= i.focus
                }
                val now = open.isNotEmpty()
                if (now != focused) { focused = now; invalidateDraw() }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (focused) {
            val w = 3.dp.toPx()
            val o = 2.dp.toPx() + w / 2
            drawRect(color, Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), style = Stroke(w))
        }
    }
}
