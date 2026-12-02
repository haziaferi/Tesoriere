package com.hazia.tesoriere.ui.screens.reports

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.Palettes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReportsScreenTest {
    private val d = MockupData.profile.let { it.copy(settings = it.settings.copy(incomeEnabled = true)) }
    private val state = reportsState(d, "2026-12", MockupData.today, emptyMap())
    private val on = ReportsActions({}, PlaceNav.NONE)

    // SPEC:R16
    @Test
    fun `Reports keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(Place.REPORTS), texts = { lang ->
            if (lang == Lang.EN) listOf("Coverage", "52 days", "Spending in December", "€440.00", "Groceries", "Change month")
            else listOf("Copertura", "52 giorni", "Spese di dicembre", "440,00 €", "Cambia mese")
        }) { phone, lang -> ReportsScreen(state, MockupData.today, phone, lang, on) }

    // SPEC:R10 SPEC:R149
    @Test
    fun `every chart bar is the bar colour`() {
        for (dark in listOf(false, true)) for (accent in Accent.entries) pcTest {
            show(dark = dark, accent = accent) { ReportsScreen(state, MockupData.today, false, Lang.EN, on) }
            val img = onRoot().captureToImage().toPixelMap()
            val bar = Palettes.of(dark, accent).bar
            assertTrue(state.spending.size >= 5)
            state.spending.indices.forEach { i ->
                val r = boundsOf("spend-bar-$i") ?: error("no bar $i")
                assertEquals(bar, img[r.left.value.toInt() + 1, ((r.top.value + r.bottom.value) / 2).toInt()], "bar $i, dark $dark, $accent")
            }
        }
    }
}
