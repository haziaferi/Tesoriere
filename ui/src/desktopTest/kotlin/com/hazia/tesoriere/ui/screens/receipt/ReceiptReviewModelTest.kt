package com.hazia.tesoriere.ui.screens.receipt

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.receipts.ReceiptProblem
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.closeApp
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Asking
import com.hazia.tesoriere.ui.state.CloseOutcome
import com.hazia.tesoriere.ui.state.EditorAsk
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.ReceiptReviewModel
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.settled
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

/**
 * The receipt review's model over a real store (SPEC R16, R31-R35, R113-R115, R118, R119). Every
 * store, line, id and figure here is made up: the mockups' Coop receipt of 12 December.
 */
class ReceiptReviewModelTest {
    private val day = LocalDate(2026, 12, 12)

    /** The mockups' Coop receipt: Groceries 11.58, Household 5.35 and Pet food 31.77, 48.70 in all, Pet food new in Chatelaine. */
    private fun coop(id: String = "rc-31") = receipt(
        id, "Coop · Via Roma", day,
        line("Milk", "1.29", "ch-groc", "Groceries", pack = "1 l"),
        line("Pasta", "0.99", "ch-groc", "Groceries", pack = "500 g"),
        line("Tomatoes", "2.40", "ch-groc", "Groceries"),
        line("Parmesan", "6.90", "ch-groc", "Groceries"),
        line("Washing-up liquid", "2.15", "ch-home", "Household"),
        line("Bin bags", "3.20", "ch-home", "Household"),
        line("Dry food", "24.90", "ch-pet", "Pet food", pack = "2 kg"),
        line("Treats", "6.87", "ch-pet", "Pet food"),
    )

    /** A receipt all of whose lines link by name: Groceries only. */
    private fun bread(id: String, cents: String = "2.40") = receipt(id, "Mercato Lume", day, line("Bread", cents, "ch-groc", "Groceries"))

    private val categories = listOf(
        Fixture.category("groceries", "Groceries", "300.00"), Fixture.category("household", "Household", "80.00"),
        Fixture.category("gifts", "Gifts", "30.00"),
    )

    /**
     * A store whose Profile p-1 is the receipt Profile with [folder], holding Groceries, Household
     * and Gifts, [seed] applied; and the app's model open on it.
     */
    private fun withModel(
        folder: String = "no-such-folder", seed: (ProfileData) -> ProfileData = { it },
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default,
        failing: () -> Boolean = { false },
        block: suspend CoroutineScope.(AppModel, ProfileRepository) -> Unit,
    ) =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + dispatcher)
            try {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 14))
                repo.createProfile("Main", "p-1")
                repo.updateWithApp("p-1") { app, d -> Receipts.chooseFolder(app, seed(d.copy(categories = categories)), folder) }
                var n = 0
                val model = AppModel(repo, clock, { if (failing()) error("disk full") else "m-${++n}" }, TestPlatform(), scope)
                model.settled { it.profile != null }
                scope.block(model, repo)
            } finally {
                scope.cancel()
            }
        }

    private fun AppModel.open(vararg queue: com.hazia.tesoriere.receipts.ReceiptFile): ReceiptReviewModel {
        assertTrue(startReview(queue.toList()))
        return review.value!!
    }

    // SPEC:R31 SPEC:R32 SPEC:R115
    @Test
    fun `Coop 48_70 records one payment split Groceries 11_58, Household 5_35 and Pet food 31_77 once Pet food is added`() = withModel { model, repo ->
        val r = model.open(coop())
        r.addAsNew("ch-pet")
        val v = r.view()!!
        assertNull(v.problem)
        assertEquals(listOf(cents("11.58"), cents("5.35"), cents("31.77")), v.groups.map { it.total })
        r.confirm()
        model.awaitWrites()

        val d = repo.load("p-1")!!
        val p = d.payments.single()
        val pet = d.categories.single { it.name == "Pet food" }
        assertEquals(0L, pet.planned, "added with its Chatelaine name and 0.00 (SPEC R114)")
        assertEquals(cents("48.70"), p.total)
        assertEquals("rc-31", p.receiptId)
        assertEquals(listOf(Part("groceries", cents("11.58")), Part("household", cents("5.35")), Part(pet.id, cents("31.77"))), p.parts)
        assertEquals(8, p.receiptLines.size)
        model.settled { it.profile!!.payments.isNotEmpty() }
        assertNull(r.current(), "the last receipt recorded: the review ends")
    }

    // SPEC:R12 SPEC:R32
    @Test
    fun `Record stays off while Pet food has no category`() = withModel { model, repo ->
        val r = model.open(coop())
        val v = r.view()!!
        assertEquals(ReceiptProblem.UNLINKED, v.problem)
        assertEquals(listOf("Pet food"), v.blocking, "the note that keeps Record off")
        assertEquals(listOf("ch-pet"), v.asks.map { it.chatelaineId })
        assertEquals(cents("31.77"), v.asks.single().total)
        r.confirm()
        model.awaitWrites()
        assertEquals(emptyList(), repo.load("p-1")!!.payments)
        // each of its lines moved by hand, Record comes on and nothing is linked (SPEC R32)
        r.moveLine(6, "groceries")
        r.moveLine(7, "household")
        val after = r.view()!!
        assertNull(after.problem)
        assertTrue(after.asks.single().allMoved)
        assertEquals(emptyList(), after.blocking)
    }

    // SPEC:R31
    @Test
    fun `a moved line counts in its new category for this receipt only`() = withModel { model, repo ->
        val r = model.open(coop(), receipt("rc-32", "Coop · Via Roma", day, line("Parmesan", "6.90", "ch-groc", "Groceries")))
        r.moveLine(3, "household")
        r.addAsNew("ch-pet")
        val v = r.view()!!
        assertEquals(listOf("groceries" to cents("4.68"), "household" to cents("12.25")), v.groups.take(2).map { it.categoryId to it.total })
        r.confirm()
        model.awaitWrites()

        val d = repo.load("p-1")!!
        assertEquals(listOf(cents("4.68"), cents("12.25"), cents("31.77")), d.payments.single().parts.map { it.amount })
        assertEquals("groceries", d.receiptSettings!!.categoryLinks["ch-groc"], "the link is the category's, not the line's")
        model.settled { it.profile!!.payments.isNotEmpty() }
        // the next receipt: its Parmesan opens in Groceries
        assertEquals("rc-32", r.current()!!.file.receiptId)
        assertEquals(listOf<String?>("groceries"), r.current()!!.lineCategories)
        assertEquals(2 to 2, r.view()!!.position to r.view()!!.count)
    }

    // SPEC:R16
    @Test
    fun `Later leaves the receipt waiting and shows the next`() = withModel { model, repo ->
        val r = model.open(bread("rc-1"), bread("rc-2", "1.90"))
        assertEquals(1 to 2, r.view()!!.position to r.view()!!.count)
        assertEquals(CloseOutcome.CLOSED, r.later())
        assertEquals("rc-2", r.current()!!.file.receiptId)
        assertEquals(2 to 2, r.view()!!.position to r.view()!!.count)
        model.awaitWrites()
        val d = repo.load("p-1")!!
        assertEquals(emptyList(), d.payments)
        assertTrue(!Receipts.recorded(d, "rc-1"), "rc-1 still waits")
        // Later on the last receipt: the review ends
        assertEquals(CloseOutcome.CLOSED, r.later())
        assertNull(r.current())
    }

    // SPEC:R33
    @Test
    fun `Close with a moved line asks first, Close with no change does not`() = withModel { model, repo ->
        val plain = model.open(coop())
        assertEquals(CloseOutcome.CLOSED, plain.close())
        assertTrue(plain.done)
        model.endReview()

        val r = model.open(coop())
        r.moveLine(3, "household")
        assertEquals(CloseOutcome.ASK, r.close())
        assertEquals(Asking.CLOSE, r.asking)
        assertEquals(1, r.view()!!.changes.linesMoved)
        r.stay()
        assertNull(r.asking)
        assertEquals("household", r.current()!!.lineCategories[3], "staying keeps the change")
        // the window's own close asks once and then goes, the review left as it is until then
        var closed = 0
        closeApp(model, Nav()) { closed++ }
        assertEquals(0, closed)
        assertFalse(r.done)
        (model.editors.ask as EditorAsk.Unsaved).leave()
        assertEquals(1, closed)
        model.editors.ask = null
        r.discardAndClose()
        assertTrue(r.done)
        model.awaitWrites()
        val d = repo.load("p-1")!!
        assertEquals(emptyList(), d.payments)
        assertEquals(emptyMap(), d.receiptSettings!!.categoryLinks, "nothing linked (SPEC R33)")
    }

    // SPEC:R16 SPEC:R33 (the place picked on the rail is kept)
    @Test
    fun `a review closed for a place from the rail keeps that place when Back closes it again before it is left`() = withModel { model, _ ->
        val r = model.open(coop())
        assertEquals(CloseOutcome.CLOSED, r.close(com.hazia.tesoriere.ui.state.Screen.Settings))
        assertEquals(CloseOutcome.CLOSED, r.close())
        assertEquals(com.hazia.tesoriere.ui.state.Screen.Settings, r.exitTo)
    }

    // SPEC:R33 SPEC:R16
    @Test
    fun `Later with a moved line asks first`() = withModel { model, _ ->
        val r = model.open(coop(), bread("rc-2"))
        r.moveLine(3, "household")
        assertEquals(CloseOutcome.ASK, r.later())
        assertEquals(Asking.LATER, r.asking)
        assertEquals("rc-31", r.current()!!.file.receiptId)
        r.laterAndDiscard()
        assertNull(r.asking)
        assertEquals("rc-2", r.current()!!.file.receiptId)
        assertTrue(!r.done)
    }

    // SPEC:R30 SPEC:R116
    @Test
    fun `a receipt recorded is not offered again on the next scan`() {
        val run = File("build/receipt-review-test/${UUID.randomUUID()}").absoluteFile
        val dir = File(run, "Chatelaine").apply { mkdirs() }
        fun json(id: String, cents: Long) =
            """{"format":1,"receiptId":"$id","store":"Mercato Lume","date":"2026-12-12","currency":"EUR","totalPaid":$cents,""" +
                """"lines":[{"name":"Bread","quantity":1,"pricePaid":$cents,"categoryId":"ch-groc","categoryName":"Groceries"}]}"""
        File(dir, "chatelaine-receipt-rc-1.json").writeText(json("rc-1", 240))
        File(dir, "chatelaine-receipt-rc-2.json").writeText(json("rc-2", 190))
        try {
            withModel(folder = dir.path) { model, _ ->
                model.receipts.scan().join()
                assertEquals(listOf("rc-1", "rc-2"), model.receipts.waiting.value.ready.map { it.receiptId })
                assertTrue(model.startReview())
                val r = model.review.value!!
                r.confirm()
                model.awaitWrites()
                model.receipts.scan().join()
                assertEquals(listOf("rc-2"), model.receipts.waiting.value.ready.map { it.receiptId })
                model.settled { it.profile!!.payments.isNotEmpty() }
                assertEquals("rc-2", r.current()!!.file.receiptId, "the next receipt follows")
                assertEquals(2 to 2, r.view()!!.position to r.view()!!.count, "counted in this session's queue")
            }
        } finally {
            run.deleteRecursively()
        }
    }

    // SPEC:R38 SPEC:R119 SPEC:R114 SPEC:R118
    @Test
    fun `a Coop receipt after its bank row records no second payment`() = withModel(seed = { d ->
        d.copy(payments = listOf(MockupData.pay("bank-1", LocalDate(2026, 12, 14), "48.70", "COOP VIA ROMA 0412", Part("groceries", cents("48.70")), bank = true)))
    }) { model, repo ->
        val r = model.open(coop())
        val offer = assertNotNull(r.view()!!.pair, "the bank row is offered")
        assertEquals("bank-1", offer.paymentId)
        assertEquals(0L, offer.difference)
        assertTrue(!offer.canPair, "not while Pet food is in no category")
        r.addAsNew("ch-pet")
        assertTrue(r.view()!!.pair!!.canPair)
        r.pair("bank-1", null)
        model.awaitWrites()

        val d = repo.load("p-1")!!
        val p = d.payments.single()
        assertEquals("bank-1", p.id, "the bank row's payment, completed")
        assertEquals("rc-31", p.receiptId)
        assertNotNull(p.bankKeys)
        assertEquals(day, p.date, "the receipt's day")
        assertEquals(listOf(cents("11.58"), cents("5.35"), cents("31.77")), p.parts.map { it.amount })
        assertTrue(Receipts.recorded(d, "rc-31"))
    }

    // SPEC:R118 SPEC:R39
    @Test
    fun `Not this sets the bank row aside, and a difference waits for its category before Pair`() = withModel(seed = { d ->
        d.copy(payments = listOf(MockupData.pay("bank-1", LocalDate(2026, 12, 14), "49.00", "COOP VIA ROMA 0412", Part("groceries", cents("49.00")), bank = true)))
    }) { model, repo ->
        val r = model.open(coop())
        r.addAsNew("ch-pet")
        val offer = r.view()!!.pair!!
        assertEquals(cents("0.30"), offer.difference)
        assertTrue(!offer.canPair, "a difference to file first")
        r.fileDifference("groceries")
        assertTrue(r.view()!!.pair!!.canPair)
        r.notThis("bank-1")
        assertNull(r.view()!!.pair)
        assertNull(r.view()!!.problem, "Record stays on")
        model.awaitWrites()
        assertEquals(1, repo.load("p-1")!!.payments.size)
    }

    private fun bankRow(total: String) = MockupData.pay("bank-1", LocalDate(2026, 12, 13), total, "MERCATO LUME", Part("groceries", cents(total)), bank = true)

    // SPEC:R38 SPEC:R118 SPEC:R119
    @Test
    fun `a bank row turned down for one receipt is offered to the next receipt it meets`() = withModel(seed = { d -> d.copy(payments = listOf(bankRow("2.40"))) }) { model, repo ->
        val r = model.open(bread("rc-1"), bread("rc-2"))
        assertEquals("bank-1", r.view()!!.pair!!.paymentId)
        r.notThis("bank-1")
        r.change("ch-groc")
        assertNull(r.view()!!.pair)
        r.confirm()
        model.awaitWrites()
        model.settled { it.profile!!.payments.size == 2 }
        assertEquals("rc-2", r.current()!!.file.receiptId)
        assertEquals("bank-1", r.view()!!.pair?.paymentId, "the next receipt is offered the bank row")
        assertEquals(emptySet(), r.changing, "Change was the first receipt's")
        r.pair("bank-1", null)
        model.awaitWrites()
        val d = repo.load("p-1")!!
        assertEquals(2, d.payments.size, "rc-2 completes the bank row: no third payment")
        assertEquals("rc-2", d.payments.single { it.id == "bank-1" }.receiptId)
    }

    // SPEC:R39
    @Test
    fun `the next receipt's File under starts empty`() = withModel(seed = { d -> d.copy(payments = listOf(bankRow("2.50"))) }) { model, _ ->
        val r = model.open(bread("rc-1"), bread("rc-2"))
        r.fileDifference("gifts")
        assertEquals("gifts", r.view()!!.pair!!.differenceCategoryId)
        r.confirm()
        model.awaitWrites()
        model.settled { it.profile!!.payments.size == 2 }
        assertEquals("rc-2", r.current()!!.file.receiptId)
        assertNull(r.view()!!.pair!!.differenceCategoryId)
    }

    // SPEC:R33
    @Test
    fun `while Record's write runs, Later, Close and every change do nothing and no question shows`() {
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            withModel(dispatcher = pool.asCoroutineDispatcher()) { model, repo ->
                val r = model.open(coop(), bread("rc-2"))
                r.addAsNew("ch-pet")
                val held = java.util.concurrent.CountDownLatch(1)
                pool.submit { held.await() }
                r.confirm()
                assertTrue(r.writing)
                r.later()
                r.close()
                r.moveLine(3, "household")
                assertNull(r.asking, "no question while the receipt is being recorded")
                assertTrue(!r.done)
                assertEquals("rc-31", r.current()!!.file.receiptId)
                assertEquals("groceries", r.current()!!.lineCategories[3])
                held.countDown()
                model.awaitWrites()
                assertEquals(1, repo.load("p-1")!!.payments.size)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    // SPEC:R141
    @Test
    fun `a receipt whose Record is not stored stays open and says so, and the next one records it`() {
        var failing = false
        withModel(failing = { failing }) { model, repo ->
            val r = model.open(coop())
            r.addAsNew("ch-pet")
            failing = true
            r.confirm()
            model.awaitWrites()
            assertTrue(r.view()!!.failed)
            failing = false
            r.confirm()
            model.awaitWrites()
            assertEquals(1, repo.load("p-1")!!.payments.size)
            assertNull(r.current())
        }
    }
}
