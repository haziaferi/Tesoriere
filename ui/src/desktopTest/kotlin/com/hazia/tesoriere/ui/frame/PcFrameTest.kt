package com.hazia.tesoriere.ui.frame

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.PC_H
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.Palettes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PcFrameTest {
    // SPEC:R16
    @Test
    fun `the PC header is 96 dp and the rail 104, with Settings in the rail's corner`() = pcTest {
        show {
            PcFrame("This month", "December 2026", { PrimaryAction("Add payment", true) {} }, Place.THIS_MONTH, {}, {}) {
                BasicText("columns")
            }
        }
        val p = pinned()
        val h = assertNotNull(p.header)
        assertEquals(96.dp, h.bottom - h.top)
        assertEquals(0.dp, h.top)
        val r = assertNotNull(p.rail)
        assertEquals(104.dp, r.right - r.left)
        assertEquals(r.right, h.left)
        val settings = assertNotNull(boundsOf("place-settings"))
        assertTrue(settings.bottom >= (PC_H - 16).dp - 0.5.dp, "Settings at ${settings.bottom}")
    }

    // SPEC:R16 SPEC:R149
    @Test
    fun `the selected place is marked selected and carries the accent`() = pcTest {
        show(accent = Accent.MAUVE) { PcFrame("Ledger", null, {}, Place.LEDGER, {}, {}) {} }
        onNodeWithTag("place-LEDGER").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        onNodeWithTag("place-PLAN").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        val b = boundsOf("place-LEDGER")!!
        val px = onRoot().captureToImage().toPixelMap()
        val y = ((b.top + b.bottom) / 2).value.toInt()
        assertEquals(Palettes.of(false, Accent.MAUVE).accent, px[b.left.value.toInt() + 1, y])
        // the 8 dp cut: a point 2 dp inside the top-right corner shows the page, one 2 dp below the cut the selected colour
        val pal = Palettes.of(false, Accent.MAUVE)
        assertEquals(pal.page, px[b.right.value.toInt() - 3, b.top.value.toInt() + 2])
        assertEquals(pal.selected, px[b.right.value.toInt() - 3, b.top.value.toInt() + 12])
    }
}
