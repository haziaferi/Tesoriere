package com.hazia.tesoriere.ui.screens.statement

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.payments.Spent
import kotlinx.datetime.LocalDate
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.coop
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.esselunga
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.farmacia
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.key
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.read
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.row
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.withModel
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.settled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The phase 2 gate's guarantee (SPEC R38, R44): a purchase is one payment whichever of its receipt
 * and its bank row arrives first. Three receipts, one statement covering them and two other rows,
 * both orders through the models as the screens drive them, compared by each category's spent and
 * the payments' count. Every figure is made up.
 */
class NothingTwiceTest {
    private val receipts = listOf(coop, esselunga, farmacia)

    /** Each category's spent in December, the payments' count and Savings. */
    private data class Outcome(val spent: Map<String, Money>, val payments: Int, val savings: Money?, val paired: Int)

    private suspend fun outcome(repo: ProfileRepository): Outcome {
        val d: ProfileData = repo.load("p-1")!!
        return Outcome(
            StatementFixture.categories.associate { it.id to Spent.of(d, it.id, "2026-12") }, d.payments.size, d.savings.amount,
            d.payments.count { it.receiptId != null && it.bankKeys != null },
        )
    }

    /** The three receipts recorded one after the other through the review, pairing each with a bank payment it meets. */
    private suspend fun reviewReceipts(model: AppModel) {
        assertTrue(model.startReview(receipts))
        val r = model.review.value!!
        while (true) {
            val v = r.view() ?: break
            val offer = v.pair
            if (offer != null) {
                if (offer.difference != 0L) r.fileDifference("groceries")
                r.askPair(offer.paymentId)
            } else {
                r.record()
            }
            model.awaitWrites()
            assertFalse(r.writing, "the write is over for the review once awaitWrites returns (PR E review, L2)")
            val n = v.file.receiptId
            model.settled { s -> com.hazia.tesoriere.receipts.Receipts.recorded(s.profile!!, n) }
        }
    }

    // SPEC:R38 SPEC:R44
    @Test
    fun `receipts first then the statement, and the statement first then the receipts, give the same payments and the same spent in every category`() {
        var receiptsFirst: Outcome? = null
        withModel { model, repo ->
            reviewReceipts(model)
            assertEquals(3, repo.load("p-1")!!.payments.size)
            val m = model.read()
            for (text in listOf("COOP", "ESSELUNGA", "FARMACIA")) {
                val k = m.key(text)
                assertNotNull(m.row(text).box, "$text is suggested with its receipt")
                if (m.row(text).box!!.difference != 0L) m.fileDifference(k, "groceries")
                m.askPair(k)
                model.awaitWrites()
                assertFalse(m.writing, "the write is over for the import once awaitWrites returns (PR E review, L2)")
            }
            model.settled { s -> s.profile!!.payments.count { it.bankKeys != null } == 3 }
            m.file(m.key("ATM"), "transport")
            assertEquals(2, m.view()!!.count, "ATM and the transfer in")
            m.confirm()
            model.awaitWrites()
            receiptsFirst = outcome(repo)
        }
        var statementFirst: Outcome? = null
        withModel { model, repo ->
            val m = model.read()
            m.file(m.key("COOP"), "household")
            m.file(m.key("ESSELUNGA"), "household")
            m.file(m.key("FARMACIA"), "household")
            m.file(m.key("ATM"), "transport")
            m.confirm()
            model.awaitWrites()
            model.settled { it.profile!!.payments.size == 4 }
            reviewReceipts(model)
            statementFirst = outcome(repo)
        }
        val a = receiptsFirst!!
        assertEquals(4, a.payments, "three pairs and ATM: nothing twice")
        assertEquals(3, a.paired)
        // the receipts' own categories, the bank's rows filing none of their own: Coop's 5.35 of Household, Esselunga's 38.60 less 0.40
        assertEquals(mapOf("groceries" to cents("81.55"), "household" to cents("5.35"), "health" to cents("12.00"), "transport" to cents("39.00")), a.spent)
        assertEquals(cents("902.10"), a.savings, "1,000.00 less 48.70, 38.20, 12.00 and 39.00, plus 40.00")
        assertEquals(a, statementFirst)
    }

    /** Farmacia's 12.00 logged by hand under Health on 8 December, the day before its bank row (SPEC R153). */
    private val loggedFarmacia: (com.hazia.tesoriere.model.AppState, ProfileData, com.hazia.tesoriere.TestClock) -> ProfileData = { _, d, clock ->
        Payments.record(d, PaymentDraft(LocalDate(2026, 12, 8), cents("12.00"), PaymentSource.Savings, "Farmacia Centrale", listOf(Part("health", cents("12.00")))), clock, "logged-farm")
    }

    /** The statement's rows filed as the screens file them: the two shops under Household, ATM under Transport, and Farmacia under Health unless it pairs. */
    private suspend fun recordStatement(model: AppModel, pairFarmacia: Boolean) {
        val m = model.read()
        m.file(m.key("COOP"), "household")
        m.file(m.key("ESSELUNGA"), "household")
        m.file(m.key("ATM"), "transport")
        if (pairFarmacia) {
            val box = m.row("FARMACIA").box
            assertNotNull(box, "Farmacia's row is suggested with the payment logged by hand")
            assertTrue(box.logged)
            m.askPair(m.key("FARMACIA"))
            model.awaitWrites()
            model.settled { s -> s.profile!!.payments.any { it.id == "logged-farm" && it.bankKeys != null } }
            assertEquals(4, m.view()!!.count, "the pair is not counted again: Coop, Esselunga, ATM and the transfer in")
        } else {
            m.file(m.key("FARMACIA"), "health")
        }
        m.confirm()
        model.awaitWrites()
        model.settled { it.profile!!.payments.size == 4 }
    }

    // SPEC:R153 SPEC:R38 SPEC:R44
    @Test
    fun `a payment logged by hand then its statement gives the same payments and the same spent as the statement alone`() {
        var loggedFirst: Outcome? = null
        withModel(seed = listOf(loggedFarmacia)) { model, repo ->
            recordStatement(model, pairFarmacia = true)
            loggedFirst = outcome(repo)
            val p = repo.load("p-1")!!.payments.single { it.id == "logged-farm" }
            assertTrue(p.byHand, "kept as a mark")
            assertEquals(LocalDate(2026, 12, 8), p.date)
        }
        var statementOnly: Outcome? = null
        withModel { model, repo ->
            recordStatement(model, pairFarmacia = false)
            statementOnly = outcome(repo)
        }
        val a = loggedFirst!!
        assertEquals(4, a.payments, "the payment logged by hand paired with its row: nothing twice")
        assertEquals(cents("902.10"), a.savings)
        assertEquals(cents("12.00"), a.spent["health"])
        assertEquals(a, statementOnly)
    }
}
