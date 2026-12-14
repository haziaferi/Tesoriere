package com.hazia.tesoriere.pairing

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.statements.BankRow
import com.hazia.tesoriere.statements.ReviewRow
import com.hazia.tesoriere.statements.RowStatus
import com.hazia.tesoriere.statements.StatementImport
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A payment logged by hand and its bank row (SPEC R153); every payee and figure is made up, R153's own. */
class HandLoggedPairTest {
    private val clock = TestClock(LocalDate(2026, 3, 16))
    private fun on(day: Int) = LocalDate(2026, 3, day)

    private fun world(): ProfileData = profile(categories = listOf(category("food", "Food"), category("home", "Household"))).copy(
        receiptSettings = Fixture.receiptSettings(),
    )

    /** Savings 1,000.00 less a 1.20 coffee logged by hand on 10 March under Food. */
    private fun coffee(d: ProfileData = world(), total: String = "1.20", day: Int = 10, id: String = "coffee"): ProfileData =
        Payments.record(d, PaymentDraft(on(day), cents(total), PaymentSource.Savings, "Bar Centrale", listOf(Part("food", cents(total)))), clock, id)

    private fun bar(amount: String, day: Int) = BankRow(on(day), -cents(amount), "BAR CENTRALE", null)

    private fun review(d: ProfileData, vararg rows: BankRow): List<ReviewRow> = StatementImport.review(d, rows.toList(), clock.today())

    // SPEC:R153 SPEC:R38
    @Test fun `a payment logged by hand and its bank row record one payment`() {
        val d0 = coffee()
        assertEquals(cents("998.80"), d0.savingsAmount)
        val rv = review(d0, bar("1.20", 12))
        val row = rv.single()
        assertEquals(RowStatus.PAIR, row.status)
        assertEquals("coffee", row.pairPaymentId)
        assertFalse(row.include)
        val paired = Pairing.pairBankWithPayment(d0, "coffee", row, null, clock, "tx-1", rv)
        // Confirm after the pair records nothing more, ticked or not
        val d1 = StatementImport.confirm(paired.data, paired.review.map { it.copy(include = true) }, clock) { "x" }
        val p = d1.payments.single()
        assertEquals(cents("1.20"), p.total)
        assertEquals(on(10), p.date)
        assertEquals(listOf(Part("food", cents("1.20"))), p.parts)
        assertEquals(row.keys, p.bankKeys)
        assertTrue(p.byHand, "logged by hand, kept as a mark")
        assertEquals(cents("998.80"), d1.savingsAmount)
        assertEquals(cents("1.20"), Spent.of(d1, "food", "2026-03"))
        assertEquals(RowStatus.DUPLICATE, review(d1, bar("1.20", 12)).single().status)
    }

    // SPEC:R153
    @Test fun `the same row 4 days after the coffee, or of -1_30, arrives READY`() {
        val d0 = coffee()
        assertEquals(RowStatus.READY, review(d0, bar("1.20", 14)).single().status)
        assertEquals(RowStatus.READY, review(d0, bar("1.30", 12)).single().status)
        assertEquals(RowStatus.PAIR, review(d0, bar("1.20", 13)).single().status)
        assertEquals(RowStatus.READY, review(d0, bar("1.20", 9)).single().status)
    }

    // SPEC:R153 SPEC:R40 SPEC:R39
    @Test fun `the -1_30 row paired by hand gives one payment of 1_30 with a 0_10 part the user files`() {
        val d0 = coffee()
        val rv = review(d0, bar("1.30", 12))
        val row = rv.single()
        assertEquals(PairProblem.DIFFERENCE_UNFILED, Pairing.bankPairProblem(d0, "coffee", row, null, rv))
        val d1 = Pairing.pairBankWithPayment(d0, "coffee", row, "home", clock, "tx-1", rv).data
        val p = d1.payments.single()
        assertEquals(cents("1.30"), p.total)
        assertEquals(listOf(Part("food", cents("1.20")), Part("home", cents("0.10"), difference = true)), p.parts)
        assertEquals(cents("998.70"), d1.savingsAmount)
    }

    // SPEC:R153 SPEC:R128
    @Test fun `unpaired, the coffee stands as logged and its row arrives as new`() {
        val d0 = coffee()
        val rv = review(d0, bar("1.30", 12))
        val paired = Pairing.pairBankWithPayment(d0, "coffee", rv.single(), "home", clock, "tx-1", rv).data
        assertNull(Pairing.unpairProblem(paired, "coffee"))
        val d1 = Pairing.unpair(paired, "coffee", clock, "tx-2", emptyList())
        val p = d1.payments.single()
        assertEquals(cents("1.20"), p.total)
        assertEquals(listOf(Part("food", cents("1.20"))), p.parts)
        assertNull(p.bankKeys)
        assertEquals(on(10), p.date)
        assertEquals(cents("998.80"), d1.savingsAmount)
        // of 1.30, it meets the 1.20 coffee at no equal total: a row to record
        val again = review(d1, bar("1.30", 12)).single()
        assertEquals(RowStatus.READY, again.status)
        assertTrue(again.include)
        assertNull(again.pairPaymentId)
    }

    // SPEC:R118 SPEC:R153
    @Test fun `a hand-logged 1_20 and a 1_20 receipt payment of 10 March - the one row of 11 March names the receipt's payment`() {
        val d0 = coffee()
        val file = receipt("rc-1", "Bar Centrale", on(10), line("espresso", "1.20", "ch-food", "Food"))
        val d1 = Receipts.confirm(Fixture.receiptApp, d0, Receipts.open(d0, file), clock, "pay-r")
        val row = review(d1, bar("1.20", 11)).single()
        assertEquals(RowStatus.PAIR, row.status)
        assertEquals("pay-r", row.pairPaymentId)
        // with two rows, the second takes the coffee, after the receipt's payment took its row
        val two = review(d1, bar("1.20", 11), BankRow(on(12), -cents("1.20"), "BAR CENTRALE 2", null))
        assertEquals(setOf("pay-r", "coffee"), two.mapNotNull { it.pairPaymentId }.toSet())
    }

    // SPEC:R153
    @Test fun `of two hand-logged coffees, the row names the one nearest its day`() {
        val d0 = coffee(coffee(id = "early", day = 9), id = "late", day = 11)
        assertEquals("late", review(d0, bar("1.20", 12)).single().pairPaymentId)
    }

    // SPEC:R153
    @Test fun `a refund, or a payment holding bank keys already, is never named`() {
        val refund = Payments.record(world(), PaymentDraft(on(10), -cents("1.20"), PaymentSource.Savings, "Bar Centrale", listOf(Part("food", -cents("1.20")))), clock, "r")
        assertEquals(RowStatus.READY, review(refund, bar("1.20", 12)).single().status)
        val d0 = coffee()
        val keyed = d0.copy(payments = d0.payments.map { it.copy(bankKeys = StatementImport.keys(bar("1.20", 10))) })
        assertEquals(RowStatus.READY, review(keyed, bar("1.20", 12)).single().status)
    }

    // SPEC:R129 SPEC:R153
    @Test fun `a 1_20 coffee logged by hand and its -1_20 row recorded on its own, merged, is one payment with the coffee's day and parts and the row's keys`() {
        val d0 = coffee()
        val rv = review(d0, bar("1.20", 12)).map { it.copy(pairPaymentId = null, include = true, draft = StatementImport.draft(it.row, listOf(Part("food", cents("1.20"))))) }
        val d1 = StatementImport.confirm(d0, rv, clock) { "bank" }
        assertEquals(cents("997.60"), d1.savingsAmount)
        assertNull(Pairing.mergeProblem(d1, "coffee", "bank", null))
        val d2 = Pairing.merge(d1, "coffee", "bank", null, clock, "tx-a", "tx-b")
        val p = d2.payments.single()
        assertEquals("coffee", p.id)
        assertEquals(on(10), p.date)
        assertEquals(listOf(Part("food", cents("1.20"))), p.parts)
        assertEquals(rv.single().keys, p.bankKeys)
        assertTrue(p.byHand)
        assertEquals(cents("998.80"), d2.savingsAmount)
        // unpaired after the merge, the coffee stands alone and the row arrives as new
        val d3 = Pairing.unpair(d2, "coffee", clock, "tx-c", emptyList())
        assertNull(d3.payments.single().bankKeys)
        // the coffee, logged by hand again, is the row's suggested pair once more
        val again = review(d3, bar("1.20", 12)).single()
        assertEquals(RowStatus.PAIR, again.status)
        assertEquals("coffee", again.pairPaymentId)
    }
}
