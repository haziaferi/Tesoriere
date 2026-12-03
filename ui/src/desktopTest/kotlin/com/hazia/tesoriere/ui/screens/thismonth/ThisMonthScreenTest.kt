package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.hazia.tesoriere.receipts.Refusal
import com.hazia.tesoriere.ui.boundsOfText
import com.hazia.tesoriere.ui.phoneTest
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
    private val state = thisMonthState(MockupData.profile, ReceiptsRow.Counted(3, LocalDate(2026, 12, 12), 0), MockupData.today)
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

    // SPEC:R16 SPEC:R29 SPEC:R30
    @Test
    fun `nothing waiting, a last receipt of 2025 and 3 files not taken read as the fourth set words them`() =
        checkScreen(FrameKind(Place.THIS_MONTH), texts = { lang ->
            if (lang == Lang.EN) listOf("No receipts waiting", "From Chatelaine, last on 12 December 2025", "3 files not taken",
                "They stay in the folder; nothing was recorded from them.", "Show")
            else listOf("Nessuno scontrino in attesa", "Da Chatelaine, l’ultimo del 12 dicembre 2025", "3 file non presi", "Mostra")
        }) { phone, lang ->
            ThisMonthScreen(thisMonthState(MockupData.profile, ReceiptsRow.Counted(0, LocalDate(2025, 12, 12), 3), MockupData.today), phone, lang, on)
        }

    // SPEC:R16 SPEC:R30
    @Test
    fun `a folder gone offers Choose again under its name`() =
        checkScreen(FrameKind(Place.THIS_MONTH), texts = { lang ->
            if (lang == Lang.EN) listOf("Receipt folder not found", "D:\\Sync\\Chatelaine is gone or no longer allowed. No receipt was recorded.", "Choose again")
            else listOf("Cartella scontrini non trovata", "Scegli di nuovo")
        }) { phone, lang ->
            ThisMonthScreen(thisMonthState(MockupData.profile, ReceiptsRow.Unreachable("D:\\Sync\\Chatelaine"), MockupData.today), phone, lang, on)
        }

    // SPEC:R16 SPEC:R28 SPEC:R112
    @Test
    fun `no folder offers Choose, and a Profile without the receipt folder shows no receipts row`() = phoneTest {
        var row by mutableStateOf<ReceiptsRow>(ReceiptsRow.NoFolder)
        show { ThisMonthScreen(thisMonthState(MockupData.profile, row, MockupData.today), true, Lang.EN, on) }
        onNodeWithText("Chatelaine receipts").assertExists()
        onNodeWithText("No receipt folder chosen").assertExists()
        onNodeWithText("Choose").assertExists()
        row = ReceiptsRow.Hidden
        waitForIdle()
        for (t in listOf("Chatelaine receipts", "No receipt folder chosen", "Choose", "receipts waiting", "Review")) {
            onNodeWithText(t, substring = true).assertDoesNotExist()
        }
        onNodeWithText("Bank statement").assertExists()
    }

    // SPEC:R16 SPEC:R30
    @Test
    fun `the files not taken stand in a task screen on the phone and a panel beside This month on the PC`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Files not taken", "3 of the receipt folder’s files", "These files stay in the folder and nothing was recorded from them.",
                "chatelaine-receipt-rc-31.json", "Needs a newer Tesoriere: format 2", "In USD; this Profile is in EUR", "note.json", "Cannot be read")
            else listOf("File non presi", "3 file della cartella scontrini", "Serve un Tesoriere più recente: formato 2", "In USD; questo Profilo è in EUR", "Non si può leggere")
        }) { phone, lang ->
            val refused = listOf("chatelaine-receipt-rc-31.json" to Refusal.NewerFormat(2),
                "chatelaine-receipt-rc-32.json" to Refusal.OtherCurrency("USD", "EUR"), "note.json" to Refusal.Unreadable)
            val list = @Composable { ReceiptsRefused(refused, phone) {} }
            if (phone) list()
            else ThisMonthScreen(thisMonthState(MockupData.profile, ReceiptsRow.Counted(1, LocalDate(2026, 12, 12), 3), MockupData.today), false, lang, on, list)
        }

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

    // SPEC:R16 SPEC:R38 (PR E review, M2: no receipt recorded while a statement is read)
    @Test
    fun `while a statement is read, Review and Import are off`() = phoneTest {
        show { ThisMonthScreen(state, true, Lang.EN, on.copy(busy = true)) }
        onNodeWithText("Review").assertIsNotEnabled()
        onNodeWithText("Import").assertIsNotEnabled()
    }
}
