package com.hazia.tesoriere.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

/** WCAG 2 contrast ratio of two opaque colours. */
fun contrast(a: Color, b: Color): Double {
    fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    fun luminance(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
    return (hi + 0.05) / (lo + 0.05)
}

class ContrastTest {
    private val all = listOf(false, true).flatMap { d -> Accent.entries.map { a -> "dark=$d $a" to Palettes.of(d, a) } }

    private fun check(floor: Double, pairs: (Palette) -> List<Pair<String, Pair<Color, Color>>>) {
        val fails = all.flatMap { (name, p) ->
            pairs(p).filter { (_, c) -> contrast(c.first, c.second) < floor }
                .map { (what, c) -> "$name $what %.2f".format(contrast(c.first, c.second)) }
        }
        assertTrue(fails.isEmpty(), fails.joinToString("\n"))
    }

    // SPEC:R149 SPEC:R16
    @Test
    fun `every text pair clears 7 to 1 in both themes and both accents`() = check(7.0) { p ->
        listOf(p.page, p.surface, p.selected).flatMap { g ->
            listOf("ink" to (p.ink to g), "secondary" to (p.secondary to g))
        } + listOf(
            "label on accent" to (p.onAccent to p.accent),
            "label on pressed" to (p.onAccent to p.pressed),
            "accent on page" to (p.accent to p.page),
        )
    }

    // SPEC:R149
    @Test
    fun `bar, track and edge pairs clear 3 to 1`() = check(3.0) { p ->
        listOf("bar on track" to (p.bar to p.track), "edge on page" to (p.edge to p.page), "edge on surface" to (p.edge to p.surface))
    }
}
