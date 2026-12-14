package com.hazia.tesoriere.statements

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.Ids
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.receipts.Receipts
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A reason for a row the tests leave unticked, as R154 asks of every such row. */
internal val LEFT = SetAside(SetAsideReason.ALREADY_COUNTED)

/** A bank row left unticked, set aside with a reason (SPEC R154, R107, R26); every payee and figure is made up, R154's own. */
class SetAsideTest {
    private val clock = TestClock(LocalDate(2026, 3, 31))
    private fun on(day: Int) = LocalDate(2026, 3, day)

    private fun world(): ProfileData = profile(categories = listOf(category("home", "Household"), category("food", "Food")))

    private val giro = BankRow(on(9), -cents("500.00"), "GIROCONTO", null)
    private val coffee = BankRow(on(10), -cents("4.50"), "BAR CENTRALE", null)
    private val salary = BankRow(on(11), cents("80.00"), "BONIFICO DA M. ROSSI", null)

    private fun review(d: ProfileData, vararg rows: BankRow) = StatementImport.review(d, rows.toList(), clock.today())

    private fun List<ReviewRow>.at(r: BankRow, change: (ReviewRow) -> ReviewRow) = map { if (it.row == r) change(it) else it }

    private fun filed(r: ReviewRow, category: String) = r.copy(draft = StatementImport.draft(r.row, listOf(Part(category, -r.row.amount))))

    // SPEC:R154 SPEC:R107
    @Test fun `GIROCONTO -500_00 left unticked keeps Confirm off, and set aside as Between my own accounts names 500_00 set aside, Savings not moving`() {
        val d0 = world()
        val rv = review(d0, giro, coffee).at(coffee) { filed(it, "food") }
        assertEquals(RowStatus.READY, rv.first { it.row == giro }.status)
        val open = rv.at(giro) { it.copy(include = false) }
        assertFalse(StatementImport.canConfirm(d0, open), "a row left unticked with no reason")
        assertEquals(1, StatementImport.rowsNeedingReason(open))
        assertEquals(d0, StatementImport.confirm(d0, open, clock, Ids()::next))
        val aside = open.at(giro) { it.copy(setAside = SetAside(SetAsideReason.BETWEEN_OWN_ACCOUNTS)) }
        assertTrue(StatementImport.canConfirm(d0, aside))
        assertEquals(ConfirmSummary(1, cents("4.50"), 0, cents("500.00")), StatementImport.confirmSummary(d0, aside))
        val d1 = StatementImport.confirm(d0, aside, clock, Ids()::next)
        assertEquals(cents("995.50"), d1.savingsAmount, "only the coffee moves Savings")
        assertEquals(1, d1.payments.size)
        // the row set aside counts in no spent: Household holds nothing, Food only the coffee
        assertEquals(0L, Spent.of(d1, "home", "2026-03"))
        assertEquals(cents("4.50"), Spent.of(d1, "food", "2026-03"))
        val kept = d1.importState.setAside.single()
        assertEquals(StatementImport.keys(giro), kept.keys)
        assertEquals(SetAsideReason.BETWEEN_OWN_ACCOUNTS, kept.reason)
    }

    // SPEC:R154 SPEC:R26 SPEC:R107
    @Test fun `the next import offers the row SET_ASIDE, unticked, and ticked under Household it is recorded and its reason released`() {
        val d0 = world()
        val d1 = StatementImport.confirm(d0, review(d0, giro).at(giro) { it.copy(include = false, setAside = SetAside(SetAsideReason.BETWEEN_OWN_ACCOUNTS)) }, clock, Ids()::next)
        val again = review(d1, giro).single()
        assertEquals(RowStatus.SET_ASIDE, again.status)
        assertFalse(again.include)
        assertEquals(SetAside(SetAsideReason.BETWEEN_OWN_ACCOUNTS), again.setAside)
        // left as it is, it needs no new reason, and nothing is recorded
        assertEquals(0, StatementImport.rowsNeedingReason(listOf(again)))
        assertEquals(ConfirmSummary(0, 0, 0, 0), StatementImport.confirmSummary(d1, listOf(again)))
        val d2 = StatementImport.confirm(d1, listOf(filed(again, "home").copy(include = true)), clock, Ids("b")::next)
        assertEquals(cents("500.00"), d2.payments.single().total)
        assertEquals(cents("500.00"), d1.savingsAmount - d2.savingsAmount)
        assertTrue(d2.importState.setAside.isEmpty(), "its reason released")
        assertEquals(RowStatus.DUPLICATE, review(d2, giro).single().status)
    }

    // SPEC:R154
    @Test fun `a row set aside as Other with no note keeps Confirm off, and with a note turns it on`() {
        val d0 = world()
        val rv = review(d0, giro).at(giro) { it.copy(include = false, setAside = SetAside(SetAsideReason.OTHER)) }
        assertFalse(StatementImport.canConfirm(d0, rv))
        assertFalse(StatementImport.canConfirm(d0, rv.at(giro) { it.copy(setAside = SetAside(SetAsideReason.OTHER, "  ")) }))
        val noted = rv.at(giro) { it.copy(setAside = SetAside(SetAsideReason.OTHER, "Loan to my brother")) }
        assertTrue(StatementImport.canConfirm(d0, noted))
        assertEquals("Loan to my brother", StatementImport.confirm(d0, noted, clock, Ids()::next).importState.setAside.single().note)
    }

    // SPEC:R154 SPEC:R107
    @Test fun `money in left unticked needs a reason too, and set aside moves nothing`() {
        val d0 = world()
        val rv = review(d0, salary).at(salary) { it.copy(include = false) }
        assertEquals(RowStatus.INCOMING, rv.single().status)
        assertFalse(StatementImport.canConfirm(d0, rv))
        val aside = rv.at(salary) { it.copy(setAside = SetAside(SetAsideReason.NOT_MINE)) }
        assertEquals(ConfirmSummary(0, 0, 0, cents("80.00")), StatementImport.confirmSummary(d0, aside))
        val d1 = StatementImport.confirm(d0, aside, clock, Ids()::next)
        assertEquals(d0.savingsAmount, d1.savingsAmount)
        assertEquals(RowStatus.SET_ASIDE, review(d1, salary).single().status)
    }

    // SPEC:R154 SPEC:R107
    @Test fun `a recurring or recorded row left unticked needs no reason, and a suggestion turned down then left unticked does`() {
        val d0 = world()
        val recorded = StatementImport.confirm(d0, review(d0, coffee).map { filed(it, "food") }, clock, Ids()::next)
        val again = review(recorded, coffee)
        assertEquals(RowStatus.DUPLICATE, again.single().status)
        assertFalse(again.single().include)
        assertEquals(0, StatementImport.rowsNeedingReason(again))
        // a recurring expense's row: the rent of 650.00 due on the 1st arrives RECURRING, unticked, needing no reason
        val rent = Fixture.recurring("rent", "650.00", com.hazia.tesoriere.model.Cadence.MONTHLY, on(1), name = "Affitto", categoryId = "home")
        val withRent = d0.copy(recurringExpenses = listOf(rent))
        val rentRow = review(withRent, BankRow(on(2), -cents("650.00"), "BONIFICO AFFITTO MARZO", null))
        assertEquals(RowStatus.RECURRING, rentRow.single().status)
        assertFalse(rentRow.single().include)
        assertEquals(0, StatementImport.rowsNeedingReason(rentRow))
        assertTrue(StatementImport.canConfirm(withRent, rentRow))
        // a 4.50 receipt of 9 March: the coffee's row arrives PAIR, unticked, needing nothing
        val app = Fixture.receiptApp
        val withReceipt = Receipts.confirm(app, d0.copy(receiptSettings = Fixture.receiptSettings()),
            Receipts.open(d0.copy(receiptSettings = Fixture.receiptSettings()), receipt("rc", "Bar Centrale", on(9), line("espresso", "4.50", "ch-food", "Food"))), clock, "pay-r")
        val pair = review(withReceipt, coffee)
        assertEquals(RowStatus.PAIR, pair.single().status)
        assertEquals(0, StatementImport.rowsNeedingReason(pair))
        // turned down, it is a row to record: left unticked, it needs a reason
        val down = pair.map { it.copy(pairPaymentId = null, include = false) }
        assertEquals(1, StatementImport.rowsNeedingReason(down))
        assertFalse(StatementImport.canConfirm(withReceipt, down))
    }

    // SPEC:R154 SPEC:R26
    @Test fun `of two equal rows with no FITID, one set aside, one arrives set aside and the other as new`() {
        val d0 = world()
        val twin = coffee.copy(description = "BAR CENTRALE")
        val d1 = StatementImport.confirm(d0, review(d0, coffee).map { it.copy(include = false, setAside = SetAside(SetAsideReason.ALREADY_COUNTED)) }, clock, Ids()::next)
        val two = review(d1, coffee, twin)
        assertEquals(listOf(RowStatus.SET_ASIDE, RowStatus.READY), two.map { it.status })
        assertNull(two[1].setAside)
    }
}
