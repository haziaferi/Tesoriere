package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.EntryFlow
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SplitEditorScreenTest {
    private val d = MockupData.profile

    /** The mockups' payment: Ikea San Giuliano, €120.00 on 11 December from Savings, split into Household and Gifts. */
    private fun flow(gifts: String = "30.00") = EntryFlow().apply {
        start(MockupData.today)
        entry = entry.copy(
            amountText = "120.00", payee = "Ikea San Giuliano", date = kotlinx.datetime.LocalDate(2026, 12, 11),
            parts = listOf(Part("household", cents("70.00")), Part("gifts", cents(gifts))),
        )
    }

    private val on = EntryActions(change = {}, pick = { _, _ -> }, split = {}, save = {}, close = {}, nav = PlaceNav.NONE)
    private fun stack(vararg top: Screen) = listOf(Screen.AtPlace(Place.LEDGER), Screen.Split(null), *top)

    // SPEC:R16 SPEC:R24
    @Test
    fun `the split editor keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Split the payment", "Friday 11 December · from Savings", "Ikea San Giuliano", "Parts", "€120.00 in all",
                "Household", "Gifts", "Add a part", "Save payment, €120.00")
            else listOf("Dividi il pagamento", "venerdì 11 dicembre · dai Risparmi", "Parti", "120,00 € in tutto", "Casa", "Regali", "Aggiungi una parte",
                "Salva pagamento, 120,00 €")
        }) { phone, lang ->
            EntryScreens(d.withNames(lang), stack(), flow("50.00"), MockupData.today, Place.LEDGER, phone, lang, on, {})
        }

    // SPEC:R16 SPEC:R23
    @Test
    fun `a 120_00 payment with Household 70_00 and Gifts 30_00 shows 20_00 left to file and Save stays off`() {
        for (lang in Lang.entries) phoneTest {
            show(lang = lang) { EntryScreens(d.withNames(lang), stack(), flow(), MockupData.today, Place.LEDGER, true, lang, on, {}) }
            val texts = if (lang == Lang.EN) listOf("Left to file", "€20.00", "€100.00 in categories · €20.00 left to file",
                "€20.00 is in no category yet. Give it to a part to save.", "Save payment, €120.00", "Ikea San Giuliano · 11 December")
            else listOf("Da archiviare", "100,00 € in categorie · 20,00 € da archiviare", "20,00 € non sono ancora in una categoria. Assegnali a una parte per salvare.")
            for (t in texts) assertTrue(onAllNodes(hasText(t), true).fetchSemanticsNodes().isNotEmpty(), "$t, $lang")
            onNodeWithTag("save").assertIsNotEnabled()
            // the note grows the action's spot upwards: its foot stays, and the strip sits right on it
            val p = pinned()
            assertEquals(boundsOf("dock")!!.top, p.strip!!.bottom)
            assertEquals(com.hazia.tesoriere.ui.PHONE_H.toFloat() - 24f, p.dock!!.bottom.value)
        }
        pcTest {
            show { EntryScreens(d, stack(), flow(), MockupData.today, Place.LEDGER, false, Lang.EN, on, {}) }
            assertTrue(onAllNodes(hasText("€20.00 is in no category yet. Give it to a part to save."), true).fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodes(hasText("none, entered by hand"), true).fetchSemanticsNodes().isNotEmpty())
            onNodeWithTag("save").assertIsNotEnabled()
        }
    }

    // SPEC:R16 SPEC:R23
    @Test
    fun `Add a part takes what is left to file, and Save comes on`() = phoneTest {
        val f = flow()
        var closed = 0
        show { EntryScreens(d, stack(Screen.Pick(Picker.CATEGORY, 2)), f, MockupData.today, Place.LEDGER, true, Lang.EN, on, { closed++ }) }
        onNodeWithText("Transport").performClick()
        waitForIdle()
        assertEquals(Part("transport", cents("20.00")), f.entry.parts.last())
        assertEquals(1, closed)
        assertTrue(f.entry.canSave(d, null))
        show { EntryScreens(d, stack(), f, MockupData.today, Place.LEDGER, true, Lang.EN, on, {}) }
        onNodeWithTag("save").assertIsEnabled()
    }

    // SPEC:R16
    @Test
    fun `on the PC the category picker opens beside the parts, naming the part`() = pcTest {
        show { EntryScreens(d, stack(Screen.Pick(Picker.CATEGORY, 0)), flow(), MockupData.today, Place.LEDGER, false, Lang.EN, on, {}) }
        assertTrue(onAllNodes(hasText("Part of Ikea San Giuliano, €70.00"), true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodes(hasText("€120.00 in all"), true).fetchSemanticsNodes().isNotEmpty(), "the parts stay in view")
        assertTrue(boundsOf("panel")!!.left > boundsOf("part-category-0")!!.right, "the panel stands beside the parts")
    }

    // SPEC:R16 SPEC:R23 (PR D review, M3)
    @Test
    fun `parts above the total show the figure left with no note, and Save stays off`() = phoneTest {
        show { EntryScreens(d, stack(), flow("60.00"), MockupData.today, Place.LEDGER, true, Lang.EN, on, {}) }
        assertTrue(onAllNodes(hasText("Left to file"), true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodes(hasText("−€10.00"), true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodes(hasText("is in no category yet", substring = true), true).fetchSemanticsNodes().isEmpty(), "no note for parts above the total")
        onNodeWithTag("save").assertIsNotEnabled()
    }

    // SPEC:R16 SPEC:R23 (PR D review, L11)
    @Test
    fun `with 20_00 left to file the split editor keeps its pinned elements, the note growing the action's spot upwards`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Left to file", "€20.00 is in no category yet. Give it to a part to save.")
            else listOf("Da archiviare", "20,00 € non sono ancora in una categoria. Assegnali a una parte per salvare.")
        }) { phone, lang ->
            EntryScreens(d.withNames(lang), stack(), flow(), MockupData.today, Place.LEDGER, phone, lang, on, {})
        }
}
