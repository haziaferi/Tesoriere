package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.boundsOfText
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.Palettes
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FocusRingTest {
    private fun ringOn(label: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        for (dark in listOf(false, true)) phoneTest {
            show(dark = dark, accent = Accent.MAUVE) {
                Column(Modifier.fillMaxSize().background(LocalPalette.current.page).padding(24.dp)) { content() }
            }
            val p = Palettes.of(dark, Accent.MAUVE)
            val b = boundsOfText(label)
            val y = ((b.top + b.bottom) / 2).value.toInt()
            val x = b.right.value.toInt() + 3   // 2 dp out, in the middle of the 3 dp ring
            assertEquals(p.page, onRoot().captureToImage().toPixelMap()[x, y], "$label before focus, dark=$dark")
            onNodeWithText(label).requestFocus()
            waitForIdle()
            assertEquals(p.accent, onRoot().captureToImage().toPixelMap()[x, y], "$label focused, dark=$dark")
        }
    }

    // SPEC:R149
    @Test
    fun `a focused primary action has the accent ring outside its cut shape`() = ringOn("Add payment") {
        PrimaryAction("Add payment", true) {}
    }

    // SPEC:R149
    @Test
    fun `a focused option of a segmented choice has the ring, not cut by the choice's corners`() = ringOn("Mauve") {
        Seg(listOf("Steel", "Mauve"), 0) {}
    }

    // SPEC:R149 SPEC:R14
    @Test
    fun `a focused row has the same ring, not a framework overlay`() = ringOn("Theme") {
        SettingRow("Theme", "As the device") {}
    }
}
