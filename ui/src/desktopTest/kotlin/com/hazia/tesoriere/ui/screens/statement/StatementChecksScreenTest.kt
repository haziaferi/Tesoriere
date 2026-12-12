package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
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
                       screen: (StatementModel) -> Screen = { Screen.StatementImport }, prepare: (StatementModel) -> Unit = ::filed) {
        val d = remember(lang) { profile(lang) }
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
}
