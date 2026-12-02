package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.Palettes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CategoryBarTest {
    // SPEC:R10 SPEC:R16
    @Test
    fun `Household 96_10 of 80_00 fills the bar and hatches past the plan`() =
        assertEquals(BarGeometry(1f, 8000f / 9610), barGeometry(9610, 8000))

    // SPEC:R16
    @Test
    fun `Groceries 212_40 of 300_00 fills 0_708 and hatches nothing`() =
        assertEquals(BarGeometry(21240f / 30000, null), barGeometry(21240, 30000))

    // SPEC:R16
    @Test
    fun `a plan of 0 draws only the track, and a refund leaves the bar empty`() {
        assertEquals(BarGeometry(0f, null), barGeometry(1200, 0))
        assertEquals(BarGeometry(0f, null), barGeometry(-500, 3000))
        assertEquals(BarGeometry(1f, null), barGeometry(3000, 3000))
    }

    // SPEC:R10 SPEC:R149
    @Test
    fun `over and under plan draw in the one bar colour, in both themes`() {
        for (dark in listOf(false, true)) phoneTest {
            show(dark = dark) {
                Column {
                    CategoryBar(9610, 8000, Modifier.width(200.dp).testTag("over"))
                    CategoryBar(21240, 30000, Modifier.width(200.dp).testTag("under"))
                }
            }
            val bar = Palettes.of(dark, Accent.STEEL).bar
            val over = onNodeWithTag("over").captureToImage().toPixelMap()
            val under = onNodeWithTag("under").captureToImage().toPixelMap()
            assertEquals(bar, over[20, over.height - 4], "over, solid part, dark=$dark")
            assertEquals(bar, under[20, under.height - 4], "under, dark=$dark")
            val track = Palettes.of(dark, Accent.STEEL).track
            assertEquals(track, under[190, under.height - 4], "under, past the spent, dark=$dark")
            // past the plan (8000 of 9610 is 166 of 200 dp): the hatch, every pixel the bar, the
            // track, or an edge between the two, and some of each
            val y = over.height - 4
            val hatch = (172 until 200).map { over[it, y] }
            fun between(c: androidx.compose.ui.graphics.Color) = listOf(c.red to (bar.red to track.red), c.green to (bar.green to track.green), c.blue to (bar.blue to track.blue))
                .all { (v, ends) -> v in minOf(ends.first, ends.second) - 0.01f..maxOf(ends.first, ends.second) + 0.01f }
            assertTrue(hatch.all(::between), "hatch has a colour that is neither bar nor track, dark=$dark: $hatch")
            assertTrue(bar in hatch && track in hatch, "hatch is not striped, dark=$dark")
        }
    }
}
