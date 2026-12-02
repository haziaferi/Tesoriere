package com.hazia.tesoriere.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WCAG 2 contrast ratio of two opaque colours. */
fun contrast(a: Color, b: Color): Double {
    fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    fun luminance(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
    return (hi + 0.05) / (lo + 0.05)
}

/** CIELAB (D65) of an opaque sRGB colour. */
fun lab(c: Color): DoubleArray {
    fun lin(v: Float): Double = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
    val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
    val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
    val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
    fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
}

fun deltaE2000(a: Color, b: Color): Double = deltaE2000Lab(lab(a), lab(b))

/** CIEDE2000 colour difference (Sharma, Wu and Dalal, 2005), kL = kC = kH = 1. */
fun deltaE2000Lab(p: DoubleArray, q: DoubleArray): Double {
    val (l1, a1, b1) = Triple(p[0], p[1], p[2])
    val (l2, a2, b2) = Triple(q[0], q[1], q[2])
    val cBar = (hypot(a1, b1) + hypot(a2, b2)) / 2
    val g = 0.5 * (1 - sqrt(cBar.pow(7) / (cBar.pow(7) + 25.0.pow(7))))
    val a1p = (1 + g) * a1; val a2p = (1 + g) * a2
    val c1p = hypot(a1p, b1); val c2p = hypot(a2p, b2)
    fun hue(b: Double, a: Double) = if (b == 0.0 && a == 0.0) 0.0 else (Math.toDegrees(atan2(b, a)) + 360) % 360
    val h1p = hue(b1, a1p); val h2p = hue(b2, a2p)
    val dL = l2 - l1
    val dC = c2p - c1p
    val dhp = when {
        c1p * c2p == 0.0 -> 0.0
        abs(h2p - h1p) <= 180 -> h2p - h1p
        h2p - h1p > 180 -> h2p - h1p - 360
        else -> h2p - h1p + 360
    }
    val dH = 2 * sqrt(c1p * c2p) * sin(Math.toRadians(dhp / 2))
    val lBar = (l1 + l2) / 2
    val cBarP = (c1p + c2p) / 2
    val hBarP = when {
        c1p * c2p == 0.0 -> h1p + h2p
        abs(h1p - h2p) <= 180 -> (h1p + h2p) / 2
        h1p + h2p < 360 -> (h1p + h2p + 360) / 2
        else -> (h1p + h2p - 360) / 2
    }
    val t = 1 - 0.17 * cos(Math.toRadians(hBarP - 30)) + 0.24 * cos(Math.toRadians(2 * hBarP)) +
        0.32 * cos(Math.toRadians(3 * hBarP + 6)) - 0.20 * cos(Math.toRadians(4 * hBarP - 63))
    val dTheta = 30 * exp(-((hBarP - 275) / 25).pow(2))
    val rc = 2 * sqrt(cBarP.pow(7) / (cBarP.pow(7) + 25.0.pow(7)))
    val sl = 1 + 0.015 * (lBar - 50).pow(2) / sqrt(20 + (lBar - 50).pow(2))
    val sc = 1 + 0.045 * cBarP
    val sh = 1 + 0.015 * cBarP * t
    val rt = -sin(Math.toRadians(2 * dTheta)) * rc
    return sqrt((dL / sl).pow(2) + (dC / sc).pow(2) + (dH / sh).pow(2) + rt * (dC / sc) * (dH / sh))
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

    // SPEC:R149 SPEC:R10
    @Test
    fun `the bar stands at least 10 CIEDE2000 from either accent in both themes`() {
        for (dark in listOf(false, true)) for (a in Accent.entries) {
            val p = Palettes.of(dark, a)
            val d = deltaE2000(p.bar, p.accent)
            assertTrue(d >= 10.0, "dark=$dark $a: bar to accent %.1f".format(d))
        }
    }

    // SPEC:R149
    @Test
    fun `the distance reads the reference pairs of Sharma, Wu and Dalal`() {
        // CIEDE2000 test data (Sharma, Wu and Dalal, 2005), pairs 1, 7 and 25, given in Lab
        assertEquals(2.0425, deltaE2000Lab(doubleArrayOf(50.0, 2.6772, -79.7751), doubleArrayOf(50.0, 0.0, -82.7485)), 1e-4)
        assertEquals(2.3669, deltaE2000Lab(doubleArrayOf(50.0, 0.0, 0.0), doubleArrayOf(50.0, -1.0, 2.0)), 1e-4)
        assertEquals(1.2644, deltaE2000Lab(doubleArrayOf(60.2574, -34.0099, 36.2677), doubleArrayOf(60.4626, -34.1751, 39.4387)), 1e-4)
    }

    // SPEC:R149
    @Test
    fun `bar, track and edge pairs clear 3 to 1`() = check(3.0) { p ->
        listOf("bar on track" to (p.bar to p.track), "edge on page" to (p.edge to p.page), "edge on surface" to (p.edge to p.surface))
    }
}
