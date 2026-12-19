package com.hazia.tesoriere.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.screens.ledger.LedgerSearch
import com.hazia.tesoriere.ui.screens.ledger.PaymentActions
import com.hazia.tesoriere.ui.screens.ledger.PaymentDetail
import com.hazia.tesoriere.ui.screens.ledger.ledgerSearch
import com.hazia.tesoriere.ui.screens.thismonth.CategoryDetail
import com.hazia.tesoriere.ui.screens.thismonth.ReceiptsRow
import com.hazia.tesoriere.ui.screens.thismonth.SetSavings
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthActions
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthScreen
import com.hazia.tesoriere.ui.screens.thismonth.categoryLines
import com.hazia.tesoriere.ui.screens.thismonth.thisMonthState
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Savings' first figure, a category's month, a payment's detail and the Ledger's search (SPEC R16; mockups of the second set). */
@OptIn(ExperimentalTestApi::class)
class DetailStepsTest {
    private val d = MockupData.profile
    private val today = MockupData.today
    private val month = thisMonthState(d, ReceiptsRow.NoFolder, today)
    private val on = ThisMonthActions({}, {}, {}, {}, {}, PlaceNav.NONE)
    private val pay = PaymentActions({}, {})

    // SPEC:R16 SPEC:R49
    @Test
    fun `after Start empty, Savings reads Not set yet with a way to set it, and no category says where to add one`() {
        val empty = Fixture.profile(categories = emptyList(), goals = emptyList()).let { it.copy(savings = it.savings.copy(amount = null)) }
        checkScreen(FrameKind(Place.THIS_MONTH), { l ->
            if (l == Lang.EN) listOf("Not set yet", "Set Savings", "No categories yet: add them in Plan.", "No receipt folder chosen")
            else listOf("Non ancora impostati", "Imposta i Risparmi", "Ancora nessuna categoria: aggiungile in Piano.")
        }) { phone, lang -> ThisMonthScreen(thisMonthState(empty, ReceiptsRow.NoFolder, today), phone, lang, on) }
    }

    // SPEC:R16 SPEC:R49
    @Test
    fun `Set Savings keeps the frame, a panel beside This month on the PC`() =
        checkScreen(FrameKind(null), { l ->
            if (l == Lang.EN) listOf("€4,820.00", "Set Savings, €4,820.00", "The money you have, not set aside in a goal.")
            else listOf("€4.820,00", "Imposta i Risparmi, €4.820,00")
        }) { phone, lang ->
            if (phone) SetSavings("4820", {}, true, lang, {}, {})
            else ThisMonthScreen(month, false, lang, on, panel = { SetSavings("4820", {}, false, lang, {}, {}) }, panelAction = true)
        }

    // SPEC:R25 SPEC:R16
    @Test
    fun `a category's lines are its own shares and add up to its spent`() {
        for (c in d.categories) assertEquals(Spent.of(d, c.id, "2026-12"), -categoryLines(d, c.id, "2026-12").sumOf { it.amount }, c.name)
        assertEquals(listOf("coop" to -cents("5.35"), "ikea" to -cents("70.75"), "brico" to -cents("20.00")), categoryLines(d, "household", "2026-12").map { it.id to it.amount })
        // an adjustment of spent counts in it too (SPEC R25)
        val adjusted = Spent.adjust(d, "gifts", "2026-12", cents("12.00"), com.hazia.tesoriere.TestClock(today), "adj")
        assertEquals(listOf("adj" to -cents("12.00")), categoryLines(adjusted, "gifts", "2026-12").map { it.id to it.amount })
    }

    // SPEC:R16
    @Test
    fun `a category's month keeps the frame, beside the other categories on the PC`() =
        checkScreen(FrameKind(null), { l ->
            if (l == Lang.EN) listOf("Groceries", "December 2026", "Spent", "€212.40 of €300.00", "In December", "−€43.35", "12 Dec · receipt", "9 Dec · receipt and bank")
            else listOf("dicembre 2026", "Speso", "€212,40 di €300,00", "A dicembre", "−€43,35", "12 dic · scontrino")
        }) { phone, lang ->
            CategoryDetail(month.categories.first { it.id == "groceries" }, categoryLines(d, "groceries", "2026-12"), month, today, phone, lang, {}, {}, {}, PlaceNav.NONE)
        }

    // SPEC:R16
    @Test
    fun `a payment's detail on the phone shows its parts, day and source, and the way to the Trash`() = phoneTest {
        show { PaymentDetail(d, d.payments.first { it.id == "ikea" }, today, Lang.EN, pay, {}) }
        for (t in listOf("Payment", "Ikea San Giuliano · 11 December", "€90.75", "Parts", "Household", "€70.75", "Uncategorised", "Friday 11 December", "From", "Savings",
            "Bank row", "none, entered by hand", "Split", "Move to the Trash")) {
            assertTrue(onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
        }
    }

    // SPEC:R16 SPEC:R07
    @Test
    fun `the search finds a payee, a category or an amount in every month`() {
        val found = { q: String -> ledgerSearch(d, q, En).map { it.id } }
        assertEquals(listOf("coop"), found("coop"))
        assertEquals(listOf("farm"), found("health"))
        assertEquals(listOf("nov", "oct"), found("2811.67"))
        assertEquals(listOf("nov", "oct"), found("2.811,67"))
        assertEquals(listOf("ikea", "nov", "oct", "sep"), found("uncategorised"))
        assertEquals(listOf("to-holiday"), found("holiday"))
        assertEquals(emptyList(), found("  "))
        assertEquals(emptyList(), found("zzz"))
        val cafe = d.copy(payments = listOf(MockupData.pay("cafe", today, "1.20", "CAFFÈ ROMA", Part(null, 120))))
        assertEquals(listOf("cafe"), ledgerSearch(cafe, "caffe", It).map { it.id })
    }

    // SPEC:R16
    @Test
    fun `the search keeps the frame, the payment found beside the list on the PC`() {
        val found = ledgerSearch(d, "studio", En)
        checkScreen(FrameKind(null), { l ->
            if (l == Lang.EN) listOf("Search", "Payee, category or amount", "3 found, in every month", "Studio Rossi", "1 Nov")
            else listOf("Cerca", "Beneficiario, categoria o importo", "3 trovati, in tutti i mesi", "1° nov")
        }) { phone, lang -> LedgerSearch(d, "studio", {}, found, "nov", today, phone, lang, {}, pay, {}, PlaceNav.NONE) }
    }

    private fun app(phone: Boolean, at: Place, profile: (ProfileData) -> ProfileData = { filled(it) }, block: suspend DesktopComposeUiTest.(AppModel, Nav, ProfileRepository) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val run: suspend DesktopComposeUiTest.() -> Unit = {
            val (repo, clock) = freshStore()
            repo.createProfile("Main", "p-1")
            repo.update("p-1", profile)
            var n = 0
            val model = AppModel(repo, clock, { "x-${++n}" }, TestPlatform("en"), scope)
            val nav = Nav(Screen.AtPlace(at))
            setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
            waitForIdle()
            block(model, nav, repo)
        }
        try { if (phone) phoneTest(run) else pcTest(run) } finally { scope.cancel() }
    }

    private fun filled(p: ProfileData) = p.copy(
        categories = d.categories.map { it.copy(profileId = p.profileId) },
        payments = d.payments.map { it.copy(profileId = p.profileId) },
        savings = p.savings.copy(amount = cents("4,820.00")),
    )

    // SPEC:R49 SPEC:R52 SPEC:R07
    @Test
    fun `Set Savings stores the figure typed, goes back, and the ledger names the row it wrote`() = app(true, Place.THIS_MONTH, { it }) { model, nav, _ ->
        onNodeWithText("Set Savings").performClick()
        onNodeWithTag("set-savings").assertIsNotEnabled()
        onNodeWithTag("amount").performClick()
        onNodeWithTag("amount").performTextInput("4820")
        onNodeWithText("Set Savings, €4,820.00").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.savings.amount == cents("4,820.00") }
        waitForIdle()
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        onNodeWithText("€4,820.00").assertExists()
        nav.toPlace(Place.LEDGER)
        waitForIdle()
        onNodeWithText("Correction").assertExists()
        onNodeWithText("written by the app").assertExists()
    }

    // SPEC:R16 SPEC:R41 SPEC:R121 SPEC:R125
    @Test
    fun `a payment opened from the Ledger moves to the Trash, its money back in Savings`() = app(true, Place.LEDGER) { model, nav, repo ->
        onNodeWithText("Ikea San Giuliano").performClick()
        waitForIdle()
        assertEquals(Screen.PaymentDetail("ikea"), nav.current)
        onNodeWithTag("trash").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.payments.none { it.id == "ikea" } }
        waitForIdle()
        assertEquals(Screen.AtPlace(Place.LEDGER), nav.current)
        assertEquals(cents("4,910.75"), model.state.value.profile!!.savings.amount)
        assertEquals(listOf("payment" to "Ikea San Giuliano"), repo.trash().map { it.kind to it.name })
    }

    // SPEC:R16
    @Test
    fun `a category and the search open on the phone, and back from a payment the search is as it was`() = app(true, Place.THIS_MONTH) { _, nav, _ ->
        onNodeWithText("Transport").performClick()
        waitForIdle()
        onNodeWithText("ATM Milano").performClick()
        waitForIdle()
        assertEquals(Screen.PaymentDetail("atm"), nav.current)
        nav.toPlace(Place.LEDGER)
        waitForIdle()
        onNodeWithTag("search").performClick()
        waitForIdle()
        onNodeWithTag("search-text").performTextInput("studio")
        waitForIdle()
        onNodeWithText("1 Oct").performClick()
        waitForIdle()
        assertEquals(Screen.PaymentDetail("oct"), nav.current)
        nav.back()
        waitForIdle()
        onNodeWithText("3 found, in every month").assertExists()
    }

    // SPEC:R16
    @Test
    fun `on the PC a category's payment opens the Ledger with it picked, and another place lets it go`() = app(false, Place.THIS_MONTH) { _, nav, _ ->
        onNodeWithText("Transport").performClick()
        waitForIdle()
        assertNotNull(boundsOf("detail"))
        onNodeWithText("7 Dec").performClick()
        waitForIdle()
        assertEquals(Screen.AtPlace(Place.LEDGER), nav.current)
        assertEquals("atm", nav.picked.value)
        onNodeWithText("Monday 7 December · from Savings").assertExists()
        nav.toPlace(Place.PLAN)
        assertNull(nav.picked.value)
    }
}
