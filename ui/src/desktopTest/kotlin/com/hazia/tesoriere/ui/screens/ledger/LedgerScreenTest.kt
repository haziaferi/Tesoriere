package com.hazia.tesoriere.ui.screens.ledger

import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test

class LedgerScreenTest {
    private val d = MockupData.profile
    private val on = LedgerActions({}, {}, {}, PaymentActions({}, {}), PlaceNav.NONE)

    // SPEC:R16 SPEC:R38
    @Test
    fun `the Ledger keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(Place.LEDGER), texts = { lang ->
            if (lang == Lang.EN) listOf("Saturday 12 December", "Coop · Via Roma", "Groceries, Household · receipt", "Groceries, difference · receipt and bank",
                "−€48.70", "To goal: Holiday", "Add payment", "Search")
            else listOf("sabato 12 dicembre", "Groceries, Household · scontrino", "−€48,70", "All’obiettivo: Holiday", "Aggiungi pagamento")
        }) { phone, lang ->
            LedgerScreen(d, ledgerLines(d, "2026-12"), "ikea", MockupData.today, phone, lang, on)
        }
}
