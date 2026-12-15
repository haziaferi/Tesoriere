package com.hazia.tesoriere.ui.screens.ledger

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.Transaction
import com.hazia.tesoriere.payments.BankKeys
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class LedgerStateTest {
    private val at = Instant.parse("2026-12-12T10:00:00Z")
    private fun pay(id: String, day: Int, total: String, payee: String, vararg parts: Part, receipt: String? = null, bank: Boolean = false) =
        Payment(id, Fixture.PROFILE, LocalDate(2026, 12, day), at, cents(total), PaymentSource.Savings, payee, parts.toList(),
            receiptId = receipt, bankKeys = if (bank) BankKeys(null, "syn:$id") else null)

    private val d = Fixture.profile(
        categories = listOf(Fixture.category("g", "Groceries"), Fixture.category("h", "Household"), Fixture.category("p", "Pet food"),
            Fixture.category("gi", "Gifts")),
        goals = listOf(Fixture.goal("hol", "Holiday", saved = "400.00")),
    ).copy(
        payments = listOf(
            pay("coop", 12, "48.70", "Coop · Via Roma", Part("g", 1158), Part("h", 535), Part("p", 3177), receipt = "r-1"),
            pay("esse", 9, "38.20", "Esselunga", Part("g", 3860), Part("g", -40, difference = true), receipt = "r-2", bank = true),
            pay("ikea", 11, "120.00", "Ikea San Giuliano", Part("h", 7000), Part("gi", 3000), Part(null, 2000)),
            pay("nov", 28, "10.00", "November shop", Part("g", 1000)).copy(date = LocalDate(2026, 11, 28)),
        ),
        transactions = listOf(
            Transaction("inc", Fixture.PROFILE, LocalDate(2026, 12, 5), at, "Acme Srl", cents("1,850.00"), "savings", "Savings", isIncome = true),
            Transaction("move", Fixture.PROFILE, LocalDate(2026, 12, 12), at, null, cents("100.00"), "goal:hol", "Holiday"),
        ),
    )

    // SPEC:R37 SPEC:R38
    @Test
    fun `a receipt paired with its bank row is one line marked receipt and bank`() {
        val lines = ledgerLines(d, "2026-12")
        val esse = lines.single { it.id == "esse" }
        assertEquals(LineKind.PAIR, esse.kind)
        assertEquals(-cents("38.20"), esse.amount)
        assertEquals("Groceries, difference · receipt and bank", ledgerDetail(esse.detail, d, En))
        assertEquals(LineKind.RECEIPT, lines.single { it.id == "coop" }.kind)
        // the category names are the user's, shown as typed; the words around them are Italian
        assertEquals("Groceries, Household, Pet food · scontrino", ledgerDetail(lines.single { it.id == "coop" }.detail, d, It))
        assertEquals("Groceries, differenza · scontrino e banca", ledgerDetail(esse.detail, d, It))
    }

    // SPEC:R24 SPEC:R99
    @Test
    fun `a split payment lists its categories and Uncategorised`() {
        val ikea = ledgerLines(d, "2026-12").single { it.id == "ikea" }
        assertEquals(LineKind.PAYMENT, ikea.kind)
        assertEquals("Household, Gifts, Uncategorised", ledgerDetail(ikea.detail, d, En))
        assertEquals(listOf("h", "gi", null), ikea.detail.categoryIds)
    }

    // SPEC:R16
    @Test
    fun `an income logged by hand shows as income with a plus`() {
        val inc = ledgerLines(d, "2026-12").single { it.id == "inc" }
        assertEquals(LineKind.INCOME, inc.kind)
        assertEquals(cents("1,850.00"), inc.amount)
        assertEquals("Acme Srl", inc.title)
        assertEquals("Income: salary, logged by hand", ledgerDetail(inc.detail, d, En))
    }

    // SPEC:R16 SPEC:R51
    @Test
    fun `money put into a goal reads To goal and moved from Savings, as money out`() {
        val move = ledgerLines(d, "2026-12").single { it.id == "move" }
        assertEquals(LineKind.GOAL_MOVE, move.kind)
        assertEquals(-cents("100.00"), move.amount)
        assertEquals("To goal: Holiday", ledgerTitle(move, En))
        assertEquals("Moved from Savings", ledgerDetail(move.detail, d, En))
    }

    // SPEC:R16
    @Test
    fun `the month's entries come newest first and leave other months out`() {
        val lines = ledgerLines(d, "2026-12")
        assertEquals(listOf("coop", "move", "ikea", "esse", "inc"), lines.map { it.id })
        assertEquals(listOf("nov"), ledgerLines(d, "2026-11").map { it.id })
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `an expense the user named as one of the app's labels keeps its name in Italian too`() {
        val own = Transaction("rec", Fixture.PROFILE, LocalDate(2026, 12, 12), at, null, cents("150.00"), "rec:car", "Loan payment")
        val line = ledgerLines(d.copy(transactions = listOf(own)), "2026-12").single { it.id == "rec" }
        assertEquals("Loan payment", ledgerTitle(line, It))
    }
}
