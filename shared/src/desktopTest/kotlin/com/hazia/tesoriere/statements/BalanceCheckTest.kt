package com.hazia.tesoriere.statements

import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Ids
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The statement checks (SPEC R150, R151, R152): balances inside a file and from one statement to the
 * next, a statement's bank account, and a row the file lacks. The fixtures are written by hand to
 * three invented layouts and named by them; every payee and figure is made up, the rules' own.
 */
class BalanceCheckTest {
    private val clock = TestClock(LocalDate(2026, 5, 2))
    private fun march(day: Int) = LocalDate(2026, 3, day)

    private fun text(name: String) =
        requireNotNull(javaClass.getResourceAsStream("/statements/$name")) { "missing fixture $name" }.use { it.readBytes().decodeToString() }

    private fun world(): ProfileData = profile(categories = listOf(category("food", "Food"), category("health", "Health"), category("cash", "Cash")))

    private fun filed(r: ReviewRow, category: String) = r.copy(draft = StatementImport.draft(r.row, listOf(Part(category, -r.row.amount))))

    /** Every outflow of [s] filed under Food, ready to record. */
    private fun review(d: ProfileData, s: Statement) = StatementImport.review(d, s.rows, clock.today()).map { if (it.row.amount < 0) filed(it, "food") else it }

    private val iban = "IT60X0542811101000000123456"

    // SPEC:R150 SPEC:R151
    @Test
    fun `a balance column breaks at the third row by 10_00, and the same file with 941_80 checks clean`() {
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        assertEquals(3, s.rows.size)
        assertEquals(iban, s.account)
        val b = Balances.breaks(s).single()
        assertEquals("ATM MILANO", b.row.description)
        assertEquals(cents("931.80"), b.fileBalance)
        assertEquals(cents("941.80"), b.rowsBalance)
        assertEquals(-cents("10.00"), b.missing)
        val clean = StatementImport.statement(text("csv-balance-column-iban.csv").replace("931,80", "941,80"))
        assertTrue(Balances.breaks(clean).isEmpty())
        assertEquals(cents("941.80") to march(6), Balances.closing(clean))
    }

    // SPEC:R150
    @Test
    fun `an opening and a closing balance check the whole file, the break shown at the newest row`() {
        val s = StatementImport.statement(text("csv-opening-closing.csv"))
        assertEquals(listOf("COOP VIA ROMA 0412", "FARMACIA CENTRALE", "ATM MILANO"), s.rows.map { it.description })
        assertEquals(cents("1000.00"), s.balances!!.opening)
        assertEquals(cents("931.80"), s.balances!!.closing)
        val b = Balances.breaks(s).single()
        assertEquals("ATM MILANO", b.row.description)
        assertEquals(-cents("10.00"), b.missing)
        assertTrue(Balances.breaks(StatementImport.statement(text("csv-opening-closing.csv").replace("931,80", "941,80"))).isEmpty())
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `Confirm stays off until the 10_00 is accounted for, and a row of -10_00 added by hand turns it on and records with no keys`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val breaks = Balances.breaks(s)
        val rows = review(d, s)
        assertFalse(StatementImport.canConfirm(d, rows, breaks))
        val added = filed(StatementImport.addedRow(breaks.single().row, march(4), -cents("10.00"), "PRELIEVO"), "cash")
        val all = rows + added
        assertTrue(StatementImport.canConfirm(d, all, breaks))
        assertEquals(ConfirmSummary(4, cents("68.20"), 0), StatementImport.confirmSummary(d, all))
        val after = StatementImport.confirm(d, all, clock, Ids()::next, breaks, s, iban)
        val p = after.payments.single { it.payee == "PRELIEVO" }
        assertNull(p.bankKeys)
        assertTrue(p.byHand)
        assertEquals(march(4), p.date)
        assertEquals(cents("10.00"), p.total)
        assertEquals(3, after.importState.importedKeys.size, "the row added by hand keeps no keys, so it never arrives on a later import")
        // when the bank row it stands for comes in a later statement, the payment is suggested as its pair (SPEC R152, R153)
        val later = StatementImport.review(after, listOf(BankRow(march(4), -cents("10.00"), "PRELIEVO BANCOMAT", null)), clock.today()).single()
        assertEquals(RowStatus.PAIR, later.status)
        assertEquals(p.id, later.pairPaymentId)
        // a row added for less than the break leaves Confirm off
        val short = filed(StatementImport.addedRow(breaks.single().row, march(4), -cents("4.00"), "PRELIEVO"), "cash")
        assertFalse(StatementImport.canConfirm(d, rows + short, breaks))
    }

    // SPEC:R150 SPEC:R154
    @Test
    fun `the 10_00 set aside as File incomplete with a note turns Confirm on, names 10_00 set aside and moves no money`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val breaks = Balances.breaks(s)
        val rows = review(d, s)
        val blank = StatementImport.fileIncomplete(breaks.single(), " ")
        assertFalse(StatementImport.canConfirm(d, rows + blank, breaks), "File incomplete needs a note")
        val aside = StatementImport.fileIncomplete(breaks.single(), "Export cut short")
        assertTrue(StatementImport.canConfirm(d, rows + aside, breaks))
        assertEquals(cents("10.00"), StatementImport.confirmSummary(d, rows + aside).moneySetAside)
        val after = StatementImport.confirm(d, rows + aside, clock, Ids()::next, breaks, s, iban)
        assertEquals(3, after.payments.size)
        val kept = after.importState.setAside.single()
        assertEquals(SetAsideReason.FILE_INCOMPLETE, kept.reason)
        assertEquals("Export cut short", kept.note)
        assertNull(kept.keys)
        assertEquals(-cents("10.00"), kept.amount)
    }

    private fun april(sum: String, from: Int = 1): Statement {
        val rest = cents(sum) - cents("300.00")
        val body = buildString {
            append("Data;Descrizione;Importo;Saldo\n")
            // newest first; an export overlapping March by a week starts on 25 March
            append("28/04/2026;BONIFICO DA M. ROSSI;300,00;1.200,00\n")
            val restText = (if (rest < 0) "-" else "") + "%d,%02d".format(kotlin.math.abs(rest) / 100, kotlin.math.abs(rest) % 100)
            append("10/04/2026;MERCATO VERDE;$restText;${"%d,%02d".format((cents("1200.00") - cents("300.00")) / 100, (cents("1200.00") - cents("300.00")) % 100)}\n")
            if (from < 1) append("25/03/2026;EDICOLA DUOMO;-5,00;${"%d,%02d".format((cents("900.00") - rest) / 100, (cents("900.00") - rest) % 100)}\n")
        }
        return StatementImport.statement("IBAN: IT60 X054 2811 1010 0000 0123 456\n$body")
    }

    private fun kept(d: ProfileData) = d.copy(importState = d.importState.copy(accounts = listOf(KeptAccount(iban, null, cents("945.30"), march(31)))))

    // SPEC:R150
    @Test
    fun `from 945_30 kept on 31 March, an April statement closing at 1200_00 checks clean with rows of +254_70 and notes 10_00 with +264_70`() {
        val d = kept(world())
        assertNull(Balances.sinceLast(d, april("254.70"), iban))
        val off = Balances.sinceLast(d, april("264.70"), iban)!!
        assertEquals(-cents("10.00"), off.difference)
        assertEquals(cents("935.30"), off.start)
        assertEquals(march(31), off.day)
        // a note only: Confirm stays on
        val s = april("264.70")
        assertTrue(StatementImport.canConfirm(d, review(d, s), Balances.breaks(s)))
        // an export overlapping March by a week checks the same way
        val overlap = april("254.70", from = 0)
        assertTrue(overlap.rows.any { it.date == march(25) })
        assertNull(Balances.sinceLast(d, overlap, iban))
        assertEquals(-cents("10.00"), Balances.sinceLast(d, april("264.70", from = 0), iban)!!.difference)
    }

    // SPEC:R150 SPEC:R151
    @Test
    fun `an OFX with LEDGERBAL checks only from the previous statement, Confirm keeps 1200_00, and an older statement keeps nothing`() {
        val s = StatementImport.statement(text("ofx-ledger-balance.ofx"))
        assertEquals("000123456", s.account)
        assertTrue(Balances.breaks(s).isEmpty())
        assertEquals(cents("1200.00") to LocalDate(2026, 4, 30), Balances.closing(s))
        val d = world().let { it.copy(importState = it.importState.copy(accounts = listOf(KeptAccount("000123456", null, cents("945.30"), march(31))))) }
        assertNull(Balances.sinceLast(d, s, "000123456"), "+254.70 after 31 March from 945.30 makes 1,200.00")
        val after = StatementImport.confirm(d, review(d, s), clock, Ids()::next, emptyList(), s, Balances.account(d, s))
        assertEquals(KeptAccount("000123456", null, cents("1200.00"), LocalDate(2026, 4, 30)), after.importState.accounts.single())
        val february = StatementImport.statement(text("ofx-ledger-balance.ofx").replace("20260430</LEDGERBAL>", "20260228</LEDGERBAL>")
            .replace("<DTASOF>20260430", "<DTASOF>20260228"))
        assertEquals(after.importState.accounts, Balances.keep(after, february, "000123456").importState.accounts)
    }

    // SPEC:R151
    @Test
    fun `a CSV with a balance column and no account asks once, and the next file with the same header line is matched`() {
        val d = world()
        val dec = "Data;Descrizione;Importo;Saldo\n11/12/2026;GIROCONTO;-500,00;1.129,00\n10/12/2026;PRELIEVO BANCOMAT;-100,00;1.629,00\n"
        val s = StatementImport.statement(dec)
        assertNull(s.account)
        assertTrue(Balances.asks(d, s))
        val after = StatementImport.confirm(d, review(d, s).map { it.copy(include = false, setAside = LEFT) }, clock, Ids()::next, emptyList(),
            s, "Current account")
        assertEquals(KeptAccount("Current account", "Data;Descrizione;Importo;Saldo", cents("1129.00"), LocalDate(2026, 12, 11)), after.importState.accounts.single())
        val next = StatementImport.statement("Data;Descrizione;Importo;Saldo\n15/12/2026;BAR CENTRALE;-1,20;1.127,80\n")
        assertFalse(Balances.asks(after, next))
        assertEquals("Current account", Balances.account(after, next))
        // an IBAN above the header names the account, and a file with no balance asks nothing
        assertEquals(iban, StatementImport.statement(text("csv-balance-column-iban.csv")).account)
        val plain = StatementImport.statement("Data;Descrizione;Importo\n15/12/2026;BAR CENTRALE;-1,20\n")
        assertFalse(Balances.gives(plain))
        assertFalse(Balances.asks(d, plain))
    }
}
