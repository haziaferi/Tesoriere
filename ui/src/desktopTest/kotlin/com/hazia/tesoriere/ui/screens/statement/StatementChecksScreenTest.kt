package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.receipts.ReceiptSettings
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.entry.withNames
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.state.StatementStep
import com.hazia.tesoriere.ui.state.StatementStepKind
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.hazia.tesoriere.payments.BankKeys
import com.hazia.tesoriere.statements.KeptAccount
import com.hazia.tesoriere.statements.KeptSetAside
import com.hazia.tesoriere.statements.SetAsideReason

/**
 * The statement checks' screens (SPEC R16 Statement import, R107, R150-R154; the fifth set of mockups, Task 17c)
 * on the mockups' sample Profile. Both statements are the mockups' own, invented: `conto-dicembre.csv`, a balance
 * column and no account number, and `estratto-novembre.csv`, an IBAN above its header and a balance column that
 * breaks at ATM MILANO by 10.00.
 */
@OptIn(ExperimentalTestApi::class)
class StatementChecksScreenTest {
    private val today = MockupData.today
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val writer = AppModel(null, TestClock(today), run { var n = 0; { "new-${++n}" } }, TestPlatform(), scope)

    @AfterTest
    fun done() = scope.cancel()

    private fun t(lang: Lang, en: String, it: String) = if (lang == Lang.EN) en else it

    /**
     * The mockups' Profile with no payment logged by hand but Bar Centrale's 1.20 of 10 December under Eating out
     * (R153), a Cash goal holding 20.00 (R107), and the rent's row recorded already.
     */
    private fun profile(lang: Lang): ProfileData = MockupData.profile.withNames(lang).let { d ->
        d.copy(
            payments = d.payments.filter { it.receiptId != null || it.bankKeys != null } +
                MockupData.pay("bar-1", LocalDate(2026, 12, 10), "1.20", "Bar Centrale", Part("eating", cents("1.20"))),
            goals = d.goals + Fixture.goal("cash", t(lang, "Cash", "Contanti"), saved = "20.00"),
            importState = d.importState.copy(importedKeys = listOf("syn:2026-12-01|-650.00|affitto dicembre")),
            receiptSettings = ReceiptSettings(d.profileId, "folder-1"),
        )
    }

    /** `conto-dicembre.csv`: a balance column and no account number; its balances add up. */
    private val december = """Data;Descrizione;Importo;Saldo
12/12/2026;BAR CENTRALE;-1,20;1.127,80
11/12/2026;GIROCONTO;-500,00;1.129,00
10/12/2026;PRELIEVO BANCOMAT;-100,00;1.629,00
09/12/2026;BONIFICO DA M. ROSSI;40,00;1.729,00
08/12/2026;FARMACIA CENTRALE;-12,00;1.689,00
07/12/2026;ATM MILANO;-39,00;1.701,00
01/12/2026;AFFITTO DICEMBRE;-650,00;1.740,00
"""

    private fun statement(d: ProfileData, text: String, name: String, prepare: (StatementModel) -> Unit): StatementModel =
        StatementModel(OpenedFile(name, text.encodeToByteArray()), writer, data = { d }, waiting = { emptyList() }).also { m ->
            runBlocking { m.read() }
            if (m.step == StatementStep.REVIEW) prepare(m)
        }

    private fun StatementModel.k(text: String) = view()!!.rows.first { it.row.description.startsWith(text) }.key

    /** The December statement filed as the mockups draw it: Farmacia under Health, ATM under Transport. */
    private fun filed(m: StatementModel) {
        m.file(m.k("FARMACIA"), "health")
        m.file(m.k("ATM"), "transport")
    }

    @Composable
    private fun Import(lang: Lang, phone: Boolean, text: String = december, name: String = "conto-dicembre.csv",
                       screen: (StatementModel) -> Screen = { Screen.StatementImport }, prepare: (StatementModel) -> Unit = ::filed,
                       data: (Lang) -> ProfileData = ::profile) {
        val d = remember(lang) { data(lang) }
        val m = remember(lang, text) { statement(d, text, name, prepare) }
        StatementScreens(m, d, emptyMap(), screen(m), today, phone, lang, go = {}, back = {}, nav = PlaceNav.NONE,
            behind = { PcFrame("x", null, {}, Place.THIS_MONTH, {}, {}) {} }, pickAnother = {}, openWaiting = { _, _ -> }, waiting = emptyList())
    }

    /** PRELIEVO filed too, and GIROCONTO left unticked (R154). */
    private fun giroOpen(m: StatementModel) {
        filed(m)
        m.file(m.k("PRELIEVO"), "household")
        m.tick(m.k("GIROCONTO"), false)
    }

    private fun giroAside(m: StatementModel) {
        giroOpen(m)
        m.setAside(m.k("GIROCONTO"), SetAsideReason.BETWEEN_OWN_ACCOUNTS, null)
    }

    // --- R154: a row left unticked is set aside with a reason ---

    // SPEC:R16 SPEC:R154 SPEC:R107
    @Test
    fun `GIROCONTO left unticked with no reason keeps Record off with the note above it, as statement-set-aside draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("GIROCONTO", "11 Dec · Left unticked", "Why is it left out?",
                "1 row left unticked needs a reason before this can be recorded.", "Record 4 rows: €151.00 out, €40.00 in")
            else listOf("11 dic · Non spuntata", "Perché resta fuori?", "1 riga non spuntata ha bisogno di un motivo prima di registrare.",
                "Registra 4 righe: €151,00 escono, €40,00 entrano")
        }) { phone, lang -> Import(lang, phone, prepare = ::giroOpen) }
        val m = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::giroOpen)
        val v = m.view()!!
        assertFalse(v.canRecord)
        assertEquals(1, v.leftUnticked)
    }

    // SPEC:R16 SPEC:R154
    @Test
    fun `Why is it left out offers the four reasons, as statement-set-aside-reason draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Why is it left out?", "GIROCONTO · 11 Dec · −€500.00",
                "A row set aside moves no money. Its reason is kept, and the row comes back set aside on a later statement.",
                "Between my own accounts", "To or from another account of yours", "Not mine", "Someone else’s, on a shared account",
                "Already counted", "You recorded it another way", "Other", "Anything else, with a note")
            else listOf("Perché resta fuori?", "GIROCONTO · 11 dic · −€500,00", "Tra i miei conti", "Da o verso un altro tuo conto", "Non è mia",
                "Di un’altra persona, su un conto condiviso", "Già contata", "L’hai registrata in un altro modo", "Altro", "Qualsiasi altra cosa, con una nota")
        }) { phone, lang -> Import(lang, phone, prepare = ::giroOpen, screen = { m -> Screen.StatementStep(StatementStepKind.REASON, m.k("GIROCONTO")) }) }

    // SPEC:R16 SPEC:R154
    @Test
    fun `Other asks a note before Set aside, as statement-set-aside-note draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Other", "Anything else, with a note", "Note", "Set aside €500.00")
            else listOf("Altro", "Qualsiasi altra cosa, con una nota", "Nota", "Escludi €500,00")
        }) { phone, lang ->
            Import(lang, phone, prepare = { m -> giroOpen(m); m.setAside(m.k("GIROCONTO"), SetAsideReason.OTHER, null) },
                screen = { m -> Screen.StatementStep(StatementStepKind.REASON, m.k("GIROCONTO")) })
        }

    // SPEC:R16 SPEC:R154 SPEC:R107
    @Test
    fun `set aside as between my own accounts, Record is on and names the money set aside`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("11 Dec · Set aside", "Between my own accounts", "Record 4 rows: €151.00 out, €40.00 in, €500.00 set aside")
            else listOf("11 dic · Esclusa", "Tra i miei conti", "Registra 4 righe: €151,00 escono, €40,00 entrano, €500,00 esclusi")
        }) { phone, lang -> Import(lang, phone, prepare = ::giroAside) }
        val v = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::giroAside).view()!!
        assertTrue(v.canRecord)
        assertEquals(cents("500.00"), v.moneySetAside)
        assertEquals(1, v.setAside)
        pcTest {
            show { Import(Lang.EN, false, prepare = ::giroAside) }
            for (s in listOf("Set aside", "€500.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    /** `conto-settimana.csv`: a later export overlapping the December one, GIROCONTO set aside by it. */
    private val week = """Data;Descrizione;Importo;Saldo
12/12/2026;BAR CENTRALE;-1,20;1.127,80
11/12/2026;GIROCONTO;-500,00;1.129,00
09/12/2026;BONIFICO DA M. ROSSI;40,00;1.729,00
07/12/2026;ATM MILANO;-39,00;1.701,00
"""

    private fun afterDecember(lang: Lang): ProfileData = profile(lang).let { d ->
        d.copy(importState = d.importState.copy(
            importedKeys = listOf("syn:2026-12-12|-1.20|bar centrale", "syn:2026-12-09|40.00|bonifico da m. rossi", "syn:2026-12-07|-39.00|atm milano"),
            setAside = listOf(KeptSetAside(BankKeys(null, "syn:2026-12-11|-500.00|giroconto"), SetAsideReason.BETWEEN_OWN_ACCOUNTS)),
        ))
    }

    // SPEC:R16 SPEC:R154 SPEC:R26
    @Test
    fun `a row set aside before arrives set aside, its reason kept, unticked, as statement-set-aside-before draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("conto-settimana.csv · 7–12 December · 4 rows", "11 Dec · Set aside before: tick to record it", "Between my own accounts",
                "Nothing to record")
            else listOf("11 dic · Esclusa in precedenza: spunta per registrarla", "Tra i miei conti", "Niente da registrare")
        }) { phone, lang ->
            val d = remember(lang) { afterDecember(lang) }
            val m = remember(lang) { statement(d, week, "conto-settimana.csv") {} }
            StatementScreens(m, d, emptyMap(), Screen.StatementImport, today, phone, lang, go = {}, back = {}, nav = PlaceNav.NONE,
                behind = {}, pickAnother = {}, openWaiting = { _, _ -> })
        }
    }

    // SPEC:R154 SPEC:R118
    @Test
    fun `turning a suggestion down leaves the row ticked, so no row is unticked without a reason while Record is on`() {
        val m = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::filed)
        val k = m.k("BAR")
        m.notThis(k)
        val r = m.view()!!.rows.first { it.key == k }
        assertTrue(r.ticked)
        assertEquals(0, m.view()!!.leftUnticked)
    }

    // --- R150, R151, R152: the statement's balances and bank account ---

    /** `estratto-novembre.csv`: an IBAN above its header and a balance column that breaks at ATM MILANO by 10.00. */
    private val november = """Estratto conto
IBAN: IT60 X054 2811 1010 0000 0123 456
Data;Descrizione;Importo;Saldo
27/11/2026;TIM S.P.A.;-29,90;961,90
18/11/2026;BONIFICO DA M. ROSSI;60,00;991,80
06/11/2026;ATM MILANO;-3,50;931,80
04/11/2026;FARMACIA CENTRALE;-42,30;945,30
03/11/2026;COOP VIA ROMA 0412;-12,40;987,60
"""

    private fun nFiled(m: StatementModel) {
        m.file(m.k("COOP"), "groceries")
        m.file(m.k("FARMACIA"), "health")
        m.file(m.k("ATM"), "transport")
    }

    /** The Profile with the phone bill of 29.90 due on the 27th, whose row TIM S.P.A. arrives as a recurring expense paid already. */
    private fun withTim(lang: Lang): ProfileData = profile(lang).let { d ->
        d.copy(recurringExpenses = d.recurringExpenses + Fixture.recurring("tim", "29.90", com.hazia.tesoriere.model.Cadence.MONTHLY,
            LocalDate(2026, 1, 27), LocalDate(2026, 12, 27), name = "TIM", categoryId = "household"))
    }

    private fun atm(m: StatementModel) = m.breaks.first { it.row.description == "ATM MILANO" }.id

    private fun nAdded(m: StatementModel) {
        nFiled(m)
        m.addMissing(atm(m), LocalDate(2026, 11, 6), -cents("10.00"), "Parcheggio Duomo", "transport")
    }

    private fun nAside(m: StatementModel) {
        nFiled(m)
        m.setAsideBreak(atm(m), "Export cut short")
    }

    @Composable
    private fun November(lang: Lang, phone: Boolean, prepare: (StatementModel) -> Unit = ::nFiled, screen: (StatementModel) -> Screen = { Screen.StatementImport }) =
        Import(lang, phone, november, "estratto-novembre.csv", screen, prepare, ::withTim)

    // SPEC:R16 SPEC:R150 SPEC:R151
    @Test
    fun `the balances break at ATM MILANO by 10_00 and keep Record off, as statement-balance-break draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("The balances break here",
                "After this row the file says €931.80; its rows make €941.80. €10.00 went out that the file does not list.",
                "Add the missing row", "Set aside as file incomplete",
                "The balances break at ATM MILANO by €10.00: add the missing row or set it aside first.", "Record 4 rows: €58.20 out, €60.00 in")
            else listOf("Qui i saldi non tornano", "Dopo questa riga il file dice €931,80; le sue righe fanno €941,80. Sono usciti €10,00 che il file non elenca.",
                "Aggiungi la riga mancante", "Escludi come file incompleto",
                "Ad ATM MILANO i saldi non tornano per €10,00: aggiungi la riga mancante o escludila prima.", "Registra 4 righe: €58,20 escono, €60,00 entrano")
        }) { phone, lang -> November(lang, phone) }
        val v = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nFiled).view()!!
        assertFalse(v.canRecord)
        assertFalse(v.checks.askAccount, "the IBAN above the header names the account")
        assertEquals(cents("10.00"), v.checks.difference)
        pcTest {
            show { November(Lang.EN, false) }
            assertTrue(onAllNodes(hasText("Difference in the file")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `Add the missing row asks its day, long, its payee and category at the break, as missing-row draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Add the missing row", "Where the balances break, at ATM MILANO, 6 Nov", "−€10.00", "Day", "Friday 6 November", "Payee", "File under",
                "Marked as added by hand. When its bank row comes in a later statement, it is offered as its pair.", "Add this row")
            else listOf("Aggiungi la riga mancante", "Dove i saldi non tornano, ad ATM MILANO, 6 nov", "Giorno", "venerdì 6 novembre", "Beneficiario", "Archivia in",
                "Segnata come aggiunta a mano. Quando la sua riga bancaria arriva in un estratto successivo, viene proposta come abbinamento.", "Aggiungi questa riga")
        }) { phone, lang -> November(lang, phone, screen = { m -> Screen.StatementStep(StatementStepKind.MISSING, m.k("ATM")) }) }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `with the row added by hand the file adds up and Record names five rows, as statement-missing-added draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Parcheggio Duomo", "6 Nov · Added by hand · to record", "Remove", "Transport", "Record 5 rows: €68.20 out, €60.00 in")
            else listOf("Parcheggio Duomo", "6 nov · Aggiunta a mano · da registrare", "Rimuovi", "Trasporti", "Registra 5 righe: €68,20 escono, €60,00 entrano")
        }) { phone, lang -> November(lang, phone, ::nAdded) }
        val v = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAdded).view()!!
        assertTrue(v.canRecord)
        assertEquals(1, v.checks.added)
        assertEquals(0L, v.checks.difference)
    }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `Remove on the added row takes it out and brings the break back, and its category stays a live field`() {
        val m = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAdded)
        m.fileAdded(m.view()!!.checks.breaks.single().added.single().key, "health")
        assertEquals("health", m.view()!!.checks.breaks.single().added.single().categoryId)
        pcTest {
            show { November(Lang.EN, false, ::nAdded) }
            assertTrue(onAllNodesWithTag("added-category").fetchSemanticsNodes().isNotEmpty())
            onNodeWithTag("added-remove").performClick()
            waitForIdle()
            assertTrue(onAllNodesWithTag("added-row").fetchSemanticsNodes().isEmpty(), "the added row is gone")
            assertTrue(onAllNodesWithTag("break").fetchSemanticsNodes().isNotEmpty(), "the break is back")
        }
        m.removeAdded(m.view()!!.checks.breaks.single().added.single().key)
        val v = m.view()!!
        assertTrue(v.checks.breaks.single().added.isEmpty())
        assertTrue(v.checks.breaks.single().open, "the break is back")
        assertEquals(cents("10.00"), v.checks.difference)
        assertFalse(v.canRecord)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.CLOSED, m.close(), "nothing typed is left")
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `the added row's category opens the category picker on its own line, under the row's own key`() {
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Parcheggio Duomo · 6 Nov · −€10.00", "Transport") else listOf("Parcheggio Duomo · 6 nov · −€10,00", "Trasporti")
        }) { phone, lang ->
            November(lang, phone, ::nAdded, screen = { m -> Screen.StatementStep(StatementStepKind.ADDED_CATEGORY, m.view()!!.checks.breaks.single().added.single().key) })
        }
        // tapped on the import, the field opens the step under the added row's own key, and a pick files that row
        val d = withTim(Lang.EN)
        val m = statement(d, november, "estratto-novembre.csv", ::nAdded)
        var opened: Screen? = null
        phoneTest {
            show {
                var screen by remember { mutableStateOf<Screen>(Screen.StatementImport) }
                StatementScreens(m, d, emptyMap(), screen, today, true, Lang.EN, go = { screen = it; opened = it }, back = { screen = Screen.StatementImport },
                    nav = PlaceNav.NONE, behind = {}, pickAnother = {}, openWaiting = { _, _ -> })
            }
            onNodeWithTag("added-category").performClick()
            waitForIdle()
            assertTrue(onAllNodes(hasText("Parcheggio Duomo · 6 Nov · −€10.00")).fetchSemanticsNodes().isNotEmpty())
            onAllNodes(hasText("Health"))[0].performClick()
            waitForIdle()
        }
        val key = m.view()!!.checks.breaks.single().added.single().key
        assertTrue(key.startsWith("added:"))
        assertEquals(Screen.StatementStep(StatementStepKind.ADDED_CATEGORY, key), opened)
        assertEquals("health", m.view()!!.checks.breaks.single().added.single().categoryId)
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `the added row's Payee opens Add payment's payee picker, the payees used before under what is typed`() = pcTest {
        show { November(Lang.EN, false, screen = { m -> Screen.StatementStep(StatementStepKind.MISSING, m.k("ATM")) }) }
        onNodeWithTag("missing-payee").performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Who was paid")).fetchSemanticsNodes().isNotEmpty())
        onNodeWithTag("payee-text").performTextInput("Bar")
        waitForIdle()
        for (s in listOf("Used before", "Bar Centrale", "Eating out · last on 10 December")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        onAllNodes(hasText("Bar Centrale"))[0].performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Bar Centrale")).fetchSemanticsNodes().isNotEmpty(), "back on the form, the payee picked")
        assertTrue(onAllNodes(hasText("Add this row")).fetchSemanticsNodes().isNotEmpty())
    }

    // SPEC:R16 SPEC:R150 SPEC:R154
    @Test
    fun `File incomplete asks a note before the 10_00 is set aside, as file-incomplete draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("File incomplete", "€10.00 missing at ATM MILANO, 6 Nov",
                "The €10.00 is kept with this statement as missing from the file. It moves no money.", "Note", "Set aside €10.00")
            else listOf("File incompleto", "€10,00 mancanti ad ATM MILANO, 6 nov",
                "I €10,00 restano con questo estratto come mancanti dal file. Non spostano denaro.", "Nota", "Escludi €10,00")
        }) { phone, lang -> November(lang, phone, screen = { m -> Screen.StatementStep(StatementStepKind.INCOMPLETE, m.k("ATM")) }) }

    // SPEC:R16 SPEC:R150 SPEC:R154
    @Test
    fun `the 10_00 set aside as file incomplete turns Record on and names it, as statement-file-incomplete draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            // the note shown as typed, as Other's
            if (lang == Lang.EN) listOf("€10.00 missing here, set aside as file incomplete: Export cut short", "Remove",
                "Record 4 rows: €58.20 out, €60.00 in, €10.00 set aside")
            else listOf("€10,00 mancanti qui, esclusi come file incompleto: Export cut short", "Rimuovi",
                "Registra 4 righe: €58,20 escono, €60,00 entrano, €10,00 esclusi")
        }) { phone, lang -> November(lang, phone, ::nAside) }
        assertTrue(statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAside).view()!!.canRecord)
    }

    private fun withAccounts(lang: Lang): ProfileData = profile(lang).let { d ->
        d.copy(importState = d.importState.copy(accounts = listOf(
            KeptAccount(t(lang, "Current account", "Conto corrente"), null, cents("2400.00"), LocalDate(2026, 11, 30)),
            KeptAccount(t(lang, "Joint account", "Conto cointestato"), null, cents("310.00"), LocalDate(2026, 10, 31)),
        )))
    }

    // SPEC:R16 SPEC:R151
    @Test
    fun `a file with balances and no account number asks which bank account it is, Record on, as statement-account draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Which bank account is this?",
                "The file gives balances but no account number. Files with the same columns will be matched to your answer.",
                "Current account", "Last statement to 30 Nov, €2,400.00", "Joint account", "Last statement to 31 Oct, €310.00", "New bank account",
                "Record 4 rows: €151.00 out, €40.00 in, €500.00 set aside")
            else listOf("Di quale conto bancario è?", "Ultimo estratto al 30 nov, €2.400,00", "Ultimo estratto al 31 ott, €310,00", "Nuovo conto bancario",
                "Registra 4 righe: €151,00 escono, €40,00 entrano, €500,00 esclusi")
        }) { phone, lang -> Import(lang, phone, prepare = ::giroAside, data = ::withAccounts) }
        val v = statement(withAccounts(Lang.EN), december, "conto-dicembre.csv", ::giroAside).view()!!
        assertTrue(v.checks.askAccount)
        assertTrue(v.canRecord, "unanswered, nothing is compared or kept, and Record stays on")
    }

    private fun current(m: StatementModel) {
        giroAside(m)
        m.nameAccount("Current account")
    }

    // SPEC:R16 SPEC:R150 SPEC:R151
    @Test
    fun `named Current account, the 10_00 since its last statement is a note to dismiss, Record on, as statement-between draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Change",
                "The last statement of Current account ended on 30 Nov at €2,400.00; this one starts from €2,390.00, €10.00 less. Payments you logged by hand may explain it.",
                "Dismiss")
            else listOf("Cambia",
                "L’ultimo estratto di Current account finiva il 30 nov a €2.400,00; questo parte da €2.390,00, €10,00 in meno. I pagamenti inseriti a mano possono spiegarlo.",
                "Ignora")
        }) { phone, lang -> Import(lang, phone, prepare = ::current, data = { withAccounts(Lang.EN) }) }
        val m = statement(withAccounts(Lang.EN), december, "conto-dicembre.csv", ::current)
        assertEquals(-cents("10.00"), m.view()!!.checks.sinceLast!!.difference)
        assertTrue(m.view()!!.canRecord)
        assertFalse(m.view()!!.checks.askAccount)
        m.dismissNote()
        assertEquals(null, m.view()!!.checks.sinceLast)
    }

    // SPEC:R16 SPEC:R151
    @Test
    fun `New bank account asks its name, as statement-account-new draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("New bank account", "conto-dicembre.csv", "Name", "Shown only in Tesoriere. Its closing balance is kept to check the next statement.", "Use this name")
            else listOf("Nuovo conto bancario", "Nome", "Si vede solo in Tesoriere. Il saldo finale viene conservato per controllare il prossimo estratto.", "Usa questo nome")
        }) { phone, lang -> Import(lang, phone, screen = { Screen.StatementStep(StatementStepKind.ACCOUNT, "") }) }

    // SPEC:R16 SPEC:R150
    @Test
    fun `a file that gives no balance says so in one line, as statement-no-balance draws it`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "This file gives no balance, so its rows are not checked against one.", "Questo file non dà saldi, quindi le righe non vengono controllate."))
        }) { phone, lang ->
            Import(lang, phone, "Data;Descrizione;Importo\n08/12/2026;FARMACIA CENTRALE;-12,00\n07/12/2026;ATM MILANO;-39,00\n", "movimenti-dicembre.csv")
        }

    // --- R107: an outflow moved into a Goal, as cash to spend later ---

    private fun intoCash(m: StatementModel) {
        giroAside(m)
        m.moveIntoGoal(m.k("PRELIEVO"), "cash")
        m.nameAccount("Current account")
    }

    // SPEC:R16 SPEC:R107 SPEC:R54
    @Test
    fun `File under offers the goals after the categories, as pick-target draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("File under", "PRELIEVO BANCOMAT · 10 Dec · −€100.00", "Or move it into a goal, to spend later", "Cash",
                "€20.00 held · counts in no spending now")
            else listOf("Archivia in", "PRELIEVO BANCOMAT · 10 dic · −€100,00", "Oppure spostalo in un obiettivo, da spendere poi", "Contanti",
                "€20,00 messi da parte · non contano nella spesa ora")
        }) { phone, lang -> Import(lang, phone, prepare = ::intoCash, screen = { m -> Screen.StatementStep(StatementStepKind.CATEGORY, m.k("PRELIEVO")) }) }

    // SPEC:R16 SPEC:R107
    @Test
    fun `PRELIEVO moved into Cash counts in Record's money out, with its own line, as statement-goal draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Into Cash, to spend later", "Record 4 rows: €151.00 out, €40.00 in, €500.00 set aside")
            else listOf("In Contanti, da spendere poi", "Registra 4 righe: €151,00 escono, €40,00 entrano, €500,00 esclusi")
        }) { phone, lang -> Import(lang, phone, prepare = ::intoCash) }
        val v = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::intoCash).view()!!
        assertTrue(v.canRecord)
        assertEquals(cents("100.00"), v.movedIntoGoals)
        pcTest {
            show { Import(Lang.EN, false, prepare = ::intoCash) }
            for (s in listOf("Of it, moved into goals", "€100.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // --- R16: Close with typed work warns first, with R33's dialog ---

    // SPEC:R16 SPEC:R33 SPEC:R152
    @Test
    fun `Close with a row added by hand asks first, as statement-close-typed draws it, and with nothing typed asks nothing`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Close this statement?", "Your change here will be lost: 1 row added by hand.", "Close and lose the changes")
            else listOf("Chiudere questo estratto?", "La modifica andrà persa: 1 riga aggiunta a mano.", "Chiudi e perdi le modifiche")
        }) { phone, lang -> November(lang, phone, { m -> nAdded(m); m.close() }) }
        val typed = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAdded)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.ASK, typed.close())
        assertFalse(typed.done)
        assertTrue(typed.hasChanges)
        typed.stay()
        assertFalse(typed.done)
        typed.close()
        typed.discardAndClose()
        assertTrue(typed.done)
        val plain = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::filed)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.CLOSED, plain.close())
        assertTrue(plain.done)
    }

    // SPEC:R16 SPEC:R33 SPEC:R152
    @Test
    fun `leaving through the rail with a row added by hand asks first, and Close and lose the changes goes where the rail was tapped`() {
        val typed = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAdded)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.ASK, typed.close(Screen.Settings))
        assertEquals(Screen.Settings, typed.exitTo)
        typed.stay()
        assertEquals(null, typed.exitTo, "staying forgets the place tapped")
        typed.close(Screen.AtPlace(Place.PLAN))
        typed.discardAndClose()
        assertTrue(typed.done)
        assertEquals(Screen.AtPlace(Place.PLAN), typed.exitTo)
    }

    // SPEC:R151 SPEC:R16
    @Test
    fun `the account line shows whenever the statement has an account, with no note from a previous statement`() {
        val m = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nFiled)
        assertEquals(null, m.view()!!.checks.sinceLast)
        pcTest {
            show { November(Lang.EN, false) }
            assertTrue(onAllNodes(hasText("Bank account: IT60X0542811101000000123456")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodesWithTag("account-change").fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodesWithTag("between-note").fetchSemanticsNodes().isEmpty())
        }
    }

    // SPEC:R154 SPEC:R107
    @Test
    fun `a review whose only change is a new reason on a row set aside before can be recorded`() {
        // the week's rows with no balance column, so no break keeps Record off
        val plainWeek = week.lines().joinToString("\n") { it.substringBeforeLast(';') }
        val m = statement(afterDecember(Lang.EN), plainWeek, "conto-settimana.csv") {}
        assertFalse(m.view()!!.canRecord, "nothing changed, nothing to record")
        m.setAside(m.k("GIROCONTO"), SetAsideReason.NOT_MINE, null)
        assertTrue(m.view()!!.canRecord)
    }

    // SPEC:R40 SPEC:R153 SPEC:R138
    @Test
    fun `Pair by hand's Logged by you leaves out a payment that stands for a row the import keeps`() {
        val d = profile(Lang.EN).let {
            it.copy(
                payments = it.payments + MockupData.pay("sf-1", LocalDate(2026, 12, 2), "5.00", "Edicola Duomo", Part("household", cents("5.00"))),
                importState = it.importState.copy(importedKeys = it.importState.importedKeys + "syn:2026-12-02|-5.00|edicola duomo"),
            )
        }
        val m = statement(d, december, "conto-dicembre.csv", ::filed)
        val ids = m.handChoices(m.k("FARMACIA"), emptyList()).map { it.id }
        assertTrue("p:bar-1" in ids)
        assertFalse("p:sf-1" in ids, "a Sci-Fin import's payment stands for its kept row")
    }

    /** `estratto-novembre.csv` with its last balance 951.80: 10.00 came in at ATM MILANO that the file does not list. */
    private val novemberIn = november.replace("06/11/2026;ATM MILANO;-3,50;931,80", "06/11/2026;ATM MILANO;-3,50;951,80")
        .replace("18/11/2026;BONIFICO DA M. ROSSI;60,00;991,80", "18/11/2026;BONIFICO DA M. ROSSI;60,00;1.011,80")
        .replace("27/11/2026;TIM S.P.A.;-29,90;961,90", "27/11/2026;TIM S.P.A.;-29,90;981,90")

    // SPEC:R152 SPEC:R107 SPEC:R16
    @Test
    fun `money in missing at a break is added with no category, to Savings, and its day is picked between the rows around the break`() {
        val m = statement(withTim(Lang.EN), novemberIn, "estratto-novembre.csv", ::nFiled)
        val b = m.view()!!.checks.breaks.single()
        assertEquals(cents("10.00"), b.missing)
        assertEquals(LocalDate(2026, 11, 4), b.from)
        pcTest {
            show { Import(Lang.EN, false, novemberIn, "estratto-novembre.csv", { mm -> Screen.StatementStep(StatementStepKind.MISSING, mm.k("ATM")) }, ::nFiled, ::withTim) }
            assertTrue(onAllNodes(hasText("File under")).fetchSemanticsNodes().isEmpty(), "money in is filed under no category")
            assertTrue(onAllNodes(hasText("Money in, to Savings, not income")).fetchSemanticsNodes().isNotEmpty(), "and goes to Savings, as statement-missing-row-in says")
            onNodeWithTag("missing-day").performClick()
            waitForIdle()
            assertTrue(onAllNodesWithTag("day-3").fetchSemanticsNodes().isEmpty(), "before the row ahead of the break")
            assertTrue(onAllNodesWithTag("day-4").fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodesWithTag("day-6").fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodesWithTag("day-7").fetchSemanticsNodes().isEmpty(), "after the break's own row")
        }
        m.addMissing(atm(m), LocalDate(2026, 11, 5), cents("10.00"), "Versamento", null)
        val v = m.view()!!
        assertTrue(v.canRecord)
        assertEquals(cents("70.00"), v.moneyIn)
        assertEquals(0L, v.checks.difference)
    }

    // SPEC:R152 SPEC:R153
    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test
    fun `money in added by hand before is suggested as its bank row's pair, in the box of a payment logged by you`() {
        val d = profile(Lang.EN).let {
            it.copy(transactions = it.transactions + com.hazia.tesoriere.model.Transaction(
                "in-1", it.profileId, LocalDate(2026, 12, 8), kotlin.time.Instant.fromEpochMilliseconds(0), "Versamento", cents("40.00"),
                "savings", "Savings", addedFrom = LocalDate(2026, 12, 7),
            ))
        }
        val m = statement(d, december, "conto-dicembre.csv", ::filed)
        val r = m.view()!!.rows.first { it.row.description.startsWith("BONIFICO") }
        assertEquals(com.hazia.tesoriere.ui.state.RowLook.PAIR_SUGGESTED, r.look)
        assertEquals("in-1", r.box!!.paymentId)
        assertTrue(r.box!!.canPair)
        assertEquals(cents("40.00"), -r.box!!.total)
    }

    // --- R153: a payment logged by hand suggested as its bank row's pair ---

    // SPEC:R16 SPEC:R153
    @Test
    fun `a payment logged by hand is suggested under its row as a payment logged by you, as statement-pair-logged draws it`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("BAR CENTRALE", "12 Dec · Pair suggested", "Suggested payment, logged by you", "Bar Centrale, 10 Dec",
                "Eating out · pairing makes them one payment", "Not this", "Pair")
            else listOf("12 dic · Abbinamento suggerito", "Pagamento suggerito, inserito da te", "Bar Centrale, 10 dic",
                "Ristoranti · abbinarli ne fa un solo pagamento", "Non questo", "Abbina")
        }) { phone, lang -> Import(lang, phone) }

    // SPEC:R16 SPEC:R40 SPEC:R153
    @Test
    fun `Pair by hand lists the payments logged by you first, near the row's day first, then the receipts, as pair-by-hand-logged draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Pair by hand", "Those near this row’s day come first; any of them can be picked.", "Logged by you",
                "Bar Centrale", "10 Dec · Eating out", "−€1.20", "Pair with Bar Centrale, 10 Dec")
            else listOf("Abbina a mano", "Prima quelli vicini al giorno della riga; se ne può scegliere uno qualsiasi.", "Inseriti da te",
                "10 dic · Ristoranti", "Abbina a Bar Centrale, 10 dic")
        }) { phone, lang ->
            Import(lang, phone, screen = { m -> Screen.StatementStep(StatementStepKind.PAIR_BY_HAND, m.k("FARMACIA")) })
        }

    // SPEC:R40 SPEC:R153
    @Test
    fun `with a receipt recorded too, Pair by hand heads the receipts apart`() {
        val d = profile(Lang.EN).let { it.copy(payments = it.payments + MockupData.pay("farm-r", LocalDate(2026, 12, 2), "12.40", "Farmacia Centrale", Part("health", cents("12.40")), receipt = "r-farm")) }
        val m = statement(d, december, "conto-dicembre.csv", ::filed)
        val choices = m.handChoices(m.k("FARMACIA"), emptyList())
        assertEquals(listOf("p:bar-1", "p:coop", "p:farm-r"), choices.map { it.id }, "logged by you first, then the receipts, newest first")
        pcTest {
            show { StatementScreens(m, d, emptyMap(), Screen.StatementStep(StatementStepKind.PAIR_BY_HAND, m.k("FARMACIA")), today, false, Lang.EN, {}, {}, PlaceNav.NONE, {}, {}, { _, _ -> }) }
            for (s in listOf("Logged by you", "Receipts", "2 Dec · recorded", "−€12.40")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // --- the owner's answers to the open decisions ---

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `money in missing at a break says it came in, as statement-break-in draws it`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "After this row the file says €951.80; its rows make €941.80. €10.00 came in that the file does not list.",
                "Dopo questa riga il file dice €951,80; le sue righe fanno €941,80. Sono entrati €10,00 che il file non elenca."))
        }) { phone, lang -> Import(lang, phone, novemberIn, "estratto-novembre.csv", { Screen.StatementImport }, ::nFiled, ::withTim) }

    private fun nOverIn(m: StatementModel) {
        nFiled(m)
        m.addMissing(atm(m), nov6(), cents("50.00"), "Rimborso cena", null)
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `rows past a break of money in ask for the money out next, as statement-missing-over-out and statement-over-out draw it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "€50.00 added by hand · €40.00 more than is missing: add the money that went out",
                "€50,00 aggiunti a mano · €40,00 in più di quanto manca: aggiungi il denaro uscito"))
        }) { phone, lang -> Import(lang, phone, novemberIn, "estratto-novembre.csv", { Screen.StatementImport }, ::nOverIn, ::withTim) }
        pcTest {
            show { Import(Lang.EN, false, novemberIn, "estratto-novembre.csv", { Screen.StatementImport }, ::nOverIn, ::withTim) }
            for (s in listOf("Left to add", "−€40.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
        pcTest {
            show { Import(Lang.EN, false, novemberIn, "estratto-novembre.csv", { mm -> Screen.StatementStep(StatementStepKind.MISSING, mm.k("ATM")) }, ::nFiled, ::withTim) }
            onNodeWithTag("missing-amount").performClick()
            onNodeWithTag("missing-amount").performTextReplacement("50.00")
            waitForIdle()
            assertTrue(onAllNodes(hasText("€10.00 missing here · €40.00 more: add the money out next")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    private fun withAccountsLower(lang: Lang): ProfileData = withAccounts(lang).let { d ->
        d.copy(importState = d.importState.copy(accounts = d.importState.accounts.map { if (it.closing == cents("2400.00")) it.copy(closing = cents("2380.00")) else it }))
    }

    // SPEC:R16 SPEC:R150
    @Test
    fun `a statement that starts higher than the last one ended names the difference as more, as statement-between-higher draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang,
                "The last statement of Current account ended on 30 Nov at €2,380.00; this one starts from €2,390.00, €10.00 more. Money that came in between the two statements may explain it.",
                "L’ultimo estratto di Current account finiva il 30 nov a €2.380,00; questo parte da €2.390,00, €10,00 in più. Il denaro entrato tra i due estratti può spiegarlo."))
        }) { phone, lang -> Import(lang, phone, prepare = ::current, data = { withAccountsLower(Lang.EN) }) }
        assertEquals(cents("10.00"), statement(withAccountsLower(Lang.EN), december, "conto-dicembre.csv", ::current).view()!!.checks.sinceLast!!.difference)
    }

    private fun giroOther(m: StatementModel) {
        giroOpen(m)
        m.setAside(m.k("GIROCONTO"), SetAsideReason.OTHER, "Loan to my brother")
    }

    // SPEC:R16 SPEC:R154
    @Test
    fun `a row set aside as Other names its note as typed, as statement-set-aside-other draws it`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Other: Loan to my brother", "Altro: Loan to my brother"), t(lang, "11 Dec · Set aside", "11 dic · Esclusa"))
        }) { phone, lang -> Import(lang, phone, prepare = ::giroOther) }

    // SPEC:R16 SPEC:R33 SPEC:R154
    @Test
    fun `Close with a note typed asks first, as statement-close-note draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your change here will be lost: 1 row set aside with a note.", "La modifica andrà persa: 1 riga esclusa con una nota."))
        }) { phone, lang -> Import(lang, phone, prepare = { m -> giroOther(m); m.close() }) }
        val m = statement(profile(Lang.EN), december, "conto-dicembre.csv", ::giroOther)
        assertEquals(1, m.notesTyped)
        // a reason picked from the list is no typed note
        m.setAside(m.k("GIROCONTO"), SetAsideReason.NOT_MINE, null)
        assertEquals(0, m.notesTyped)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.CLOSED, m.close())
    }

    // SPEC:R16 SPEC:R33 SPEC:R151
    @Test
    fun `Close after naming a new bank account asks first, as statement-close-account draws it, and an account named before asks nothing`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your change here will be lost: Household account added as a bank account.", "La modifica andrà persa: conto bancario aggiunto: Household account."))
        }) { phone, lang -> Import(lang, phone, prepare = { m -> giroAside(m); m.nameAccount("Household account"); m.close() }, data = ::withAccounts) }
        val picked = statement(withAccounts(Lang.EN), december, "conto-dicembre.csv", ::current)
        assertEquals(null, picked.accountTyped)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.CLOSED, picked.close())
    }

    // SPEC:R16 SPEC:R33 SPEC:R154
    @Test
    fun `Close with the difference set aside as file incomplete asks first, naming the money`() {
        val m = statement(withTim(Lang.EN), november, "estratto-novembre.csv", ::nAside)
        assertEquals(cents("10.00"), m.incompleteTyped)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.ASK, m.close())
        pcTest {
            show { November(Lang.EN, false, { mm -> nAside(mm); mm.close() }) }
            assertTrue(onAllNodes(hasText("Your change here will be lost: €10.00 set aside as file incomplete.")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    /** `estratto-novembre.csv` naming no account, so the review asks which bank account it is. */
    private val novemberNoAccount = november.replace("IBAN: IT60 X054 2811 1010 0000 0123 456\n", "")

    /** -6.00 added at ATM MILANO, the 4.00 left set aside as File incomplete, and the account named Household account. */
    private fun restAsideHousehold(lang: Lang): (StatementModel) -> Unit = { m ->
        nFiled(m)
        m.addMissing(atm(m), LocalDate(2026, 11, 6), -cents("6.00"), "Parcheggio Duomo", "transport")
        m.setAsideBreak(atm(m), t(lang, "Export cut short", "Esportazione troncata"))
        m.nameAccount(t(lang, "Household account", "Conto di casa"))
    }

    // SPEC:R16 SPEC:R33 SPEC:R151 SPEC:R152 SPEC:R154
    @Test
    fun `Close with a row added, a new bank account and the rest set aside joins all three, the account last in Italian, as statement-close-joined-account draws it`() {
        val m = statement(withTim(Lang.EN), novemberNoAccount, "estratto-novembre.csv", restAsideHousehold(Lang.EN))
        assertEquals(1, m.addedByHand)
        assertEquals("Household account", m.accountTyped)
        assertEquals(cents("4.00"), m.incompleteTyped)
        assertEquals(com.hazia.tesoriere.ui.state.CloseOutcome.ASK, m.close())
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your changes here will be lost: 1 row added by hand, Household account added as a bank account, €4.00 set aside as file incomplete.",
                "Le modifiche andranno perse: 1 riga aggiunta a mano, €4,00 esclusi come file incompleto, conto bancario aggiunto: Conto di casa."),
                t(lang, "Household account", "Conto di casa"), t(lang, "Record 5 rows: €64.20 out, €60.00 in, €4.00 set aside", "Registra 5 righe: €64,20 escono, €60,00 entrano, €4,00 esclusi"))
        }) { phone, lang -> Import(lang, phone, novemberNoAccount, "estratto-novembre.csv", prepare = { mm -> restAsideHousehold(lang)(mm); mm.close() }, data = ::withTim) }
        // under it, Remove on the added row and on the File incomplete note, Change only on the bank account's line
        pcTest {
            show { Import(Lang.EN, false, novemberNoAccount, "estratto-novembre.csv", prepare = restAsideHousehold(Lang.EN), data = ::withTim) }
            for ((tag, label) in listOf("added-remove" to "Remove", "break-remove" to "Remove", "account-change" to "Change")) {
                assertEquals(1, onAllNodes(androidx.compose.ui.test.hasTestTag(tag) and hasText(label)).fetchSemanticsNodes().size, tag)
            }
        }
    }

    /** The missing -10.00 added at ATM MILANO, and TIM S.P.A., a plain row with no recurring expense behind it, set aside as Other. */
    private fun addedTimOther(lang: Lang): (StatementModel) -> Unit = { m ->
        nAdded(m)
        m.tick(m.k("TIM"), false)
        m.setAside(m.k("TIM"), SetAsideReason.OTHER, t(lang, "Loan to my brother", "Prestito a mio fratello"))
    }

    // SPEC:R16 SPEC:R33 SPEC:R152 SPEC:R154
    @Test
    fun `Close with a row added and a note typed on a plain row joins both into one list, as statement-close-joined draws it`() {
        val m = statement(profile(Lang.EN), november, "estratto-novembre.csv", addedTimOther(Lang.EN))
        assertEquals(1, m.addedByHand)
        assertEquals(1, m.notesTyped)
        assertTrue(m.breaks.isNotEmpty() && m.view()!!.checks.added == 1)
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your changes here will be lost: 1 row added by hand, 1 row set aside with a note.",
                "Le modifiche andranno perse: 1 riga aggiunta a mano, 1 riga esclusa con una nota."),
                t(lang, "Other: Loan to my brother", "Altro: Prestito a mio fratello"),
                t(lang, "Record 5 rows: €68.20 out, €60.00 in, €29.90 set aside", "Registra 5 righe: €68,20 escono, €60,00 entrano, €29,90 esclusi"))
        }) { phone, lang -> Import(lang, phone, november, "estratto-novembre.csv", prepare = { mm -> addedTimOther(lang)(mm); mm.close() }) }
    }

    /** `conto-dicembre.csv` with ADDEBITO SDD of -25.00 on 9 December, its balances still adding up. */
    private val decemberSdd = """Data;Descrizione;Importo;Saldo
12/12/2026;BAR CENTRALE;-1,20;1.102,80
11/12/2026;GIROCONTO;-500,00;1.104,00
10/12/2026;PRELIEVO BANCOMAT;-100,00;1.604,00
09/12/2026;BONIFICO DA M. ROSSI;40,00;1.704,00
09/12/2026;ADDEBITO SDD;-25,00;1.664,00
08/12/2026;FARMACIA CENTRALE;-12,00;1.689,00
07/12/2026;ATM MILANO;-39,00;1.701,00
01/12/2026;AFFITTO DICEMBRE;-650,00;1.740,00
"""

    /** GIROCONTO set aside as Other, Loan to my brother, and ADDEBITO SDD as Other, Shared dinner. */
    private fun twoNotes(lang: Lang): (StatementModel) -> Unit = { m ->
        giroOpen(m)
        m.setAside(m.k("GIROCONTO"), SetAsideReason.OTHER, t(lang, "Loan to my brother", "Prestito a mio fratello"))
        m.tick(m.k("ADDEBITO"), false)
        m.setAside(m.k("ADDEBITO"), SetAsideReason.OTHER, t(lang, "Shared dinner", "Cena condivisa"))
    }

    // SPEC:R16 SPEC:R33 SPEC:R154
    @Test
    fun `Close with two notes typed asks first, as statement-close-notes draws it`() {
        val m = statement(profile(Lang.EN), decemberSdd, "conto-dicembre.csv", twoNotes(Lang.EN))
        assertEquals(2, m.notesTyped)
        assertTrue(m.breaks.isEmpty())
        assertEquals("Shared dinner", m.view()!!.rows.first { it.row.description == "ADDEBITO SDD" }.reason?.note)
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your changes here will be lost: 2 rows set aside with a note.", "Le modifiche andranno perse: 2 righe escluse con una nota."),
                t(lang, "Other: Loan to my brother", "Altro: Prestito a mio fratello"),
                t(lang, "Record 4 rows: €151.00 out, €40.00 in, €525.00 set aside", "Registra 4 righe: €151,00 escono, €40,00 entrano, €525,00 esclusi"))
        }) { phone, lang -> Import(lang, phone, decemberSdd, prepare = { mm -> twoNotes(lang)(mm); mm.close() }) }
    }

    /**
     * `conto-dicembre.csv` as statement-plurals draws it: the balances break at GIROCONTO of 11 December by 14.00,
     * and the two GIROCONTO of 3 and 5 December were set aside before.
     */
    private val pluralsText = """Data;Descrizione;Importo;Saldo
11/12/2026;GIROCONTO;-500,00;919,00
11/12/2026;BONIFICO A L. BIANCHI;-80,00;1.433,00
10/12/2026;GIROCONTO RISPARMIO;-200,00;1.513,00
09/12/2026;ADDEBITO SDD;-25,00;1.713,00
08/12/2026;FARMACIA CENTRALE;-12,00;1.738,00
05/12/2026;GIROCONTO;-300,00;1.750,00
03/12/2026;GIROCONTO;-300,00;2.050,00
01/12/2026;AFFITTO DICEMBRE;-650,00;2.350,00
"""

    private fun withBefore(lang: Lang): ProfileData = profile(lang).let { d ->
        d.copy(importState = d.importState.copy(setAside = listOf("05", "03").map {
            KeptSetAside(BankKeys(null, "syn:2026-12-$it|-300.00|giroconto"), SetAsideReason.BETWEEN_OWN_ACCOUNTS)
        }))
    }

    /** Every count at 2: two rows added by hand, two left unticked, two set aside here, two set aside before. */
    private fun plurals(m: StatementModel) {
        m.file(m.k("FARMACIA"), "health")
        m.tick(m.k("GIROCONTO"), false)
        m.tick(m.k("BONIFICO A L"), false)
        m.tick(m.k("GIROCONTO RISPARMIO"), false)
        m.setAside(m.k("GIROCONTO RISPARMIO"), SetAsideReason.BETWEEN_OWN_ACCOUNTS, null)
        m.tick(m.k("ADDEBITO"), false)
        m.setAside(m.k("ADDEBITO"), SetAsideReason.ALREADY_COUNTED, null)
        val at = m.breaks.single().id
        m.addMissing(at, LocalDate(2026, 12, 11), -cents("10.00"), "Parcheggio Duomo", "transport")
        m.addMissing(at, LocalDate(2026, 12, 11), -cents("4.00"), "Edicola Duomo", "household")
    }

    // SPEC:R16 SPEC:R152 SPEC:R154
    @Test
    fun `every count at 2 takes its plural form in the note, Record, the strip and the summary, as statement-plurals draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "2 rows left unticked need a reason before this can be recorded.", "2 righe non spuntate hanno bisogno di un motivo prima di registrare."),
                t(lang, "Record 3 rows: €26.00 out, €225.00 set aside", "Registra 3 righe: €26,00 escono, €225,00 esclusi"), "Parcheggio Duomo", "Edicola Duomo")
        }) { phone, lang -> Import(lang, phone, pluralsText, prepare = ::plurals, data = ::withBefore) }
        for (lang in Lang.entries) phoneTest {
            show(lang = lang) { Import(lang, true, pluralsText, prepare = ::plurals, data = ::withBefore) }
            val strip = t(lang, "3 ticked · 2 left unticked · 2 set aside · 2 set aside before · 1 recorded already",
                "3 spuntate · 2 non spuntate · 2 escluse · 2 escluse in precedenza · 1 già registrata")
            assertTrue(onAllNodes(hasText(strip)).fetchSemanticsNodes().isNotEmpty(), strip)
        }
        pcTest {
            show { Import(Lang.EN, false, pluralsText, prepare = ::plurals, data = ::withBefore) }
            for (s in listOf("Added by hand", "Set aside before", "€225.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // SPEC:R16 SPEC:R33 SPEC:R152
    @Test
    fun `Close with two rows added by hand names them in the plural, as statement-plurals-close draws it`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Your changes here will be lost: 2 rows added by hand.", "Le modifiche andranno perse: 2 righe aggiunte a mano."))
        }) { phone, lang -> Import(lang, phone, pluralsText, prepare = { m -> plurals(m); m.close() }, data = ::withBefore) }

    // --- several rows at one break (K1, L1, M1, N1, O2) ---

    private fun nov6() = LocalDate(2026, 11, 6)

    /** One row of -6.00 added at the -10.00 break. */
    private fun nPart(m: StatementModel) {
        nFiled(m)
        m.addMissing(atm(m), nov6(), -cents("6.00"), "Parcheggio Duomo", "transport")
    }

    private fun nCovered(m: StatementModel) {
        nPart(m)
        m.addMissing(atm(m), nov6(), -cents("4.00"), "Edicola Duomo", "household")
    }

    private fun nRest(m: StatementModel) {
        nPart(m)
        m.setAsideBreak(atm(m), "Export cut short")
    }

    /** One row of -50.00: past the -10.00 break by 40.00. */
    private fun nOver(m: StatementModel) {
        nFiled(m)
        m.addMissing(atm(m), nov6(), -cents("50.00"), "Ottica Brera", "health")
    }

    private fun nMixed(m: StatementModel) {
        nOver(m)
        m.addMissing(atm(m), nov6(), cents("40.00"), "Rimborso cena", null)
    }

    private fun nov(prepare: (StatementModel) -> Unit) = statement(withTim(Lang.EN), november, "estratto-novembre.csv", prepare)

    private fun missingStep(m: StatementModel) = Screen.StatementStep(StatementStepKind.MISSING, m.k("ATM"))

    // SPEC:R16 SPEC:R152
    @Test
    fun `the add-row form has the switch set to money out and the amount prefilled with the whole break, as missing-row draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            listOf(t(lang, "Money out", "In uscita"), t(lang, "Money in", "In entrata"), t(lang, "−€10.00", "−€10,00"),
                t(lang, "€10.00 missing here", "€10,00 mancanti qui"))
        }) { phone, lang -> November(lang, phone, screen = ::missingStep) }

    // SPEC:R16 SPEC:R152
    @Test
    fun `the amount typed over says what is missing and what it leaves, or past the break that the money in comes next, as statement-missing-part draws it`() = pcTest {
        show { November(Lang.EN, false, screen = ::missingStep) }
        onNodeWithTag("missing-amount").performClick()
        onNodeWithTag("missing-amount").performTextReplacement("6.00")
        waitForIdle()
        assertTrue(onAllNodes(hasText("€10.00 missing here · €4.00 left to add")).fetchSemanticsNodes().isNotEmpty())
        onNodeWithTag("missing-amount").performTextReplacement("50.00")
        waitForIdle()
        assertTrue(onAllNodes(hasText("€10.00 missing here · €40.00 more: add the money in next")).fetchSemanticsNodes().isNotEmpty())
        // O2: money in picked first, at a break of money out, leaves more to add
        onNodeWithTag("missing-in").performClick()
        onNodeWithTag("missing-amount").performClick()
        onNodeWithTag("missing-amount").performTextReplacement("40.00")
        waitForIdle()
        assertTrue(onAllNodes(hasText("€10.00 missing here · €50.00 left to add")).fetchSemanticsNodes().isNotEmpty(), "as statement-missing-in-first draws it")
        assertTrue(onAllNodes(hasText("Money in, to Savings, not income")).fetchSemanticsNodes().isNotEmpty(), "money in asks no category")
        assertTrue(onAllNodesWithTag("missing-category").fetchSemanticsNodes().isEmpty())
    }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `one row of 6_00 at the 10_00 break leaves 4_00 to add, Add another row beside File incomplete, Record off, as statement-part draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("The balances break here", "€6.00 added by hand · €4.00 left to add", "Add another row", "Set aside as file incomplete",
                "The balances break at ATM MILANO by €4.00: add the missing row or set it aside first.", "Record 5 rows: €64.20 out, €60.00 in")
            else listOf("Qui i saldi non tornano", "€6,00 aggiunti a mano · €4,00 da aggiungere", "Aggiungi un’altra riga",
                "Ad ATM MILANO i saldi non tornano per €4,00: aggiungi la riga mancante o escludila prima.")
        }) { phone, lang -> November(lang, phone, ::nPart) }
        val v = nov(::nPart).view()!!
        assertFalse(v.canRecord)
        val b = v.checks.breaks.single()
        assertEquals(-cents("4.00"), b.left)
        assertEquals(1, b.added.size)
        pcTest {
            show { November(Lang.EN, false, ::nPart) }
            for (s in listOf("Left to add", "−€4.00", "Difference in the file", "€10.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `Add another row opens the form prefilled with what is left, as statement-missing-next draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            listOf(t(lang, "−€4.00", "−€4,00"), t(lang, "€4.00 missing here", "€4,00 mancanti qui"))
        }) { phone, lang -> November(lang, phone, ::nPart, ::missingStep) }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `6_00 and 4_00 added cover the break, the box goes and Record names six rows, as statement-covered draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Record 6 rows: €68.20 out, €60.00 in", "Registra 6 righe: €68,20 escono, €60,00 entrano"), "Edicola Duomo", "Parcheggio Duomo")
        }) { phone, lang -> November(lang, phone, ::nCovered) }
        val v = nov(::nCovered).view()!!
        assertTrue(v.canRecord)
        assertEquals(2, v.checks.added)
        assertEquals(0L, v.checks.difference)
        assertEquals(listOf("Edicola Duomo", "Parcheggio Duomo"), v.checks.breaks.single().added.map { it.row.description }, "the newest added on top")
    }

    // SPEC:R16 SPEC:R150 SPEC:R154
    @Test
    fun `File incomplete after a row sets aside only the 4_00 left, as statement-rest-aside-note draws it`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("€4.00 missing at ATM MILANO, 6 Nov", "The €4.00 is kept with this statement as missing from the file. It moves no money.", "Set aside €4.00")
            else listOf("€4,00 mancanti ad ATM MILANO, 6 nov", "Escludi €4,00")
        }) { phone, lang -> November(lang, phone, ::nPart) { m -> Screen.StatementStep(StatementStepKind.INCOMPLETE, m.k("ATM")) } }

    // SPEC:R16 SPEC:R150 SPEC:R154
    @Test
    fun `a row and the rest set aside as file incomplete turn Record on, as statement-rest-aside draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("€4.00 missing here, set aside as file incomplete: Export cut short", "Record 5 rows: €64.20 out, €60.00 in, €4.00 set aside")
            else listOf("Registra 5 righe: €64,20 escono, €60,00 entrano, €4,00 esclusi")
        }) { phone, lang -> November(lang, phone, ::nRest) }
        val m = nov(::nRest)
        assertTrue(m.view()!!.canRecord)
        assertEquals(cents("4.00"), m.incompleteTyped)
        // Remove takes back only the file incomplete; the row stays
        m.undoAside(atm(m))
        val v = m.view()!!
        assertEquals(1, v.checks.added)
        assertEquals(-cents("4.00"), v.checks.breaks.single().left)
        assertEquals(0L, m.incompleteTyped)
    }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `a row of 50_00 at the 10_00 break says 40_00 more and asks for the money that came in, Record off, as statement-over draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("€50.00 added by hand · €40.00 more than is missing: add the money that came in", "Add another row",
                "The balances break at ATM MILANO by €40.00: add the missing row or set it aside first.")
            else listOf("€50,00 aggiunti a mano · €40,00 in più di quanto manca: aggiungi il denaro entrato")
        }) { phone, lang -> November(lang, phone, ::nOver) }
        val v = nov(::nOver).view()!!
        assertFalse(v.canRecord)
        assertEquals(cents("40.00"), v.checks.breaks.single().left)
        pcTest {
            show { November(Lang.EN, false, ::nOver) }
            for (s in listOf("Left to add", "+€40.00")) assertTrue(onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty(), s)
        }
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `past the break, Add another row opens the money in prefilled with the excess, as statement-missing-in-next draws it`() {
        checkScreen(FrameKind(null), texts = { lang ->
            listOf(t(lang, "+€40.00", "+€40,00"), t(lang, "€40.00 missing here", "€40,00 mancanti qui"), t(lang, "Money in, to Savings, not income", "Entrata nei Risparmi, non reddito"))
        }) { phone, lang -> November(lang, phone, ::nOver, ::missingStep) }
        pcTest {
            show { November(Lang.EN, false, ::nOver, ::missingStep) }
            assertTrue(onAllNodesWithTag("missing-category").fetchSemanticsNodes().isEmpty(), "money in asks no category")
        }
    }

    // SPEC:R16 SPEC:R150 SPEC:R152
    @Test
    fun `50_00 out and 40_00 in cover the break and Record names both, as statement-mixed-covered draws it`() {
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            listOf(t(lang, "Record 6 rows: €108.20 out, €100.00 in", "Registra 6 righe: €108,20 escono, €100,00 entrano"))
        }) { phone, lang -> November(lang, phone, ::nMixed) }
        val v = nov(::nMixed).view()!!
        assertTrue(v.canRecord)
        assertEquals(2, v.checks.added)
        // in either order
        val m = nov { mm -> nFiled(mm); mm.addMissing(atm(mm), nov6(), cents("40.00"), "Rimborso cena", null) }
        assertEquals(-cents("50.00"), m.view()!!.checks.breaks.single().left)
        m.addMissing(atm(m), nov6(), -cents("50.00"), "Ottica Brera", "health")
        assertTrue(m.view()!!.canRecord)
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `Remove takes out one row only, and with it a file incomplete set aside for the rest`() {
        val m = nov(::nRest)
        val b = m.view()!!.checks.breaks.single()
        m.removeAdded(b.added.single().key)
        val v = m.view()!!
        assertTrue(v.checks.breaks.single().open)
        assertEquals(-cents("10.00"), v.checks.breaks.single().left)
        assertEquals(0L, m.incompleteTyped, "the file incomplete was for the rest, which is the rest no more")
        val two = nov(::nCovered)
        val first = two.view()!!.checks.breaks.single().added.first { it.row.description == "Parcheggio Duomo" }
        two.removeAdded(first.key)
        assertEquals(listOf("Edicola Duomo"), two.view()!!.checks.breaks.single().added.map { it.row.description })
        assertEquals(-cents("6.00"), two.view()!!.checks.breaks.single().left)
        pcTest {
            show { November(Lang.EN, false, ::nCovered) }
            onAllNodesWithTag("added-remove")[0].performClick()
            waitForIdle()
            assertEquals(1, onAllNodesWithTag("added-row").fetchSemanticsNodes().size, "one row is left")
            assertTrue(onAllNodes(hasText("Add another row")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    /** `estratto-novembre.csv` breaking a second time, at TIM S.P.A., by another 10.00 out. */
    private val novemberTwice = november.replace("27/11/2026;TIM S.P.A.;-29,90;961,90", "27/11/2026;TIM S.P.A.;-29,90;951,90")

    private fun tim(m: StatementModel) = m.breaks.first { it.row.description.startsWith("TIM") }.id

    // SPEC:R16 SPEC:R152
    @Test
    fun `the PC's Left to add sums the breaks only while they all lean one way, and is left out when they lean apart`() {
        fun twice(prepare: (StatementModel) -> Unit) = statement(withTim(Lang.EN), novemberTwice, "estratto-novembre.csv", prepare)
        val apart = twice { m -> nPart(m); m.addMissing(tim(m), LocalDate(2026, 11, 27), -cents("14.00"), "Edicola Duomo", "household") }
        assertEquals(listOf(-cents("4.00"), cents("4.00")), apart.view()!!.checks.breaks.map { it.left })
        assertEquals(null, apart.view()!!.checks.leftToAdd, "−4.00 and +4.00 lean apart")
        val sameWay = twice { m -> nPart(m); m.addMissing(tim(m), LocalDate(2026, 11, 27), -cents("6.00"), "Edicola Duomo", "household") }
        assertEquals(-cents("8.00"), sameWay.view()!!.checks.leftToAdd)
        pcTest {
            show { Import(Lang.EN, false, novemberTwice, "estratto-novembre.csv", { Screen.StatementImport },
                { m -> nPart(m); m.addMissing(tim(m), LocalDate(2026, 11, 27), -cents("14.00"), "Edicola Duomo", "household") }, ::withTim) }
            assertTrue(onAllNodes(hasText("Left to add")).fetchSemanticsNodes().isEmpty())
        }
    }

    // SPEC:R16 SPEC:R152
    @Test
    fun `each added row's category is its own field`() {
        val m = nov(::nCovered)
        val edicola = m.view()!!.checks.breaks.single().added.first { it.row.description == "Edicola Duomo" }
        m.fileAdded(edicola.key, "health")
        val added = m.view()!!.checks.breaks.single().added.associate { it.row.description to it.categoryId }
        assertEquals(mapOf("Edicola Duomo" to "health", "Parcheggio Duomo" to "transport"), added)
    }

    // --- a break is its row's place in the file, not the row's contents ---

    /** Two equal BAR CENTRALE rows of 5 November, newest first, each after an unlisted 10.00 out. */
    private val twinsText = "Data;Descrizione;Importo;Saldo\n05/11/2026;BAR CENTRALE;-1,20;957,60\n05/11/2026;BAR CENTRALE;-1,20;968,80\n" +
        "04/11/2026;COOP VIA ROMA 0412;-20,00;980,00\n"

    /** ATM MILANO, the last row, breaks by 10.00 out, and the closing line disagrees by a further 5.00. */
    private val lastAndClosingText = "Data;Descrizione;Importo;Saldo\n06/11/2026;ATM MILANO;-2,00;968,00\n04/11/2026;COOP VIA ROMA 0412;-20,00;980,00\nSaldo finale;;963,00\n"

    private fun fileAll(m: StatementModel) { for (r in m.view()!!.rows) m.file(r.key, "groceries") }

    private fun boxes(text: String, prepare: (StatementModel) -> Unit): Int {
        var n = 0
        pcTest {
            show { Import(Lang.EN, false, text, "conto.csv", prepare = prepare) }
            n = onAllNodesWithTag("break").fetchSemanticsNodes().size + onAllNodesWithTag("break-aside").fetchSemanticsNodes().size
        }
        return n
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `two equal rows each after a missing 10_00 get a box each, under their own rows, and Record waits for both`() {
        val m = statement(profile(Lang.EN), twinsText, "conto.csv", ::fileAll)
        val v = m.view()!!
        assertEquals(2, v.checks.breaks.size)
        assertEquals(2, v.checks.breaks.map { it.key }.distinct().size, "each box under its own row")
        assertEquals(2, boxes(twinsText, ::fileAll))
        m.addMissing(m.breaks[0].id, LocalDate(2026, 11, 5), -cents("10.00"), "Parcheggio Duomo", "transport")
        assertEquals(listOf(false, true), m.view()!!.checks.breaks.map { it.open })
        assertFalse(m.view()!!.canRecord)
        m.addMissing(m.breaks[1].id, LocalDate(2026, 11, 5), -cents("10.00"), "Edicola Duomo", "household")
        assertTrue(m.view()!!.canRecord)
    }

    // SPEC:R150 SPEC:R152 SPEC:R154
    @Test
    fun `the last row breaking and the closing line disagreeing draw two boxes, each coverable, and Record comes on with both`() {
        val m = statement(profile(Lang.EN), lastAndClosingText, "conto.csv", ::fileAll)
        assertEquals(listOf(-cents("10.00"), -cents("5.00")), m.view()!!.checks.breaks.map { it.missing })
        assertEquals(listOf(m.k("ATM"), m.k("ATM")), m.view()!!.checks.breaks.map { it.rowKey }, "both under ATM MILANO")
        assertEquals(2, m.view()!!.checks.breaks.map { it.key }.distinct().size, "each opens its own steps")
        assertEquals(2, boxes(lastAndClosingText, ::fileAll))
        m.addMissing(m.breaks[0].id, LocalDate(2026, 11, 6), -cents("10.00"), "Parcheggio Duomo", "transport")
        assertFalse(m.view()!!.canRecord)
        m.setAsideBreak(m.breaks[1].id, "Export cut short")
        assertEquals(listOf(false, false), m.view()!!.checks.breaks.map { it.open })
        assertEquals(cents("5.00"), m.view()!!.checks.asideMoney)
        assertTrue(m.view()!!.canRecord)
        // with the row's own break covered, the closing line's box still stands under the row
        assertEquals(1, boxes(lastAndClosingText) { mm -> fileAll(mm); mm.addMissing(mm.breaks[0].id, LocalDate(2026, 11, 6), -cents("10.00"), "Parcheggio Duomo", "transport") })
    }
}
