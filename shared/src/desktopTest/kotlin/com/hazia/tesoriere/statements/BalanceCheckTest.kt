package com.hazia.tesoriere.statements

import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Ids
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.savingsAmount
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
        val added = filed(StatementImport.addedRow(breaks.single().id, march(4), -cents("10.00"), "PRELIEVO", breaks.single().from), "cash")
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
        val short = filed(StatementImport.addedRow(breaks.single().id, march(4), -cents("4.00"), "PRELIEVO", breaks.single().from), "cash")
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
        assertEquals(iban, kept.account, "kept with the statement's bank account")
        assertEquals(march(6), kept.day)
    }

    // SPEC:R152 SPEC:R153 SPEC:R150
    @Test
    fun `a row added at the break with its default day pairs with the real PRELIEVO of -10_00 dated before it, and pairing makes one payment`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val br = Balances.breaks(s).single()
        // the missing row lies between the row before the break and the break's own row
        assertEquals(march(4), br.from)
        val added = filed(StatementImport.addedRow(br.id, br.row.date, br.missing, "PRELIEVO", br.from), "cash")
        val after = StatementImport.confirm(d, review(d, s) + added, clock, Ids()::next, listOf(br), s, iban)
        val p = after.payments.single { it.payee == "PRELIEVO" }
        assertEquals(march(6), p.date)
        assertEquals(march(4), p.addedFrom)
        val bank = BankRow(march(5), -cents("10.00"), "PRELIEVO BANCOMAT", null)
        val rv = StatementImport.review(after, listOf(bank), clock.today())
        assertEquals(RowStatus.PAIR, rv.single().status, "the real row, a day before the added row's, is suggested as its pair")
        assertEquals(p.id, rv.single().pairPaymentId)
        val paired = com.hazia.tesoriere.pairing.Pairing.pairBankWithPayment(after, p.id, rv.single(), null, clock, "tx-p", rv)
        val done = StatementImport.confirm(paired.data, paired.review.map { it.copy(include = true) }, clock, Ids("c")::next)
        assertEquals(1, done.payments.count { it.total == cents("10.00") }, "one payment, not two")
        assertEquals(RowStatus.DUPLICATE, StatementImport.review(done, listOf(bank), clock.today()).single().status)
        // before the row ahead of the break, or past three days after the added row's day, it is a row of its own
        assertEquals(RowStatus.READY, StatementImport.review(after, listOf(bank.copy(date = march(3))), clock.today()).single().status)
        assertEquals(RowStatus.READY, StatementImport.review(after, listOf(bank.copy(date = march(10))), clock.today()).single().status)
    }

    /** R150's file whose last balance reads 951.80: 10.00 came in that the file does not list. */
    private fun moneyIn() = StatementImport.statement(text("csv-balance-column-iban.csv").replace("931,80", "951,80"))

    // SPEC:R152 SPEC:R107
    @Test
    fun `a row of money in added at a break goes to Savings, never as a refund under a category, marked as added by hand`() {
        val d = world()
        val s = moneyIn()
        val br = Balances.breaks(s).single()
        assertEquals(cents("10.00"), br.missing)
        val added = StatementImport.addedRow(br.id, br.row.date, br.missing, "VERSAMENTO", br.from)
        assertEquals(RowStatus.INCOMING, added.status)
        // a category put on it by mistake files nothing: money in is never a refund here
        val misfiled = filed(added, "cash")
        val rows = review(d, s)
        assertTrue(StatementImport.canConfirm(d, rows + misfiled, listOf(br)))
        assertEquals(cents("10.00"), StatementImport.confirmSummary(d, rows + misfiled).moneyIn)
        val after = StatementImport.confirm(d, rows + misfiled, clock, Ids()::next, listOf(br), s, iban)
        assertEquals(3, after.payments.size, "no refund payment")
        assertTrue(after.payments.none { it.total < 0 })
        assertEquals(0L, com.hazia.tesoriere.payments.Spent.of(after, "cash", "2026-03"))
        val withoutIt = StatementImport.confirm(d, rows + StatementImport.fileIncomplete(br, "x"), clock, Ids()::next, listOf(br), s, iban)
        assertEquals(cents("10.00"), after.savingsAmount - withoutIt.savingsAmount, "the 10.00 came into Savings")
        val t = after.transactions.single { it.addedFrom != null }
        assertEquals(cents("10.00"), t.amount)
        assertEquals(march(4), t.addedFrom)
        assertEquals(march(6), t.date)
    }

    // SPEC:R152 SPEC:R153
    @Test
    fun `the bank row of money in added by hand, arriving later, is suggested as its pair, and pairing records it once`() {
        val d = world()
        val s = moneyIn()
        val br = Balances.breaks(s).single()
        val added = StatementImport.addedRow(br.id, br.row.date, br.missing, "VERSAMENTO", br.from)
        val after = StatementImport.confirm(d, review(d, s) + added, clock, Ids()::next, listOf(br), s, iban)
        val t = after.transactions.single { it.addedFrom != null }
        val bank = BankRow(march(5), cents("10.00"), "VERSAMENTO CONTANTI", null)
        val rv = StatementImport.review(after, listOf(bank), clock.today())
        assertEquals(RowStatus.PAIR, rv.single().status)
        assertEquals(t.id, rv.single().pairPaymentId)
        assertFalse(rv.single().include)
        assertNull(com.hazia.tesoriere.pairing.Pairing.bankPairProblem(after, t.id, rv.single(), null, rv))
        val paired = com.hazia.tesoriere.pairing.Pairing.pairBankWithPayment(after, t.id, rv.single(), null, clock, "tx-p", rv)
        assertEquals(t.id, paired.review.single().pairPaymentId)
        val done = StatementImport.confirm(paired.data, paired.review.map { it.copy(include = true) }, clock, Ids("c")::next)
        assertEquals(after.savingsAmount, done.savingsAmount, "recorded once: Savings moves no more")
        assertNull(done.transactions.single { it.id == t.id }.addedFrom, "paired, it is suggested no more")
        assertEquals(RowStatus.DUPLICATE, StatementImport.review(done, listOf(bank), clock.today()).single().status)
        // of another amount, or before the row ahead of the break, it is money in of its own
        assertEquals(RowStatus.INCOMING, StatementImport.review(after, listOf(bank.copy(amount = cents("10.50"))), clock.today()).single().status)
        assertEquals(RowStatus.INCOMING, StatementImport.review(after, listOf(bank.copy(date = march(3))), clock.today()).single().status)
    }

    // SPEC:R151
    @Test
    fun `an IBAN is read in its groups only, a word after it never taken in`() {
        fun account(line: String) = StatementImport.statement("$line\nData;Descrizione;Importo;Saldo\n06/03/2026;ATM MILANO;-3,50;931,80\n").account
        assertEquals(iban, account("IBAN IT60X0542811101000000123456 EUR"))
        assertEquals(iban, account("IBAN IT60X0542811101000000123456 Intestato a Mario Rossi"))
        assertEquals("DE89370400440532013000", account("IBAN: DE89 3704 0044 0532 0130 00 Kontoinhaber"))
        assertEquals(iban, account("IBAN: IT60 X054 2811 1010 0000 0123 456"))
        assertEquals("GB82WEST12345698765432", account("IBAN GB82 WEST 1234 5698 7654 32 GBP"))
        assertEquals(iban, StatementImport.statement(text("csv-balance-column-iban.csv")).account)
    }

    // SPEC:R151
    @Test
    fun `Change moves the header line to the account picked, so the next file with it is matched to that account`() {
        val h = "Data;Descrizione;Importo;Saldo"
        val d = world().let {
            it.copy(importState = it.importState.copy(accounts = listOf(
                KeptAccount("Current account", h, cents("1000.00"), LocalDate(2026, 11, 30)),
                KeptAccount("Joint account", null, cents("310.00"), LocalDate(2026, 10, 31)),
            )))
        }
        val s = StatementImport.statement("$h\n15/12/2026;BAR CENTRALE;-1,20;1.127,80\n")
        assertEquals("Current account", Balances.account(d, s))
        val after = StatementImport.confirm(d, review(d, s), clock, Ids()::next, emptyList(), s, "Joint account")
        val next = StatementImport.statement("$h\n20/12/2026;EDICOLA DUOMO;-2,00;1.125,80\n")
        assertEquals("Joint account", Balances.account(after, next))
        assertNull(after.importState.accounts.single { it.name == "Current account" }.header)
    }

    /**
     * A layout that sorts one day's rows by value day while its balance column follows booking
     * order: on 5 March FARMACIA was booked first and EDICOLA second, the file lists them the other
     * way. [lines] are oldest first; [newestFirst] writes them the other way up, the day's two rows
     * still listed against their balances.
     */
    private fun sameDay(lines: List<String>, newestFirst: Boolean = false): Statement {
        val body = if (newestFirst) lines.reversed() else lines
        return StatementImport.statement("Data;Descrizione;Importo;Saldo\n" + body.joinToString("\n") + "\n")
    }

    private val coop = "04/03/2026;COOP VIA ROMA 0412;-20,00;980,00"
    private val atm = "06/03/2026;ATM MILANO;-2,00;970,00"

    // SPEC:R150
    @Test
    fun `two rows of one day listed opposite to their balances check clean, the file oldest or newest first`() {
        val oldest = listOf(coop, "05/03/2026;EDICOLA DUOMO;-3,00;972,00", "05/03/2026;FARMACIA CENTRALE;-5,00;975,00", atm)
        assertTrue(Balances.breaks(sameDay(oldest)).isEmpty())
        // newest first, the day's rows again listed against their balances: FARMACIA above EDICOLA
        val newest = listOf(coop, "05/03/2026;FARMACIA CENTRALE;-5,00;975,00", "05/03/2026;EDICOLA DUOMO;-3,00;972,00", atm)
        assertTrue(Balances.breaks(sameDay(newest, newestFirst = true)).isEmpty())
        assertEquals(cents("970.00") to march(6), Balances.closing(sameDay(oldest)))
        // the swapped day first in the file, with no opening balance before it
        assertTrue(Balances.breaks(sameDay(oldest.drop(1))).isEmpty())
    }

    // SPEC:R150
    @Test
    fun `the same two rows on different days still break`() {
        val lines = listOf(coop, "05/03/2026;EDICOLA DUOMO;-3,00;972,00", "06/03/2026;FARMACIA CENTRALE;-5,00;975,00",
            "07/03/2026;ATM MILANO;-2,00;970,00")
        val b = Balances.breaks(sameDay(lines))
        assertTrue(b.isNotEmpty())
        assertEquals("EDICOLA DUOMO", b.first().row.description)
        assertEquals(-cents("5.00"), b.first().missing)
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `a row missing inside a day listed out of order breaks once, by 10_00, at the row after it and from that day`() {
        // booked: FARMACIA -5.00 to 975.00, an unlisted -10.00 to 965.00, EDICOLA -3.00 to 962.00
        val oldest = listOf(coop, "05/03/2026;EDICOLA DUOMO;-3,00;962,00", "05/03/2026;FARMACIA CENTRALE;-5,00;975,00",
            "06/03/2026;ATM MILANO;-2,00;960,00")
        val newest = listOf(coop, "05/03/2026;FARMACIA CENTRALE;-5,00;975,00", "05/03/2026;EDICOLA DUOMO;-3,00;962,00",
            "06/03/2026;ATM MILANO;-2,00;960,00")
        for (s in listOf(sameDay(oldest), sameDay(newest, newestFirst = true))) {
            val b = Balances.breaks(s).single()
            assertEquals("EDICOLA DUOMO", b.row.description)
            assertEquals(-cents("10.00"), b.missing)
            assertEquals(cents("962.00"), b.fileBalance)
            assertEquals(cents("972.00"), b.rowsBalance)
            assertEquals(march(5), b.from)
        }
    }

    // SPEC:R150
    @Test
    fun `the closing balance is the one the walk ends at, on a newest day listed out of booking order`() {
        // the file ends on 5 March, its two rows listed against their balances
        val endsOnFifth = listOf(coop, "05/03/2026;EDICOLA DUOMO;-3,00;972,00", "05/03/2026;FARMACIA CENTRALE;-5,00;975,00")
        assertTrue(Balances.breaks(sameDay(endsOnFifth)).isEmpty())
        assertEquals(cents("972.00") to march(5), Balances.closing(sameDay(endsOnFifth)))
        // a file of one day, newest first, with no closing line
        val oneDay = listOf("05/03/2026;FARMACIA CENTRALE;-5,00;975,00", "05/03/2026;EDICOLA DUOMO;-3,00;972,00")
        assertTrue(Balances.breaks(sameDay(oneDay, newestFirst = true)).isEmpty())
        assertEquals(cents("972.00") to march(5), Balances.closing(sameDay(oneDay, newestFirst = true)))
    }

    private val opening100 = "04/03/2026;COOP VIA ROMA 0412;-20,00;100,00"

    /** On 5 March a purchase and its refund pass through 100.00 twice: booked A, B, C, listed C, A, B. */
    private val refundDay = listOf(
        "05/03/2026;MERCATO VERDE;-20,00;80,00",
        "05/03/2026;OTTICA BRERA;-50,00;50,00",
        "05/03/2026;STORNO OTTICA BRERA;50,00;100,00",
    )

    // SPEC:R150
    @Test
    fun `a day whose balance passes through one figure twice checks clean in the order that chains it`() {
        val s = sameDay(listOf(opening100) + refundDay)
        assertTrue(Balances.breaks(s).isEmpty())
        assertEquals(cents("80.00") to march(5), Balances.closing(s))
        assertTrue(Balances.breaks(sameDay(listOf(opening100) + refundDay + "06/03/2026;ATM MILANO;-2,00;78,00")).isEmpty())
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `one row missing on such a day breaks once, at the row after it, by the money it lacks`() {
        // booked A -50 to 50, B +50 to 100, C -20 to 80, an unlisted -10.00 to 70, D -5.00 to 65
        val s = sameDay(listOf(opening100) + refundDay + "05/03/2026;BAR CENTRALE;-5,00;65,00")
        val b = Balances.breaks(s).single()
        assertEquals("BAR CENTRALE", b.row.description)
        assertEquals(-cents("10.00"), b.missing)
        assertEquals(cents("65.00"), b.fileBalance)
        assertEquals(cents("75.00"), b.rowsBalance)
        assertEquals(march(5), b.from)
    }

    // SPEC:R150
    @Test
    fun `a day of any length whose balance passes one figure twice checks clean, and one where nothing chains is walked as listed, quickly`() {
        // after MERCATO VERDE, single euros out down to 80.00 less the padding: 12, 13 and 43 rows of one day
        fun padded(n: Int) = listOf(opening100) + refundDay + (1..n).map { "05/03/2026;PARCHIMETRO $it;-1,00;${80 - it},00" }
        for (n in listOf(9, 10, 40)) {
            assertTrue(Balances.breaks(sameDay(padded(n))).isEmpty(), "${n + 3} rows")
            assertEquals(cents("${80 - n}.00") to march(5), Balances.closing(sameDay(padded(n))))
        }
        // a long day where nothing chains is walked as listed, every row breaking, in little time
        val long = listOf(opening100) + (1..80).map { "05/03/2026;RIGA $it;-1,00;${(it * 3) % 97 + 200},00" }
        val start = kotlin.time.TimeSource.Monotonic.markNow()
        val breaks = Balances.breaks(sameDay(long))
        assertTrue(start.elapsedNow() < kotlin.time.Duration.parse("5s"), "took ${start.elapsedNow()}")
        assertEquals((1..80).map { "RIGA $it" }, breaks.map { it.row.description })
    }

    // SPEC:R150
    @Test
    fun `a day of 12 rows with no full chain and no opening balance breaks once, where the row is missing, in little time`() {
        // booked: OTTICA -50 to 50, STORNO +50 to 100, MERCATO -20 to 80, an unlisted -10.00 to 70, then nine single euros out;
        // listed MERCATO first, and the file's first day, so no balance stands before it
        val day = listOf("05/03/2026;MERCATO VERDE;-20,00;80,00", "05/03/2026;OTTICA BRERA;-50,00;50,00", "05/03/2026;STORNO OTTICA BRERA;50,00;100,00") +
            (1..9).map { "05/03/2026;PARCHIMETRO $it;-1,00;${70 - it},00" }
        val s = sameDay(day)
        assertEquals(12, s.rows.size)
        val start = kotlin.time.TimeSource.Monotonic.markNow()
        val b = Balances.breaks(s)
        val took = start.elapsedNow()
        assertTrue(took < kotlin.time.Duration.parse("2s"), "took $took")
        // as listed it breaks twice; with no balance before the day, the start comes from the rows' balances
        val one = b.single()
        assertEquals("PARCHIMETRO 1", one.row.description)
        assertEquals(-cents("10.00"), one.missing)
    }

    /** From 100.00 on 5 March, +10.00 at 100.00 listed above -10.00 at 90.00. */
    private val upDown = listOf("05/03/2026;BONIFICO DA M. ROSSI;10,00;100,00", "05/03/2026;EDICOLA DUOMO;-10,00;90,00")

    // SPEC:R150 SPEC:R152
    @Test
    fun `mid-file, a day whose next row starts from 90_00 breaks once inside it, at the +10_00 row, missing -10_00`() {
        val s = sameDay(listOf(opening100) + upDown + "06/03/2026;ATM MILANO;-5,00;85,00")
        val b = Balances.breaks(s).single()
        assertEquals("BONIFICO DA M. ROSSI", b.row.description)
        assertEquals(-cents("10.00"), b.missing)
        assertEquals(cents("100.00"), b.fileBalance)
        assertEquals(cents("110.00"), b.rowsBalance)
        assertEquals(cents("85.00") to march(6), Balances.closing(s))
    }

    // SPEC:R150
    @Test
    fun `the same day with the next row starting from 100_00 is a swap and checks clean, as on the file's last day with no closing line`() {
        assertTrue(Balances.breaks(sameDay(listOf(opening100) + upDown + "06/03/2026;ATM MILANO;-5,00;95,00")).isEmpty())
        val last = sameDay(listOf(opening100) + upDown)
        assertTrue(Balances.breaks(last).isEmpty())
        assertEquals(cents("100.00") to march(5), Balances.closing(last))
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `on the file's last day the closing line is the target, so a closing balance of 90_00 breaks the +10_00 row, not the closing line`() {
        val read = sameDay(listOf(opening100) + upDown)
        val s = read.copy(balances = read.balances!!.copy(closing = cents("90.00")))
        val b = Balances.breaks(s).single()
        assertEquals("BONIFICO DA M. ROSSI", b.row.description)
        assertFalse(b.closingLine)
        assertEquals(-cents("10.00"), b.missing)
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `a closing line that disagrees breaks at the last row of the order walked, not the last one listed`() {
        // the day walks EDICOLA then BONIFICO, ending at 100.00; the closing line says 95.00
        val read = sameDay(listOf(opening100) + upDown)
        val s = read.copy(balances = read.balances!!.copy(closing = cents("95.00")))
        val b = Balances.breaks(s).single()
        assertTrue(b.closingLine)
        assertEquals("BONIFICO DA M. ROSSI", b.row.description)
        assertEquals(BreakId(1, closingLine = true), b.id)
        assertEquals(-cents("5.00"), b.missing)
    }

    // SPEC:R150
    @Test
    fun `a next day of two rows that chain from one balance only sets where the day before ends`() {
        // 6 March listed -3.00 at 82.00 above -5.00 at 85.00: it can only start from 90.00, so 5 March ends there
        val s = sameDay(listOf(opening100) + upDown + listOf("06/03/2026;EDICOLA DUOMO;-3,00;82,00", "06/03/2026;FARMACIA CENTRALE;-5,00;85,00"))
        val b = Balances.breaks(s).single()
        assertEquals("BONIFICO DA M. ROSSI", b.row.description)
        assertEquals(-cents("10.00"), b.missing)
        assertEquals(cents("82.00") to march(6), Balances.closing(s))
    }

    // SPEC:R150
    @Test
    fun `with no opening balance, a day ends where a next day that closes on itself can start, and both check clean`() {
        // 5 March: +10.00 at 100.00 listed above -10.00 at 90.00; 6 March a refund and a purchase, from 100.00 back to it
        val s = sameDay(upDown + listOf("06/03/2026;RIMBORSO PEDAGGIO;5,00;105,00", "06/03/2026;PEDAGGIO A4;-5,00;100,00"))
        assertTrue(Balances.breaks(s).isEmpty())
        assertEquals(cents("100.00") to march(6), Balances.closing(s))
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `a day with a break ends where a next day that closes on itself can start, so the file breaks once, by -30_00`() {
        // from 100.00, 5 March: -10.00 at 90.00, +10.00 at 60.00, -10.00 at 50.00; 6 March from 60.00 back to it
        val s = sameDay(listOf(opening100, "05/03/2026;EDICOLA DUOMO;-10,00;90,00", "05/03/2026;BONIFICO DA M. ROSSI;10,00;60,00",
            "05/03/2026;FARMACIA CENTRALE;-10,00;50,00", "06/03/2026;RIMBORSO PEDAGGIO;5,00;65,00", "06/03/2026;PEDAGGIO A4;-5,00;60,00"))
        val b = Balances.breaks(s).single()
        assertEquals("FARMACIA CENTRALE", b.row.description)
        assertEquals(-cents("30.00"), b.missing)
        assertEquals(cents("60.00") to march(6), Balances.closing(s))
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `with no opening balance, a day ends where a next day that needs a break itself can start`() {
        // 6 March leaves 100.00 and 52.00, which no order joins: 5 March ends at 100.00 and the file breaks once, at PARCHIMETRO
        val s = sameDay(upDown + listOf("06/03/2026;PEDAGGIO A4;-5,00;95,00", "06/03/2026;PARCHIMETRO;-2,00;50,00"))
        val b = Balances.breaks(s).single()
        assertEquals("PARCHIMETRO", b.row.description)
        assertEquals(-cents("43.00"), b.missing)
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `a day needing a break starts away from where it must end, so the day before ends there and the file breaks once`() {
        // 6 March holds 100.00 to 110.00 and, apart, 90.00 to 70.00, and must end at 70.00, where 7 March starts:
        // it starts from 100.00, not 90.00, so 5 March, closed on itself, ends at 100.00
        val rows = listOf(
            Triple(5, "-20.00", "80.00"), Triple(5, "-10.00", "70.00"), Triple(5, "10.00", "100.00"), Triple(5, "20.00", "90.00"),
            Triple(6, "5.00", "110.00"), Triple(6, "-20.00", "70.00"), Triple(6, "5.00", "105.00"),
            Triple(7, "-20.00", "70.00"), Triple(7, "20.00", "90.00"))
        val s = Statement(rows.mapIndexed { i, (d, a, _) -> BankRow(march(d), cents(a), "PAGAMENTO $i", null) },
            StatementBalances(opening = null, closing = cents("70.00"), column = rows.map { cents(it.third) }))
        val b = Balances.breaks(s).single()
        assertEquals(march(6), b.row.date)
        assertEquals(cents("70.00") to march(7), Balances.closing(s))
    }

    // SPEC:R150 SPEC:R152
    @Test
    fun `a day needing a break starts on a loop apart from where it must end, so the file with no balances given breaks once`() {
        // 6 March holds the loop 100.00 to 120.00 and back and, apart, 95.00 to 75.00, where 7 March starts: it starts
        // on the loop at 100.00, so 5 March, closed on itself, ends there, and only the jump to 95.00 breaks
        val rows = listOf(
            Triple(5, "5.00", "100.00"), Triple(5, "-5.00", "95.00"), Triple(5, "20.00", "100.00"), Triple(5, "-20.00", "80.00"),
            Triple(6, "-20.00", "100.00"), Triple(6, "20.00", "120.00"), Triple(6, "-20.00", "75.00"),
            Triple(7, "5.00", "75.00"), Triple(7, "20.00", "95.00"), Triple(7, "-5.00", "70.00"))
        val s = Statement(rows.mapIndexed { i, (d, a, _) -> BankRow(march(d), cents(a), "PAGAMENTO $i", null) },
            StatementBalances(column = rows.map { cents(it.third) }))
        assertEquals(march(6), Balances.breaks(s).single().row.date)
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

    // SPEC:R150
    @Test
    fun `the check from the previous statement takes the closing balance worked out when the file was read, not walking again`() {
        val d = kept(world())
        val s = april("264.70")
        val closing = Balances.closing(s)!!
        assertEquals(Balances.sinceLast(d, s, iban), Balances.sinceLast(d, s, iban, closing))
        // the closing given is the one used: 10.00 more than the walk's, and the two statements agree
        assertNull(Balances.sinceLast(d, s, iban, closing.first + cents("10.00") to closing.second))
        assertNull(Balances.sinceLast(d, s, iban, null))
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
        val afterFebruary = StatementImport.confirm(after, review(after, february), clock, Ids("f")::next, emptyList(), february, Balances.account(after, february))
        assertTrue(afterFebruary !== after, "Confirm went through")
        assertEquals(after.importState.accounts, afterFebruary.importState.accounts)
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

    // --- several rows at one break (SPEC R152) ---

    // SPEC:R150 SPEC:R152 SPEC:R154
    @Test
    fun `what is left at a -10_00 break is signed, -4_00 after a -6_00 row, +40_00 after a -50_00 row, none once covered`() {
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val br = Balances.breaks(s).single()
        assertEquals(-cents("10.00"), Balances.left(br, emptyList()))
        val six = filed(StatementImport.addedRow(br.id, march(6), -cents("6.00"), "Parcheggio Duomo", br.from), "cash")
        assertEquals(-cents("4.00"), Balances.left(br, listOf(six)))
        val fifty = filed(StatementImport.addedRow(br.id, march(6), -cents("50.00"), "Ottica Brera", br.from), "health")
        assertEquals(cents("40.00"), Balances.left(br, listOf(fifty)), "past the break: money in is left to add")
        val forty = StatementImport.addedRow(br.id, march(6), cents("40.00"), "Rimborso cena", br.from)
        assertEquals(0L, Balances.left(br, listOf(fifty, forty)))
        // a row unticked counts for nothing, nor does a row added at another break
        assertEquals(-cents("10.00"), Balances.left(br, listOf(six.copy(include = false))))
        val elsewhere = StatementImport.addedRow(BreakId(s.rows.lastIndex), march(4), -cents("6.00"), "X", march(4))
        assertEquals(-cents("10.00"), Balances.left(br, listOf(elsewhere)))
    }

    // SPEC:R150 SPEC:R152 SPEC:R154
    @Test
    fun `File incomplete sets aside only what is left, of either sign, and with the rows it turns Confirm on`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val br = Balances.breaks(s).single()
        val rows = review(d, s)
        val six = filed(StatementImport.addedRow(br.id, march(6), -cents("6.00"), "Parcheggio Duomo", br.from), "cash")
        assertFalse(StatementImport.canConfirm(d, rows + six, listOf(br)), "4.00 is still missing")
        val rest = StatementImport.fileIncomplete(br, "Export cut short", rows + six)
        assertEquals(-cents("4.00"), rest.row.amount)
        assertTrue(StatementImport.canConfirm(d, rows + six + rest, listOf(br)))
        assertEquals(ConfirmSummary(4, cents("64.20"), 0, cents("4.00")), StatementImport.confirmSummary(d, rows + six + rest))
        val after = StatementImport.confirm(d, rows + six + rest, clock, Ids()::next, listOf(br), s, iban)
        assertEquals(-cents("4.00"), after.importState.setAside.single().amount)
        assertEquals(cents("6.00"), after.payments.single { it.payee == "Parcheggio Duomo" }.total)
        // past the break, what is left is money in, set aside as such
        val fifty = filed(StatementImport.addedRow(br.id, march(6), -cents("50.00"), "Ottica Brera", br.from), "health")
        val over = StatementImport.fileIncomplete(br, "Export cut short", rows + fifty)
        assertEquals(cents("40.00"), over.row.amount)
        assertTrue(StatementImport.canConfirm(d, rows + fifty + over, listOf(br)))
        // with no row added it is the whole difference, as before
        assertEquals(br.missing, StatementImport.fileIncomplete(br, "x", rows).row.amount)
        // a File incomplete given before is not counted in what is left: it is set aside again in its place
        assertEquals(-cents("4.00"), StatementImport.fileIncomplete(br, "y", rows + six + rest).row.amount)
    }

    // SPEC:R150 SPEC:R152 SPEC:R107
    @Test
    fun `a -50_00 row out and a +40_00 row in cover a -10_00 break, and Confirm records a payment and money in to Savings, both added by hand`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val br = Balances.breaks(s).single()
        val rows = review(d, s)
        val fifty = filed(StatementImport.addedRow(br.id, march(5), -cents("50.00"), "Ottica Brera", br.from), "health")
        val forty = StatementImport.addedRow(br.id, march(6), cents("40.00"), "Rimborso cena", br.from)
        assertFalse(StatementImport.canConfirm(d, rows + fifty, listOf(br)), "past the break by 40.00")
        assertFalse(StatementImport.canConfirm(d, rows + forty, listOf(br)), "the other way by 50.00")
        // in either order
        assertTrue(StatementImport.canConfirm(d, rows + forty + fifty, listOf(br)))
        assertTrue(StatementImport.canConfirm(d, rows + fifty + forty, listOf(br)))
        assertEquals(ConfirmSummary(5, cents("108.20"), cents("40.00")),StatementImport.confirmSummary(d, rows + fifty + forty))
        val after = StatementImport.confirm(d, rows + fifty + forty, clock, Ids()::next, listOf(br), s, iban)
        val p = after.payments.single { it.payee == "Ottica Brera" }
        assertTrue(p.byHand)
        assertNull(p.bankKeys)
        assertEquals(march(4), p.addedFrom)
        assertEquals(cents("50.00"), p.total)
        val t = after.transactions.single { it.addedFrom != null }
        assertEquals(cents("40.00"), t.amount)
        assertEquals("savings", t.key, "money in to Savings")
        assertEquals(march(4), t.addedFrom)
        assertEquals(3, after.importState.importedKeys.size, "the rows added by hand keep no keys")
    }

    // SPEC:R152 SPEC:R153
    @Test
    fun `two rows added at one break each pair with their own bank row later, on their own amount, from the break's earliest day`() {
        val d = world()
        val s = StatementImport.statement(text("csv-balance-column-iban.csv"))
        val br = Balances.breaks(s).single()
        val six = filed(StatementImport.addedRow(br.id, march(6), -cents("6.00"), "Parcheggio Duomo", br.from), "cash")
        val four = filed(StatementImport.addedRow(br.id, march(6), -cents("4.00"), "Edicola Duomo", br.from), "food")
        val after = StatementImport.confirm(d, review(d, s) + six + four, clock, Ids()::next, listOf(br), s, iban)
        val p6 = after.payments.single { it.payee == "Parcheggio Duomo" }
        val p4 = after.payments.single { it.payee == "Edicola Duomo" }
        assertEquals(march(4), p6.addedFrom)
        assertEquals(march(4), p4.addedFrom)
        val later = listOf(BankRow(march(5), -cents("4.00"), "EDICOLA", null), BankRow(march(4), -cents("6.00"), "PARCHEGGIO", null))
        val rv = StatementImport.review(after, later, clock.today())
        assertEquals(listOf(RowStatus.PAIR, RowStatus.PAIR), rv.map { it.status })
        assertEquals(listOf(p4.id, p6.id), rv.map { it.pairPaymentId }, "each on its own amount")
        // before the row ahead of the break it is a row of its own
        assertEquals(RowStatus.READY, StatementImport.review(after, listOf(BankRow(march(3), -cents("4.00"), "EDICOLA", null)), clock.today()).single().status)
    }

    // --- a break is its row's place in the file, not the row's contents (SPEC R150, R152) ---

    /** Two equal rows of 5 March, BAR CENTRALE -1.20, each after an unlisted -10.00. */
    private fun twins() = sameDay(listOf(
        "04/03/2026;COOP VIA ROMA 0412;-20,00;980,00",
        "05/03/2026;BAR CENTRALE;-1,20;968,80",
        "05/03/2026;BAR CENTRALE;-1,20;957,60",
    ))

    // SPEC:R150 SPEC:R152 SPEC:R154
    @Test
    fun `two equal rows each after a missing -10_00 are two breaks, and Confirm stays off until both are covered`() {
        val d = world()
        val s = twins()
        val breaks = Balances.breaks(s)
        assertEquals(listOf(-cents("10.00"), -cents("10.00")), breaks.map { it.missing })
        assertEquals(breaks[0].row, breaks[1].row, "the two rows are equal")
        assertEquals(listOf(BreakId(1), BreakId(2)), breaks.map { it.id }, "each break is its own row's place in the file")
        val rows = review(d, s)
        val first = filed(StatementImport.addedRow(breaks[0].id, march(5), -cents("10.00"), "PRELIEVO", breaks[0].from), "cash")
        assertEquals(0L, Balances.left(breaks[0], listOf(first)))
        assertEquals(-cents("10.00"), Balances.left(breaks[1], listOf(first)), "a row added at one break covers nothing at the other")
        assertFalse(StatementImport.canConfirm(d, rows + first, breaks))
        val second = filed(StatementImport.addedRow(breaks[1].id, march(5), -cents("10.00"), "PRELIEVO", breaks[1].from), "cash")
        assertTrue(StatementImport.canConfirm(d, rows + first + second, breaks))
        assertEquals(2, StatementImport.confirm(d, rows + first + second, clock, Ids()::next, breaks, s, null).payments.count { it.byHand })
        // File incomplete at the second break sets aside its own 10.00, the first's row not counted
        val aside = StatementImport.fileIncomplete(breaks[1], "Export cut short", rows + first)
        assertEquals(-cents("10.00"), aside.row.amount)
        assertTrue(StatementImport.canConfirm(d, rows + first + aside, breaks))
    }

    /** ATM MILANO, the last row, breaks by -10.00, and the closing line disagrees by a further -5.00. */
    private fun lastAndClosing() = StatementImport.statement(
        "Data;Descrizione;Importo;Saldo\n04/03/2026;COOP VIA ROMA 0412;-20,00;980,00\n06/03/2026;ATM MILANO;-2,00;968,00\nSaldo finale;;963,00\n")

    // SPEC:R150 SPEC:R152 SPEC:R154
    @Test
    fun `the last row breaking and the closing line disagreeing are two breaks on one row, each covered on its own`() {
        val d = world()
        val s = lastAndClosing()
        val breaks = Balances.breaks(s)
        assertEquals(listOf(-cents("10.00"), -cents("5.00")), breaks.map { it.missing })
        assertEquals(listOf("ATM MILANO", "ATM MILANO"), breaks.map { it.row.description })
        assertEquals(listOf(BreakId(1), BreakId(1, closingLine = true)), breaks.map { it.id })
        val rows = review(d, s)
        val ten = filed(StatementImport.addedRow(breaks[0].id, march(6), -cents("10.00"), "PRELIEVO", breaks[0].from), "cash")
        assertFalse(StatementImport.canConfirm(d, rows + ten, breaks))
        assertEquals(-cents("5.00"), Balances.left(breaks[1], listOf(ten)))
        val five = filed(StatementImport.addedRow(breaks[1].id, march(6), -cents("5.00"), "EDICOLA DUOMO", breaks[1].from), "cash")
        assertTrue(StatementImport.canConfirm(d, rows + ten + five, breaks))
        // or the closing line's 5.00 set aside as File incomplete
        val aside = StatementImport.fileIncomplete(breaks[1], "Export cut short", rows + ten)
        assertEquals(-cents("5.00"), aside.row.amount)
        assertTrue(StatementImport.canConfirm(d, rows + ten + aside, breaks))
    }
}
