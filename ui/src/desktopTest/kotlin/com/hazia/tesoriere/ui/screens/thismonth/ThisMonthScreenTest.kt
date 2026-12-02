package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.hazia.tesoriere.ui.boundsOfText
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.Palettes
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.theme.LocalPalette
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ThisMonthScreenTest {
    private val LocalPaletteTrack = Palettes.of(false, Accent.STEEL).track
    private val state = thisMonthState(MockupData.profile, 3, LocalDate(2026, 12, 12), MockupData.today)
    private val on = ThisMonthActions({}, {}, {}, {}, {}, PlaceNav.NONE)

    // SPEC:R16 SPEC:R10
    @Test
    fun `This month keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(Place.THIS_MONTH), texts = { lang ->
            if (lang == Lang.EN) listOf("3 receipts waiting", "€4,820.00", "Add payment", "€610.00 held in 2 goals · covers about 52 days",
                "From Chatelaine, last on 12 December", "Last imported for December", "Spent against plan", "€420.00 of €560.00", "Groceries")
            else listOf("3 scontrini in attesa", "4.820,00 €", "Aggiungi pagamento", "610,00 € messi da parte in 2 obiettivi · copre circa 52 giorni",
                "Da Chatelaine, l’ultimo del 12 dicembre", "420,00 € di 560,00 €")
        }) { phone, lang -> ThisMonthScreen(state, phone, lang, on) }

    // SPEC:R10 SPEC:R16
    @Test
    fun `over and under plan draw their bars in the one bar colour`() = pcTest {
        var bar: androidx.compose.ui.graphics.Color? = null
        show { bar = LocalPalette.current.bar; ThisMonthScreen(state, false, Lang.EN, on) }
        val img = onRoot().captureToImage().toPixelMap()
        // Household, 96.10 of 80.00, is over; Groceries, 212.40 of 300.00, under: both bars' start is
        // the bar colour, and Gifts, 0.00 of 30.00, shows only its track
        for (name in listOf("Household", "Groceries")) {
            val (x, y) = boundsOfBar(name)
            assertEquals(bar, img[x + 2, y], "$name's bar at ${x + 2}, $y")
        }
        val (gx, gy) = boundsOfBar("Gifts")
        assertEquals(LocalPaletteTrack, img[gx + 2, gy], "Gifts' empty track")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.boundsOfBar(name: String): Pair<Int, Int> {
        // the row is one clickable, so its text finds the whole row; its 8 dp bar ends 12 dp above the
        // row's foot (the padding), 16 dp in: the bar's middle line of pixels, at a pixel per dp
        val row = boundsOfText(name)
        return (row.left.value + 16).toInt() to (row.bottom.value - 12 - 4).toInt()
    }
}
