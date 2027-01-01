package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Platform
import com.hazia.tesoriere.ui.state.ReceiptReviewModel
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.state.StatementStep
import com.hazia.tesoriere.ui.state.freshStore
import kotlin.test.assertEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import com.hazia.tesoriere.ui.checkCutLine
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptSettings
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.PC_W
import com.hazia.tesoriere.ui.PHONE_W
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.entry.withNames
import com.hazia.tesoriere.ui.screens.receipt.ReceiptReviewScreens
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.StatementStepKind
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The statement import's screens (SPEC R16 Statement import) on the mockups' sample Profile; every row and figure is made up. */
@OptIn(ExperimentalTestApi::class)
class StatementImportScreenTest {
    private val today = MockupData.today
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** A model with no store: the screens read the sample Profile, and nothing is written. */
    private val writer = AppModel(null, TestClock(today), run { var n = 0; { "new-${++n}" } }, TestPlatform(), scope)

    @AfterTest
    fun done() = scope.cancel()

    private fun t(lang: Lang, en: String, it: String) = if (lang == Lang.EN) en else it

    /**
     * The mockups' Profile with an Esselunga receipt of 38.60 waiting for its row, and the rent's row recorded already;
     * the fourth set's mockups draw no payment logged by hand, which R153 would suggest as a row's pair (Farmacia's 12.00 of 6 December).
     */
    private fun profile(lang: Lang, store: String = "Esselunga"): ProfileData = MockupData.profile.withNames(lang).let { d ->
        d.copy(
            payments = d.payments.filter { it.receiptId != null || it.bankKeys != null } + MockupData.pay("esse-r", LocalDate(2026, 12, 9), "38.60", store, Part("groceries", cents("38.60")), receipt = "r-9"),
            importState = d.importState.copy(importedKeys = listOf("syn:2026-12-01|-650.00|affitto dicembre")),
            receiptSettings = ReceiptSettings(d.profileId, "folder-1"),
        )
    }

    /** The mockups' statement, `movimenti-dicembre.csv`. */
    private val csv = """Data,Descrizione,Importo
14/12/2026,COOP VIA ROMA 0412,"-48,70"
10/12/2026,ESSELUNGA MI 22,"-38,20"
09/12/2026,FARMACIA CENTRALE,"-12,00"
07/12/2026,ATM MILANO,"-39,00"
05/12/2026,BONIFICO DA M. ROSSI,"40,00"
01/12/2026,AFFITTO DICEMBRE,"-650,00"
"""

    /** The Farmacia receipt waiting in the folder, 12.00 of Health. */
    private fun farmacia(lang: Lang): ReceiptFile = receipt("rc-farm", "Farmacia Centrale", LocalDate(2026, 12, 9),
        line(t(lang, "Plasters", "Cerotti"), "4.50", "ch-health", t(lang, "Health", "Salute")),
        line(t(lang, "Ibuprofen", "Ibuprofene"), "7.50", "ch-health", t(lang, "Health", "Salute")))

    private fun statement(d: ProfileData, lang: Lang, text: String = csv, name: String = "movimenti-dicembre.csv", filed: Boolean = true): StatementModel =
        StatementModel(OpenedFile(name, text.encodeToByteArray()), writer, data = { d }, waiting = { listOf(farmacia(lang)) }).also { m ->
            runBlocking { m.read() }
            if (m.step == StatementStep.REVIEW) {
                val rows = m.view()!!.rows
                if (filed) rows.firstOrNull { it.row.description.startsWith("FARMACIA") }?.let { m.file(it.key, "health") }
                rows.firstOrNull { it.row.description.startsWith("ATM") }?.let { m.file(it.key, "transport") }
            }
        }

    @Composable
    private fun Import(lang: Lang, phone: Boolean, screen: (StatementModel) -> Screen = { Screen.StatementImport }, filed: Boolean = true, text: String = csv, name: String = "movimenti-dicembre.csv", store: String = "Esselunga",
                       data: ((Lang) -> ProfileData)? = null) {
        val d = remember(lang) { data?.invoke(lang) ?: profile(lang, store) }
        val m = remember(lang, filed, text) { statement(d, lang, text, name, filed) }
        StatementScreens(m, d, emptyMap(), screen(m), today, phone, lang, go = {}, back = {}, nav = PlaceNav.NONE,
            behind = { PcFrame("x", null, {}, Place.THIS_MONTH, {}, {}) {} }, pickAnother = {}, openWaiting = { _, _ -> }, waiting = listOf(farmacia(lang)))
    }

    // SPEC:R16 SPEC:R37 SPEC:R39 SPEC:R107 SPEC:R118
    @Test
    fun `the import keeps the frame's pinned elements, its targets and its text, a pair suggested and one with a difference under their rows`() =
        // Record's Italian label takes two lines on the phone, so its spot grows upwards, its foot in place (SPEC R16 Bottom action)
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Bank statement", "movimenti-dicembre.csv · 1–14 December · 6 rows", "COOP VIA ROMA 0412", "−€48.70",
                "14 Dec · Pair suggested", "Suggested receipt", "Coop · Via Roma, 12 Dec", "Groceries, Household · pairing records it now, as one payment",
                "Not this", "Pair", "ESSELUNGA MI 22", "10 Dec · Pair: file the difference to record it", "Pairs with the Esselunga receipt of 9 Dec, €38.60",
                "Difference −€0.40", "File under…", "Record 3 rows: €51.00 out, €40.00 in", "Close")
            else listOf("Estratto conto", "movimenti-dicembre.csv · 1°–14 dicembre · 6 righe", "14 dic · Abbinamento suggerito", "Scontrino suggerito",
                "Coop · Via Roma, 12 dic", "Spesa, Casa · abbinare lo registra subito, come un solo pagamento", "Non questo", "Abbina",
                "10 dic · Abbinamento: archivia la differenza per registrarlo", "Si abbina allo scontrino Esselunga del 9 dic, €38,60", "Differenza −€0,40",
                "Archivia in…", "Registra 3 righe: €51,00 escono, €40,00 entrano", "Chiudi")
        }) { phone, lang -> Import(lang, phone) }

    /**
     * The mockups' Profile as it is, its payments logged by hand left in (no filter): the path a real Profile takes,
     * where Farmacia Centrale's 12.00 of 6 December, logged by hand under Health, meets the 9 Dec row (SPEC R153).
     */
    private fun unfiltered(lang: Lang): ProfileData = MockupData.profile.withNames(lang).let { d ->
        d.copy(
            payments = d.payments + MockupData.pay("esse-r", LocalDate(2026, 12, 9), "38.60", "Esselunga", Part("groceries", cents("38.60")), receipt = "r-9"),
            importState = d.importState.copy(importedKeys = listOf("syn:2026-12-01|-650.00|affitto dicembre")),
            receiptSettings = ReceiptSettings(d.profileId, "folder-1"),
        )
    }

    // SPEC:R16 SPEC:R153
    @Test
    fun `with the payments logged by hand left in, Farmacia's 12_00 of 6 December is suggested as the 9 Dec row's pair`() {
        val m = statement(unfiltered(Lang.EN), Lang.EN, filed = false)
        val r = m.view()!!.rows.single { it.row.description == "FARMACIA CENTRALE" }
        assertEquals(com.hazia.tesoriere.ui.state.RowLook.PAIR_SUGGESTED, r.look)
        assertEquals("farm", r.box!!.paymentId)
        assertTrue(r.box!!.logged, "logged by hand, not a receipt's payment")
        assertTrue(r.box!!.canPair)
        // ATM's 41.00 meets no row of 39.00
        assertNull(m.view()!!.rows.single { it.row.description == "ATM MILANO" }.box)
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("9 Dec · Pair suggested", "Suggested payment, logged by you", "Farmacia Centrale, 6 Dec", "Health · pairing makes them one payment")
            else listOf("9 dic · Abbinamento suggerito", "Pagamento suggerito, inserito da te", "Farmacia Centrale, 6 dic", "Salute · abbinarli ne fa un solo pagamento")
        }) { phone, lang -> Import(lang, phone, filed = false, data = ::unfiltered) }
    }

    // SPEC:R16 SPEC:R107
    @Test
    fun `a ticked row with no category keeps Record off with the note above it, and the PC names This statement's figures`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("1 row needs a category before this can be recorded.") else listOf("1 riga ha bisogno di una categoria prima di registrare.")
        }) { phone, lang -> Import(lang, phone, filed = false) }
        phoneTest {
            show { Import(Lang.EN, true, filed = false) }
            onNodeWithTag("record").assertIsNotEnabled()
            assertTrue(onAllNodes(hasText("3 ticked · 2 pairs waiting for you · 1 recorded already")).fetchSemanticsNodes().isNotEmpty())
        }
        pcTest {
            show { Import(Lang.EN, false) }
            onNodeWithTag("record").assertIsEnabled()
            for (s in listOf("This statement", "To record, ticked", "Money out", "€51.00", "Money in, to Savings", "€40.00", "Pairs waiting for you", "Recorded already")) {
                assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
            }
        }
    }

    // SPEC:R16 SPEC:R107
    @Test
    fun `Close stands top left on the phone and top right on the PC, beside Record`() {
        phoneTest {
            show { Import(Lang.EN, true) }
            val header = pinned().header!!
            val close = boundsOf("close")!!
            assertTrue(close.left < (PHONE_W / 4).dp && close.bottom <= header.bottom, "Close top left: $close")
        }
        pcTest {
            show { Import(Lang.EN, false) }
            val header = pinned().header!!
            val close = boundsOf("close")!!
            assertTrue(close.left > (PC_W / 2).dp && close.bottom <= header.bottom, "Close top right: $close")
            assertTrue(boundsOf("record")!!.left > close.left, "Record after Close")
        }
    }

    /** A bank's file name longer than the phone's header line holds (SPEC R16 Screen header); made up. */
    private val longName = "movimenti-conto-corrente-ordinario-famiglia-dal-1-al-31-dicembre-2026-esportazione.csv"

    // SPEC:R16 SPEC:R103
    @Test
    fun `a long file name is cut in the middle with an ellipsis, so the header keeps its height, the whole name still read by its semantics`() {
        // the bare frame's header at 100 %, on phone and PC, in both languages and themes; at 200 % nothing overflows and the header may grow
        checkScreen(FrameKind(null), dockGrows = true) { phone, lang -> Import(lang, phone, name = longName) }
        for (lang in Lang.entries) {
            val full = t(lang, "$longName · 1–14 December · 6 rows", "$longName · 1°–14 dicembre · 6 righe")
            val end = t(lang, ".csv · 1–14 December · 6 rows", ".csv · 1°–14 dicembre · 6 righe")
            phoneTest {
                show(lang = lang) { Import(lang, true, name = longName) }
                val h = pinned().header!!
                assertEquals(117.dp, h.bottom - h.top, "header height, $lang")
                // the line ends at the 16 dp margin, as the content's text does
                checkCutLine(full, "movim", end, (PHONE_W - 16).dp, "phone, $lang")
                assertTrue(onAllNodes(hasContentDescription(full)).fetchSemanticsNodes().isNotEmpty(), "$lang: the whole line read by its semantics")
            }
            // at 200 % the name is still cut, to as few lines as its shortest cut takes: a name never grows the header
            phoneTest {
                show(fontScale = 2f, lang = lang) { Import(lang, true, name = longName) }
                checkCutLine(full, "movim", end, (PHONE_W - 16).dp, "phone at 200 percent, $lang", lines = 2)
            }
            // on the PC the line stays clear of Close
            pcTest {
                show(lang = lang) { Import(lang, false, name = longName) }
                val line = boundsOf("header-line")!!
                assertTrue(line.right <= boundsOf("close")!!.left, "PC line before Close, $lang: $line")
            }
        }
    }

    // SPEC:R16 SPEC:R39
    @Test
    fun `a long store name in File the difference's line is cut in the middle, so the header keeps its height`() {
        val store = "Esselunga Supermercati Milano Viale Piave angolo Corso Venezia"
        val step = { m: StatementModel -> Screen.StatementStep(StatementStepKind.DIFFERENCE, m.view()!!.rows.first { it.row.description.startsWith("ESSELUNGA") }.key) }
        checkScreen(FrameKind(null)) { phone, lang -> Import(lang, phone, screen = step, store = store) }
        for (lang in Lang.entries) phoneTest {
            show(lang = lang) { Import(lang, true, screen = step, store = store) }
            val h = pinned().header!!
            assertEquals(117.dp, h.bottom - h.top, "header height, $lang")
            val end = t(lang, ", 9 Dec", ", 9 dic")
            checkCutLine(t(lang, "−€0.40 · $store$end", "−€0,40 · $store$end"), t(lang, "−€0.40 · Essel", "−€0,40 · Essel"), "Venezia$end", (PHONE_W - 16).dp, "phone, $lang")
        }
    }

    // SPEC:R26 SPEC:R16
    @Test
    fun `the same statement recorded already offers Nothing to record`() = phoneTest {
        val text = "Date,Description,Amount\n01/12/2026,AFFITTO DICEMBRE,-650.00\n"
        show { Import(Lang.EN, true, text = text) }
        onNodeWithTag("record").assertIsNotEnabled()
        for (s in listOf("Nothing to record", "1 recorded already", "1 Dec · Recorded already: tick only to record it again", "movimenti-dicembre.csv · 1 December · 1 row")) {
            assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // SPEC:R103 SPEC:R16
    @Test
    fun `a file with no bank rows is one page saying nothing was recorded, with Pick another file, a dialog on the PC`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Bank statement", "movimenti.pdf", "No bank rows found",
                "Tesoriere reads CSV statements with a date and an amount column, and OFX statements. Nothing was recorded.", "Pick another file")
            else listOf("Estratto conto", "Nessuna riga bancaria trovata", "Scegli un altro file")
        }) { phone, lang -> Import(lang, phone, text = "%PDF-1.4", name = "movimenti.pdf") }

    // SPEC:R40 SPEC:R37
    @Test
    fun `Pair by hand lists the receipts in range first, with the action naming the one picked`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Pair by hand", "FARMACIA CENTRALE · 9 Dec · −€12.00",
                "Receipts from 6 to 9 December whose total is within €0.50 come first; any receipt can be picked.",
                "Farmacia Centrale", "9 Dec · waiting", "−€12.00", "Pair with Farmacia Centrale, 9 Dec")
            else listOf("Abbina a mano", "Prima gli scontrini dal 6 al 9 dicembre con un totale entro €0,50; si può scegliere qualsiasi scontrino.",
                "9 dic · in attesa", "Abbina a Farmacia Centrale, 9 dic")
        }) { phone, lang ->
            Import(lang, phone, screen = { m -> Screen.StatementStep(StatementStepKind.PAIR_BY_HAND, m.view()!!.rows.first { it.row.description.startsWith("FARMACIA") }.key) })
        }

    // SPEC:R40
    @Test
    fun `Pair by hand with no receipt says so and has no action`() = phoneTest {
        val text = "Date,Description,Amount\n07/12/2026,ATM MILANO,-39.00\n"
        val d = profile(Lang.EN).let { it.copy(payments = it.payments.filter { p -> p.receiptId == null || p.bankKeys != null }) }
        val m = StatementModel(OpenedFile("m.csv", text.encodeToByteArray()), writer, data = { d }, waiting = { emptyList() }).also { runBlocking { it.read() } }
        val key = m.view()!!.rows.single().key
        show {
            StatementScreens(m, d, emptyMap(), Screen.StatementStep(StatementStepKind.PAIR_BY_HAND, key), today, true, Lang.EN, {}, {}, PlaceNav.NONE, {}, {}, { _, _ -> })
        }
        assertTrue(onAllNodes(hasText("No receipts to pair with.")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodes(hasText("ATM MILANO · 7 Dec · −€39.00")).fetchSemanticsNodes().isNotEmpty())
        assertNull(boundsOf("pair-confirm"))
    }

    @Composable
    private fun PairReview(lang: Lang, phone: Boolean) {
        val d = remember(lang) { profile(lang) }
        val r = remember(lang) {
            val m = statement(d, lang)
            val key = m.view()!!.rows.first { it.row.description.startsWith("FARMACIA") }.key
            ReceiptReviewModel(listOf(farmacia(lang)), writer, m.target(key)) { Fixture.receiptApp to d }
        }
        ReceiptReviewScreens(r, Fixture.receiptApp, d, Screen.ReceiptReview, today, phone, lang, go = {}, back = {}, nav = PlaceNav.NONE)
    }

    // SPEC:R40 SPEC:R16
    @Test
    fun `a waiting receipt's review opened from Pair by hand is titled Receipt, names the bank row and has no Later`() {
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Receipt", "To pair with FARMACIA CENTRALE, 9 Dec", "Wednesday 9 December", "Farmacia Centrale", "Record €12.00")
            else listOf("Scontrino", "Da abbinare a FARMACIA CENTRALE, 9 dic", "mercoledì 9 dicembre", "Registra €12,00")
        }) { phone, lang -> PairReview(lang, phone) }
        phoneTest {
            show { PairReview(Lang.EN, true) }
            assertNull(boundsOf("later"))
            onNodeWithTag("record").assertIsEnabled()
        }
        pcTest {
            show { PairReview(Lang.EN, false) }
            assertNull(boundsOf("later"))
        }
    }

    // SPEC:R119 SPEC:R40 (a pair that can no longer be recorded says so)
    @Test
    fun `a waiting receipt's review whose import was let go says the pair can no longer be recorded, Record off and Close on`() = phoneTest {
        val d = profile(Lang.EN)
        val m = statement(d, Lang.EN)
        val key = m.view()!!.rows.first { it.row.description.startsWith("FARMACIA") }.key
        val r = ReceiptReviewModel(listOf(farmacia(Lang.EN)), writer, m.target(key)) { Fixture.receiptApp to d }
        m.close()
        show { ReceiptReviewScreens(r, Fixture.receiptApp, d, Screen.ReceiptReview, today, true, Lang.EN, go = {}, back = {}, nav = PlaceNav.NONE) }
        assertTrue(onAllNodes(hasText("This pair can no longer be recorded.")).fetchSemanticsNodes().isNotEmpty())
        onNodeWithTag("record").assertIsNotEnabled()
        onNodeWithTag("close").assertIsEnabled()
    }

    /** The whole app on a fresh store, on the phone, whose file picker gives a statement; [generation] composes it anew, as an Activity recreated. */
    private fun appOn(block: suspend DesktopComposeUiTest.(AppModel, Nav, MutableState<Int>) -> Unit) {
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val file = OpenedFile("movimenti-dicembre.csv", "Date,Description,Amount\n07/12/2026,ATM MILANO,-39.00\n05/12/2026,BONIFICO DA M. ROSSI,40.00\n".encodeToByteArray())
        val platform = object : Platform by TestPlatform("en") {
            override suspend fun openFile(kind: FileKind) = file.takeIf { kind == FileKind.STATEMENT }
        }
        try {
            phoneTest {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 14))
                runBlocking {
                    repo.createProfile("Main", "p-1")
                    repo.update("p-1") { d -> d.copy(categories = listOf(Fixture.category("transport", "Transport"))) }
                }
                var n = 0
                val model = AppModel(repo, clock, { "m-${++n}" }, platform, appScope)
                val nav = Nav()
                val generation = mutableStateOf(0)
                setContent {
                    key(generation.value) {
                        CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) }
                    }
                }
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                block(model, nav, generation)
            }
        } finally {
            appScope.cancel()
        }
    }

    // SPEC:R16 SPEC:R26 SPEC:R107 (the import held above the Activity; back to This month after Record)
    @Test
    fun `Import opens the statement, a recreated screen keeps it, and Record goes back to This month`() = appOn { model, nav, generation ->
        waitForIdle()
        onNode(hasText("Import")).performClick()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.StatementImport }
        waitForIdle()
        val m = model.statement.value!!
        m.file(m.view()!!.rows.first { it.row.description.startsWith("ATM") }.key, "transport")
        generation.value++
        waitForIdle()
        assertTrue(model.statement.value === m, "the import is kept above the screen")
        assertEquals(Screen.StatementImport, nav.current)
        onNodeWithTag("record").assertIsEnabled()
        onNodeWithTag("record").performClick()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        model.awaitWrites()
        assertEquals(1, model.state.value.profile!!.payments.size)
        waitForIdle()
        // the import is let go by an effect on the way back: waited for, not assumed after one idle
        waitUntil(timeoutMillis = 5_000) { model.statement.value == null }
    }

    // SPEC:R16 SPEC:R26 (closing asks nothing; never shown with no import open)
    @Test
    fun `the back gesture leaves the import with nothing recorded, and the import with none open goes back to This month`() = appOn { model, nav, _ ->
        waitForIdle()
        onNode(hasText("Import")).performClick()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.StatementImport }
        assertTrue(nav.systemBack())
        waitForIdle()
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        waitUntil(timeoutMillis = 5_000) { model.statement.value == null }
        assertTrue(model.state.value.profile!!.payments.isEmpty())
        nav.go(Screen.StatementImport)
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
    }

    // SPEC:R16 SPEC:R26 (the stack is then the one drawn last, so nothing drawn says the import was ever open)
    @Test
    fun `the back gesture before the import is drawn once lets the statement go too`() = appOn { model, nav, _ ->
        waitForIdle()
        model.openStatement { nav.go(Screen.StatementImport) }
        // no frame is drawn while this thread waits
        runBlocking { withTimeout(5_000) { model.statementReading.first { !it } } }
        assertEquals(Screen.StatementImport, nav.current)
        assertNotNull(model.statement.value)
        assertTrue(nav.systemBack())
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        waitUntil(timeoutMillis = 5_000) { model.statement.value == null }
    }
}
