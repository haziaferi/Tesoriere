package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.ui.theme.LocalPalette

/**
 * Where a spent-against-plan bar is filled: up to [filled] (0–1 of the track), hatched from
 * [hatchedFrom] on when spent is past the plan, which is then [hatchedFrom] of the bar.
 */
data class BarGeometry(val filled: Float, val hatchedFrom: Float?)

/** SPEC R16 Spent against plan: one bar, the part past the plan hatched in the same colour (R10). */
fun barGeometry(spent: Money, plan: Money): BarGeometry = when {
    plan <= 0 || spent <= 0 -> BarGeometry(0f, null)
    spent <= plan -> BarGeometry(spent.toFloat() / plan, null)
    else -> BarGeometry(1f, plan.toFloat() / spent)
}

/**
 * The 8 dp bar on its track, in the one bar colour whether over or under the plan (SPEC R10,
 * R149): past the plan the bar runs the full track, solid up to the plan and hatched beyond it.
 */
@Composable
fun CategoryBar(spent: Money, plan: Money, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val g = barGeometry(spent, plan)
    Canvas(modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp)) {
        drawRect(p.track)
        val solid = size.width * (g.hatchedFrom ?: g.filled)
        drawRect(p.bar, size = Size(solid, size.height))
        if (g.hatchedFrom != null) {
            // stripes at 135°, 3 dp of bar in every 6 dp, as the mockups' repeating gradient
            val period = 6.dp.toPx() * 1.4142f
            val stroke = 3.dp.toPx() * 1.4142f
            clipRect(left = solid) {
                var x = solid - size.height
                while (x < size.width + size.height) {
                    drawLine(p.bar, Offset(x, size.height), Offset(x + size.height, 0f), stroke / 1.4142f)
                    x += period
                }
            }
        }
    }
}
