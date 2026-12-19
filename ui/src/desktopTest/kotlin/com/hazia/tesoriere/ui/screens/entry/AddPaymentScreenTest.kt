package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.PHONE_H
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.LocalKeyboard
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.EntryDraft
import com.hazia.tesoriere.ui.state.EntryFlow
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.splitStart
import com.hazia.tesoriere.ui.state.withAmount
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalTestApi::class)
class AddPaymentScreenTest {
    private val d = MockupData.profile
    private val today = LocalDate(2026, 12, 2)

    /** The mockups' payment: €23.40 to Farmacia Centrale today, in Health, from Savings. */
    private fun flow(amount: String = "23,40", source: PaymentSource = PaymentSource.Savings) = EntryFlow().apply {
        start(today)
        entry = entry.copy(amountText = amount, payee = "Farmacia Centrale", categoryId = "health", source = source)
    }

    private fun on(saved: MutableList<PaymentDraft> = mutableListOf()) =
        EntryActions(change = {}, pick = { _, _ -> }, split = {}, save = { saved += it }, close = {}, nav = PlaceNav.NONE)

    private fun stack(vararg top: Screen) = listOf(Screen.AtPlace(Place.THIS_MONTH), Screen.AddPayment, *top)

    // SPEC:R16
    @Test
    fun `Add payment keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("New payment", "Amount", "Farmacia Centrale", "Today, Wednesday 2 December", "Health", "Savings",
                "Split across categories", "Save payment, €23.40")
            else listOf("Nuovo pagamento", "Importo", "Oggi, mercoledì 2 dicembre", "Salute", "Risparmi", "Dividi tra più categorie", "Salva pagamento, €23,40")
        }) { phone, lang ->
            val f = flow()
            EntryScreens(d.withNames(lang), stack(), f, today, Place.THIS_MONTH, phone, lang, on(), {})
        }

    // SPEC:R16 (mockups add-payment-save-failed, split-editor-save-failed)
    @Test
    fun `a Save not stored keeps each form's frame, targets and text at every size, theme and language`() {
        val failed = { lang: Lang ->
            listOf(if (lang == Lang.EN) "This could not be saved. Nothing was recorded. Try again."
            else "Non è stato possibile salvare. Non è stato registrato nulla. Riprova.")
        }
        checkScreen(FrameKind(null), texts = failed) { phone, lang ->
            val f = flow().apply { saveFailed = true }
            EntryScreens(d.withNames(lang), stack(), f, today, Place.THIS_MONTH, phone, lang, on(), {})
        }
        checkScreen(FrameKind(null), texts = failed) { phone, lang ->
            val f = flow().apply { saveFailed = true; entry = entry.splitStart() }
            EntryScreens(d.withNames(lang), stack(Screen.Split(null)), f, today, Place.THIS_MONTH, phone, lang, on(), {})
        }
    }

    // SPEC:R16 (mockup add-payment-save-failed)
    @Test
    fun `on the PC the line stands at the top of the form, above Amount`() = pcTest {
        show { EntryScreens(d, stack(), flow().apply { saveFailed = true }, today, Place.THIS_MONTH, false, Lang.EN, on(), {}) }
        val line = boundsOf("save-failed")!!
        val amount = boundsOf("amount")!!
        assertTrue(line.bottom <= amount.top, "the line above Amount: $line, $amount")
        assertTrue(onAllNodes(hasText("Health this month")).fetchSemanticsNodes().isNotEmpty(), "the column beside keeps its figures")
    }

    // SPEC:R16
    @Test
    fun `the phone's strip and the PC's column read Health this month with this payment, 35_40 of 40_00`() {
        phoneTest {
            show { EntryScreens(d, stack(), flow(), today, Place.THIS_MONTH, true, Lang.EN, on(), {}) }
            assertTrue(onAllNodes(hasText("Health this month, with this payment: €35.40 of €40.00"), true).fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodes(hasText("Logged by hand, into December"), true).fetchSemanticsNodes().isNotEmpty())
        }
        pcTest {
            show { EntryScreens(d, stack(), flow(), today, Place.THIS_MONTH, false, Lang.EN, on(), {}) }
            for (t in listOf("Health this month", "Spent, with this payment", "€35.40")) {
                assertTrue(onAllNodes(hasText(t, substring = true), true).fetchSemanticsNodes().isNotEmpty(), t)
            }
        }
    }

    // SPEC:R16
    @Test
    fun `typing an amount, the keyboard takes the bottom band and Save sits on it, nothing else moving`() = phoneTest {
        show { EntryScreens(d, stack(), flow(), today, Place.THIS_MONTH, true, Lang.EN, on(), {}) }
        val before = pinned()
        show { CompositionLocalProvider(LocalKeyboard provides 300.dp) { EntryScreens(d, stack(), flow(), today, Place.THIS_MONTH, true, Lang.EN, on(), {}) } }
        val typing = pinned()
        assertEquals(before.header, typing.header, "the header stays")
        assertNull(typing.strip, "the strip steps aside")
        assertEquals((PHONE_H - 300).dp, typing.dock!!.bottom, "the action's spot on the keyboard")
        assertEquals(before.dock!!.bottom - before.dock.top, typing.dock.bottom - typing.dock.top)
        onNodeWithTag("save").assertIsEnabled()
    }

    // SPEC:R12 SPEC:R54
    @Test
    fun `a Goal source above what the Goal holds shows R54's notice and Save stays on`() = phoneTest {
        val saved = mutableListOf<PaymentDraft>()
        val f = flow("450.00", PaymentSource.Goal("holiday"))
        show { EntryScreens(d, stack(), f, today, Place.THIS_MONTH, true, Lang.EN, on(saved), {}) }
        onNodeWithTag("save").assertIsEnabled().performClick()
        waitForIdle()
        for (t in listOf("Holiday holds €400.00", "This payment takes all of it, and the other €50.00 comes from Savings.", "Take €50.00 from Savings")) {
            assertTrue(onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
        }
        onNodeWithText("Change the payment").performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Holiday holds €400.00")).fetchSemanticsNodes().isEmpty(), "the dialog goes and nothing is saved")
        assertTrue(saved.isEmpty())
        onNodeWithTag("save").performClick()
        onNodeWithText("Take €50.00 from Savings").performClick()
        waitForIdle()
        assertEquals(listOf(PaymentDraft(today, cents("450.00"), PaymentSource.Goal("holiday"), "Farmacia Centrale", listOf(Part("health", cents("450.00"))))), saved)
    }

    // SPEC:R16
    @Test
    fun `each picker keeps the frame's pinned elements, its targets and its text at every size, theme and language`() {
        val cases = listOf(
            Picker.CATEGORY to { l: Lang -> if (l == Lang.EN) listOf("Category", "New category", "€12.00 of €40.00 this month") else listOf("Nuova categoria", "€12,00 di €40,00 questo mese") },
            Picker.SOURCE to { l: Lang -> if (l == Lang.EN) listOf("Where the €23.40 comes from", "€4,820.00", "Goals", "€400.00 saved") else listOf("Da dove vengono i €23,40", "€400,00 messi da parte") },
            Picker.DATE to { l: Lang -> if (l == Lang.EN) listOf("Farmacia Centrale · now Wednesday 2 December", "November", "December 2026", "January", "Today, Wednesday 2 December", "31")
                else listOf("Farmacia Centrale · ora mercoledì 2 dicembre", "dicembre 2026", "Oggi, mercoledì 2 dicembre") },
            Picker.PAYEE to { l: Lang -> if (l == Lang.EN) listOf("Who was paid", "Used before", "Health · last on 6 December", "Use “Farmacia Centrale”")
                else listOf("Chi è stato pagato", "Già usati", "Usa “Farmacia Centrale”") },
        )
        for ((what, texts) in cases) checkScreen(FrameKind(null), texts) { phone, lang ->
            EntryScreens(d.withNames(lang), stack(Screen.Pick(what)), flow(), today, Place.THIS_MONTH, phone, lang, on(), {})
        }
    }

    // SPEC:R16
    @Test
    fun `a tap on a category picks it and closes`() = phoneTest {
        val f = flow().apply { entry = entry.copy(categoryId = null) }
        var closed = 0
        show { EntryScreens(d, stack(Screen.Pick(Picker.CATEGORY)), f, today, Place.THIS_MONTH, true, Lang.EN, on(), { closed++ }) }
        onNodeWithText("Gifts").performClick()
        waitForIdle()
        assertEquals("gifts", f.entry.categoryId)
        assertEquals(1, closed)
    }

    /** The whole app on a fresh store with one Profile holding Health, on the phone; [generation] composes it anew, as an Activity recreated. */
    private fun appOn(
        ids: () -> String = { "pay-1" },
        block: suspend androidx.compose.ui.test.DesktopComposeUiTest.(AppModel, Nav, com.hazia.tesoriere.data.ProfileRepository, androidx.compose.runtime.MutableState<Int>) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 12))
                runBlocking {
                    repo.createProfile("Main", "p-1")
                    repo.update("p-1") { it.copy(categories = listOf(Fixture.category("health", "Health", "40.00").copy(profileId = "p-1"))) }
                }
                val model = AppModel(repo, clock, ids, TestPlatform("en"), scope)
                val nav = Nav()
                val generation = androidx.compose.runtime.mutableStateOf(0)
                setContent {
                    androidx.compose.runtime.key(generation.value) {
                        CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) }
                    }
                }
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                block(model, nav, repo, generation)
            }
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R16
    @Test
    fun `a payment being typed outlives the screen composed anew, as when Android recreates the activity`() = appOn { _, nav, _, generation ->
        onNodeWithText("Add payment").performClick()
        onNodeWithTag("amount").performClick()
        onNodeWithTag("amount").performTextInput("23,40")
        waitForIdle()
        generation.value++
        waitForIdle()
        assertEquals(Screen.AddPayment, nav.current)
        assertTrue(onAllNodes(hasText("Save payment, €23.40")).fetchSemanticsNodes().isNotEmpty(), "the amount typed is kept")
    }

    // SPEC:R16
    @Test
    fun `an entry screen with no payment started goes back to its place`() = appOn { _, nav, _, _ ->
        nav.go(Screen.AddPayment)
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        assertTrue(onAllNodes(hasText("New payment")).fetchSemanticsNodes().isEmpty())
    }

    // SPEC:R16 SPEC:R21
    @Test
    fun `Add payment from This month records the payment typed and goes back`() = appOn { model, nav, repo, _ ->
        onNodeWithText("Add payment").performClick()
        onNodeWithTag("amount").performClick()
        onNodeWithTag("amount").performTextInput("23,40")
        onNodeWithTag("category").performClick()
        onNodeWithText("Health").performClick()
        waitForIdle()
        assertEquals(Screen.AddPayment, nav.current)
        onNodeWithTag("save").assertIsEnabled().performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.payments.isNotEmpty() && nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        val p = runBlocking { repo.load("p-1") }!!.payments.single()
        assertEquals(cents("23.40"), p.total)
        assertEquals(listOf(Part("health", cents("23.40"))), p.parts)
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        assertTrue(boundsOf("bar") != null, "back on This month")
    }

    private var failing = false

    // SPEC:R16 SPEC:R21 (mockup add-payment-save-failed)
    @Test
    fun `a Save that is not stored keeps the form and says so until the next Save lands`() =
        appOn(ids = { if (failing) error("disk full") else "pay-1" }) { model, nav, repo, _ ->
            onNodeWithText("Add payment").performClick()
            onNodeWithTag("amount").performClick()
            onNodeWithTag("amount").performTextInput("23,40")
            onNodeWithTag("category").performClick()
            onNodeWithText("Health").performClick()
            waitForIdle()
            failing = true
            onNodeWithTag("save").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("save-failed")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("This could not be saved. Nothing was recorded. Try again.").assertExists()
            onNodeWithTag("save-failed").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            assertEquals(Screen.AddPayment, nav.current)
            assertTrue(onAllNodes(hasText("Save payment, €23.40")).fetchSemanticsNodes().isNotEmpty(), "what was typed is kept")
            assertTrue(onAllNodes(hasText("Health this month, with this payment", substring = true)).fetchSemanticsNodes().isEmpty(), "the line takes the strip")
            assertTrue(runBlocking { repo.load("p-1") }!!.payments.isEmpty(), "nothing was recorded")
            failing = false
            onNodeWithTag("save").performClick()
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.payments.isNotEmpty() && nav.current == Screen.AtPlace(Place.THIS_MONTH) }
            assertTrue(onAllNodes(hasTestTag("save-failed")).fetchSemanticsNodes().isEmpty())
            onNodeWithText("Add payment").performClick()
            waitForIdle()
            assertTrue(onAllNodes(hasTestTag("save-failed")).fetchSemanticsNodes().isEmpty(), "a new payment starts without the line")
        }

    // SPEC:R16 SPEC:R23 SPEC:R24
    @Test
    fun `Split from the Ledger saves the 120_00 payment as Household 70_00 and Gifts 50_00, the same payment, and goes back`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            pcTest {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 12))
                runBlocking {
                    repo.createProfile("Main", "p-1")
                    repo.update("p-1") {
                        it.copy(
                            categories = listOf(Fixture.category("household", "Household", "80.00"), Fixture.category("gifts", "Gifts", "30.00"))
                                .map { c -> c.copy(profileId = "p-1") },
                            payments = listOf(MockupData.pay("ikea", LocalDate(2026, 12, 11), "120.00", "Ikea San Giuliano", Part("household", cents("120.00")))
                                .copy(profileId = "p-1")),
                        )
                    }
                }
                val model = AppModel(repo, clock, { "pay-1" }, TestPlatform("en"), scope)
                val nav = Nav()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                nav.toPlace(Place.LEDGER)
                waitForIdle()
                onNodeWithText("Split").performClick()
                waitForIdle()
                assertEquals(Screen.Split("ikea"), nav.current)
                onNodeWithTag("part-amount-0").performClick()
                onNodeWithTag("part-amount-0").performTextReplacement("70.00")
                waitForIdle()
                onNodeWithText("Add a part").performClick()
                waitForIdle()
                onNodeWithText("Gifts").performClick()
                waitForIdle()
                onNodeWithTag("save").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.payments.single().parts.size == 2 && nav.stack.value.size == 1 }
                val p = runBlocking { repo.load("p-1") }!!.payments.single()
                assertEquals("ikea", p.id, "the same payment, edited (SPEC R24)")
                assertEquals(listOf(Part("household", cents("70.00")), Part("gifts", cents("50.00"))), p.parts)
                assertEquals(listOf<Screen>(Screen.AtPlace(Place.LEDGER)), nav.stack.value)
            }
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R16 Text size (the strip's text follows the device's text size)
    @Test
    fun `at 200 percent text the strip grows upwards with its text, standing on the action's spot`() = phoneTest {
        show(fontScale = 2f) { EntryScreens(d, stack(), flow(), today, Place.THIS_MONTH, true, Lang.EN, on(), {}) }
        val p = pinned()
        assertTrue(p.strip!!.bottom - p.strip.top > 64.dp, "the strip grows: ${p.strip}")
        assertEquals(p.dock!!.top, p.strip.bottom)
    }

    // SPEC:R16 SPEC:R23 (mockups edit-payment-split, edit-payment-category-gone)
    @Test
    fun `what keeps Save off is said under the category, unless an empty field shows it`() {
        val e = EntryDraft("42", "", MockupData.today, null, PaymentSource.Savings, emptyList())
        val split = e.copy(parts = listOf(Part("eating", cents("30.00")), Part("gifts", cents("20.00"))))
        val why = { x: EntryDraft, l: Lang -> saveOff(MockupData.profile, x, if (l == Lang.EN) En else It, l) }
        assertEquals(null, why(e, Lang.EN), "the category's empty field says it")
        assertEquals(null, why(e.copy(categoryId = "gifts"), Lang.EN))
        assertEquals("The split comes to €50.00, not €42.00. Change its parts to save.", why(split, Lang.EN))
        assertEquals("La somma fa €50,00, non €42,00. Correggi le sue parti per salvare.", why(split, Lang.IT))
        assertEquals("Pick a category to save.", why(e.copy(categoryId = "gone"), Lang.EN))
        assertEquals(null, why(split.copy(amountText = "50", parts = listOf(Part("gifts", cents("50.00")), Part("gone", 0))), Lang.EN), "a part of nothing is not saved")
        assertEquals("Pick a category to save.", why(split.copy(amountText = "50", parts = listOf(Part("gifts", cents("30.00")), Part(null, cents("20.00")))), Lang.EN))
    }

    // SPEC:R23
    @Test
    fun `an amount retyped is followed by its one category, and leaves a split as it is`() {
        val e = EntryDraft("42", "", MockupData.today, null, PaymentSource.Savings, listOf(Part("gifts", cents("42.00"))))
        assertEquals(listOf<Any?>("gifts", emptyList<Part>()), e.withAmount("50").let { listOf(it.categoryId, it.parts) })
        val early = e.copy(amountText = "", parts = listOf(Part("gifts", 0)))
        assertEquals(listOf<Any?>("gifts", emptyList<Part>()), early.withAmount("20").let { listOf(it.categoryId, it.parts) }, "the split looked at before any amount")
        val begun = e.copy(parts = listOf(Part("gifts", cents("30.00"))))
        assertEquals(begun.parts, begun.withAmount("50").parts, "a split begun keeps its part")
    }
}

/** The sample Profile with its category and goal names in [lang], as the mockups show them. */
internal fun com.hazia.tesoriere.model.ProfileData.withNames(lang: Lang): com.hazia.tesoriere.model.ProfileData {
    if (lang == Lang.EN) return this
    val it = mapOf("Groceries" to "Spesa", "Household" to "Casa", "Eating out" to "Ristoranti", "Transport" to "Trasporti", "Health" to "Salute",
        "Gifts" to "Regali", "Holiday" to "Vacanze", "New laptop" to "Portatile nuovo")
    return copy(categories = categories.map { c -> c.copy(name = it[c.name] ?: c.name) }, goals = goals.map { g -> g.copy(name = it[g.name] ?: g.name) })
}
