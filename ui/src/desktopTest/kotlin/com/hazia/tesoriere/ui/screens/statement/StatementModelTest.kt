package com.hazia.tesoriere.ui.screens.statement

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.coop
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.esselunga
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.farmacia
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.key
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.read
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.recorded
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.row
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.statement
import com.hazia.tesoriere.ui.screens.statement.StatementFixture.withModel
import com.hazia.tesoriere.ui.state.CloseOutcome
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.RowLook
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.state.StatementStep
import com.hazia.tesoriere.ui.state.settled
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The statement import's model over a real store (SPEC R16 Statement import, R26, R37-R40, R107, R118, R119). Every figure is made up. */
class StatementModelTest {

    /** Every row but those starting with [keep] unticked. */
    private fun StatementModel.only(vararg keep: String) =
        view()!!.rows.filter { r -> r.ticked && keep.none { r.row.description.startsWith(it) } }.forEach { leave(it.key) }

    /** The row left unticked, set aside with a reason, as every row left unticked needs (SPEC R154). */
    private fun StatementModel.leave(key: String) {
        tick(key, false)
        setAside(key, com.hazia.tesoriere.statements.SetAsideReason.ALREADY_COUNTED, null)
    }

    // SPEC:R37 SPEC:R119
    @Test
    fun `a bank row 48_70 two days after the Coop receipt is suggested and Pair records one payment`() = withModel(listOf(recorded(coop, "pay-coop"))) { model, repo ->
        val m = model.read()
        val c = m.row("COOP")
        assertEquals(RowLook.PAIR_SUGGESTED, c.look)
        assertEquals("pay-coop", c.box!!.paymentId)
        assertEquals(listOf("groceries", "household"), c.box!!.categories)
        assertNull(c.tick, "a suggested pair has no tick")
        assertTrue(c.box!!.canPair)
        m.askPair(c.key)
        model.awaitWrites()
        val d = repo.load("p-1")!!
        val p = d.payments.single()
        assertEquals(cents("48.70"), p.total)
        assertEquals("rc-coop", p.receiptId)
        assertNotNull(p.bankKeys, "the row's keys on the receipt's payment")
        model.settled { s -> s.profile!!.payments.single().bankKeys != null }
        assertEquals(RowLook.PAIRED, m.row("COOP").look)
        assertNull(m.row("COOP").tick)
        assertEquals(1, m.view()!!.paired)
        // Record leaves the paired row to the pair: ATM alone is recorded
        m.only("ATM")
        m.file(m.key("ATM"), "transport")
        assertTrue(m.view()!!.canRecord)
        m.confirm()
        model.awaitWrites()
        assertEquals(2, repo.load("p-1")!!.payments.size)
        assertTrue(m.done, "after Record the import ends")
    }

    // SPEC:R39
    @Test
    fun `Esselunga 38_20 against a 38_60 receipt files a −0_40 difference before it records`() = withModel(listOf(recorded(esselunga, "pay-esse"))) { model, repo ->
        val m = model.read()
        val e = m.row("ESSELUNGA")
        assertEquals(RowLook.PAIR_DIFFERENCE, e.look)
        assertEquals(cents("-0.40"), e.box!!.difference)
        assertFalse(e.box!!.canPair, "Pair stays off until the difference is filed")
        m.askPair(e.key)
        model.awaitWrites()
        assertNull(repo.load("p-1")!!.payments.single().bankKeys, "nothing paired before the difference is filed")
        m.fileDifference(e.key, "groceries")
        assertTrue(m.row("ESSELUNGA").box!!.canPair)
        m.askPair(e.key)
        model.awaitWrites()
        val p = repo.load("p-1")!!.payments.single()
        assertEquals(cents("38.20"), p.total)
        assertEquals(listOf(Part("groceries", cents("38.60")), Part("groceries", cents("-0.40"), difference = true)), p.parts)
        assertNotNull(p.bankKeys)
    }

    // SPEC:R26
    @Test
    fun `the same statement twice records nothing the second time`() = withModel { model, repo ->
        val m = model.read()
        m.file(m.key("COOP"), "groceries")
        m.file(m.key("ESSELUNGA"), "groceries")
        m.file(m.key("FARMACIA"), "health")
        m.file(m.key("ATM"), "transport")
        assertEquals(5, m.view()!!.count)
        m.confirm()
        model.awaitWrites()
        assertEquals(4, repo.load("p-1")!!.payments.size)
        model.settled { it.profile!!.payments.size == 4 }

        val again = model.read()
        val v = again.view()!!
        assertTrue(v.rows.all { it.look == RowLook.RECORDED_ALREADY })
        assertEquals(0, v.count)
        assertEquals(5, v.recordedAlready)
        assertFalse(v.canRecord, "Nothing to record")
        again.confirm()
        model.awaitWrites()
        assertEquals(4, repo.load("p-1")!!.payments.size)
    }

    // SPEC:R107 SPEC:R118 SPEC:R154
    @Test
    fun `Not this leaves the row to record alone`() = withModel(listOf(recorded(coop, "pay-coop"))) { model, repo ->
        val m = model.read()
        val k = m.key("COOP")
        m.notThis(k)
        val c = m.row("COOP")
        assertEquals(RowLook.TO_RECORD, c.look)
        assertNull(c.box)
        assertEquals(true, c.tick, "turned down, the row is ticked, so none is left unticked without a reason (SPEC R154)")
        assertTrue(c.pairByHand)
        m.only()
        m.tick(k, true)
        m.file(k, "groceries")
        m.confirm()
        model.awaitWrites()
        val d = repo.load("p-1")!!
        assertEquals(2, d.payments.size, "the receipt's payment and the row's own")
        assertNull(d.payments.single { it.id == "pay-coop" }.bankKeys)
    }

    // SPEC:R107 SPEC:R108 SPEC:R16
    @Test
    fun `a ticked outflow with no category keeps Record off and the note counts the rows, and a row filed records from Savings under its category`() = withModel { model, repo ->
        val m = model.read()
        val v = m.view()!!
        assertEquals(4, v.needCategory)
        assertFalse(v.canRecord)
        assertEquals(RowLook.MONEY_IN, m.row("BONIFICO").look)
        m.file(m.key("COOP"), "groceries")
        m.file(m.key("ESSELUNGA"), "groceries")
        m.file(m.key("FARMACIA"), "health")
        assertEquals(1, m.view()!!.needCategory)
        m.leave(m.key("ATM"))
        assertEquals(0, m.view()!!.needCategory)
        assertTrue(m.view()!!.canRecord)
        assertEquals(cents("98.90"), m.view()!!.moneyOut)
        assertEquals(cents("40.00"), m.view()!!.moneyIn)
        m.confirm()
        model.awaitWrites()
        val d = repo.load("p-1")!!
        assertEquals(3, d.payments.size)
        assertEquals(listOf(Part("health", cents("12.00"))), d.payments.single { it.payee == "FARMACIA CENTRALE" }.parts)
        assertEquals(cents("941.10"), d.savings.amount, "1,000.00 less 98.90, plus 40.00 in")
        model.settled { it.profile!!.payments.size == 3 }

        // a payee rule pre-fills the next statement's row of that payee (SPEC R108)
        val next = model.read(statement("Date,Description,Amount\n13/12/2026,FARMACIA CENTRALE,-7.30\n", "movimenti.csv"))
        assertEquals("health", next.row("FARMACIA").categoryId)
        assertEquals(0, next.view()!!.needCategory)
    }

    // SPEC:R107
    @Test
    fun `a recurring expense's row reads paid already and starts unticked`() = withModel(listOf({ _, d, _ ->
        d.copy(recurringExpenses = listOf(com.hazia.tesoriere.Fixture.recurring("tim", "29.90", com.hazia.tesoriere.model.Cadence.MONTHLY,
            LocalDate(2026, 1, 8), LocalDate(2026, 12, 8), name = "TIM", categoryId = "household").copy(profileId = "p-1")))
    })) { model, _ ->
        val m = model.read(statement("Date,Description,Amount\n08/12/2026,TIM S.P.A.,-29.90\n"))
        val r = m.row("TIM")
        assertEquals(RowLook.RECURRING, r.look)
        assertEquals(false, r.tick)
    }

    // SPEC:R103 SPEC:R16
    @Test
    fun `a file with no bank rows, or one too large to read, gives the refusal`() = withModel { model, _ ->
        assertEquals(StatementStep.NO_ROWS, model.read(OpenedFile("movimenti.pdf", "%PDF-1.4 binary".encodeToByteArray())).step)
        assertEquals(StatementStep.NO_ROWS, model.read(OpenedFile("huge.csv", ByteArray(0), tooLarge = true)).step)
        val ofx = "<OFX><BANKTRANLIST><STMTTRN><DTPOSTED>20261207<TRNAMT>-39.00<FITID>F1<NAME>ATM MILANO</STMTTRN></BANKTRANLIST></OFX>"
        val m = model.read(OpenedFile("dicembre.ofx", ofx.lowercase().replace("atm milano", "ATM MILANO").encodeToByteArray()))
        assertEquals(StatementStep.REVIEW, m.step, "<ofx> in any case reads as OFX")
        assertEquals("ATM MILANO", m.view()!!.rows.single().row.description)
    }

    // SPEC:R26
    @Test
    fun `a Windows-1252 CSV with a BOM-less CAFFÈ payee reads as UTF-8 would`() = withModel { model, _ ->
        val utf8 = "Date,Description,Amount\n11/12/2026,CAFFÈ CENTRALE,-2.50\n".encodeToByteArray()
        val cp1252 = "Date,Description,Amount\n11/12/2026,CAFF".encodeToByteArray() + byteArrayOf(0xC8.toByte()) + " CENTRALE,-2.50\n".encodeToByteArray()
        val a = model.read(OpenedFile("a.csv", utf8)).view()!!.rows.single()
        val b = model.read(OpenedFile("b.csv", cp1252)).view()!!.rows.single()
        assertEquals("CAFFÈ CENTRALE", b.row.description)
        assertEquals(a.row, b.row)
        assertEquals(a.key, b.key)
    }

    // SPEC:R26 (a result after Close is dropped)
    @Test
    fun `a statement read after Close is dropped`() = withModel { model, _ ->
        val m = StatementModel(statement(), model)
        assertEquals(CloseOutcome.CLOSED, m.close())
        m.read()
        assertEquals(StatementStep.READING, m.step)
        assertNull(m.view())
    }

    // SPEC:R40 SPEC:R37
    @Test
    fun `Pair by hand lists the receipts in R37's range first, then the newest first, and an empty list says so`() =
        withModel(listOf(recorded(farmacia.copy(receiptId = "rc-farm-2", date = LocalDate(2026, 12, 2), totalPaid = cents("12.40"), lines = listOf(
            com.hazia.tesoriere.Fixture.line("Plasters", "12.40", "ch-health", "Health"))), "pay-farm-2"))) { model, _ ->
            val coopWaiting = coop
            val m = model.read(waiting = listOf(farmacia, coopWaiting))
            val k = m.key("FARMACIA")
            m.notThis(k)
            val choices = m.handChoices(k)
            assertEquals(listOf("Farmacia Centrale" to true, "Coop · Via Roma" to true, "Farmacia Centrale" to false), choices.map { it.store to it.waiting })
            assertEquals(listOf(true, false, false), choices.map { it.inRange })
            assertEquals(LocalDate(2026, 12, 6), m.handRange(k)!!.first)
            assertEquals(choices.first().id, m.handPicked(k), "the first choice is picked as the page opens")
        }

    // SPEC:R40 SPEC:R119 SPEC:R115
    @Test
    fun `a waiting receipt picked in Pair by hand opens its review, whose Record records it and pairs it in one step`() = withModel { model, repo ->
        val m = model.read(waiting = listOf(farmacia))
        val k = m.key("FARMACIA")
        m.openHand(k)
        val file = m.pairByHand(k, m.handChoices(k).single().id)
        assertEquals("rc-farm", file!!.receiptId)
        assertTrue(model.startPairReview(file, m.target(k)))
        val r = model.review.value!!
        val v = r.view()!!
        assertEquals("FARMACIA CENTRALE", v.bankPair!!.text)
        assertTrue(v.canRecord)
        r.record()
        model.awaitWrites()
        val d = repo.load("p-1")!!
        val p = d.payments.single()
        assertEquals("rc-farm", p.receiptId)
        assertNotNull(p.bankKeys, "recorded and paired in one write")
        assertTrue(Receipts.recorded(d, "rc-farm"))
        model.settled { it.profile!!.payments.isNotEmpty() }
        assertEquals(RowLook.PAIRED, m.row("FARMACIA").look)
        // Record now leaves the row to the pair
        m.only("ATM")
        m.file(m.key("ATM"), "transport")
        m.confirm()
        model.awaitWrites()
        assertEquals(2, repo.load("p-1")!!.payments.size)
    }

    // SPEC:R40 SPEC:R39
    @Test
    fun `a recorded receipt picked by hand with another total asks its difference in the row's box`() = withModel(listOf(recorded(esselunga, "pay-esse"))) { model, repo ->
        val m = model.read()
        val k = m.key("ESSELUNGA")
        m.notThis(k)
        m.openHand(k)
        assertNull(m.pairByHand(k, "p:pay-esse"))
        model.awaitWrites()
        assertNull(repo.load("p-1")!!.payments.single().bankKeys, "a difference to file first: nothing is written")
        val e = m.row("ESSELUNGA")
        assertEquals(RowLook.PAIR_DIFFERENCE, e.look)
        assertTrue(e.box!!.hand)
        m.fileDifference(k, "household")
        m.askPair(k)
        model.awaitWrites()
        assertEquals(cents("38.20"), repo.load("p-1")!!.payments.single().total)
    }

    // SPEC:R119
    @Test
    fun `a receipt whose category was deleted since asks one in its place, and a pair that can no longer be recorded falls back to To record`() =
        withModel(listOf(recorded(coop, "pay-coop"), recorded(esselunga, "pay-esse"), { _, d, _ -> d.copy(categories = d.categories.filter { it.id != "household" }) })) { model, repo ->
            val m = model.read()
            val c = m.row("COOP")
            assertEquals(listOf("household"), c.box!!.missing)
            assertEquals(cents("5.35"), c.box!!.missingAmount)
            assertFalse(c.box!!.canPair)
            m.replace(c.key, "groceries")
            assertTrue(m.row("COOP").box!!.canPair)
            // Esselunga's payment paired elsewhere meanwhile: its row's pair can no longer be recorded
            repo.update("p-1") { d -> d.copy(payments = d.payments.map { if (it.id == "pay-esse") it.copy(bankKeys = com.hazia.tesoriere.payments.BankKeys(null, "syn:other")) else it }) }
            model.reload()
            model.settled { s -> s.profile!!.payments.any { it.bankKeys != null } }
            val e = m.row("ESSELUNGA")
            assertEquals(RowLook.TO_RECORD, e.look)
            assertTrue(e.gone)
            assertTrue(e.ticked, "its pair gone, the row is ticked, asking its category (SPEC R154)")
            assertNull(e.box)
        }

    // SPEC:R40 (the receipt acted on is the one picked, once)
    @Test
    fun `Pair by hand acts once, on the receipt picked, and a pick that is gone does nothing`() = withModel { model, _ ->
        val m = model.read(waiting = listOf(farmacia))
        val k = m.key("FARMACIA")
        m.openHand(k)
        val id = m.handChoices(k).single().id
        assertNull(m.pairByHand(k, "f:no-such-receipt"), "a pick no longer offered")
        assertEquals("rc-farm", m.pairByHand(k, id)?.receiptId)
        assertNull(m.pairByHand(k, id), "a second activation does nothing")
        m.openHand(k)
        assertEquals("rc-farm", m.pairByHand(k, id)?.receiptId, "the page opened again acts again")
    }

    // SPEC:R103 (a statement past the cap is refused, not frozen on)
    @Test
    fun `a statement of more than 2,000 rows is refused, and the view is worked out once per state`() = withModel { model, _ ->
        fun csv(n: Int) = "Date,Description,Amount\n" + (1..n).joinToString("\n") { "01/12/2026,SHOP $it,-1.00" } + "\n"
        assertEquals(StatementStep.NO_ROWS, model.read(statement(csv(StatementModel.MAX_ROWS + 1))).step)
        val m = model.read(statement(csv(StatementModel.MAX_ROWS)))
        assertEquals(StatementStep.REVIEW, m.step)
        val v = m.view()!!
        kotlin.test.assertSame(v, m.view(), "the same state gives the same view, not a new walk")
        m.leave(v.rows.first().key)
        assertTrue(v !== m.view(), "a tick gives a new view")
    }

    // SPEC:R26 (twins keyed apart, and alike across reads)
    @Test
    fun `two identical rows have keys of their own, alike across two reads, and filing the second files it only`() = withModel { model, _ ->
        val text = "Date,Description,Amount\n11/12/2026,BAR CENTRALE,-4.50\n11/12/2026,BAR CENTRALE,-4.50\n"
        val a = model.read(statement(text))
        val keys = a.view()!!.rows.map { it.key }
        assertEquals(2, keys.toSet().size)
        assertEquals(keys, model.read(statement(text)).view()!!.rows.map { it.key })
        a.file(keys[1], "groceries")
        assertEquals(listOf(null, "groceries"), a.view()!!.rows.map { it.categoryId })
    }

    // SPEC:R26 SPEC:R119 (Pair writes at once, so Close keeps it)
    @Test
    fun `Close after a Pair keeps the pair, and the statement read again shows its row recorded already`() = withModel(listOf(recorded(coop, "pay-coop"))) { model, _ ->
        val m = model.read()
        m.askPair(m.key("COOP"))
        model.awaitWrites()
        assertEquals(CloseOutcome.CLOSED, m.close())
        model.settled { s -> s.profile!!.payments.single().bankKeys != null }
        assertEquals(RowLook.RECORDED_ALREADY, model.read().row("COOP").look)
    }

    // SPEC:R40 SPEC:R39
    @Test
    fun `a waiting receipt of another total than its row records with the difference filed`() = withModel { model, repo ->
        val m = model.read(statement("Date,Description,Amount\n10/12/2026,ESSELUNGA MI 22,-38.20\n"), waiting = listOf(esselunga))
        val k = m.key("ESSELUNGA")
        m.openHand(k)
        val file = m.pairByHand(k, m.handChoices(k).single().id)!!
        assertTrue(model.startPairReview(file, m.target(k)))
        val r = model.review.value!!
        assertEquals(cents("-0.40"), r.view()!!.bankPair!!.difference)
        assertFalse(r.view()!!.canRecord, "Record off until the difference is filed")
        r.fileDifference("groceries")
        assertTrue(r.view()!!.canRecord)
        r.record()
        model.awaitWrites()
        val p = repo.load("p-1")!!.payments.single()
        assertEquals(cents("38.20"), p.total)
        assertEquals(Part("groceries", cents("-0.40"), difference = true), p.parts.last())
        assertNotNull(p.bankKeys)
    }

    // SPEC:R40 SPEC:R119
    @Test
    fun `a waiting receipt's review whose pair can no longer be recorded says so and keeps Record off`() = withModel { model, _ ->
        val m = model.read(waiting = listOf(farmacia))
        val k = m.key("FARMACIA")
        m.openHand(k)
        val file = m.pairByHand(k, m.handChoices(k).single().id)!!
        assertTrue(model.startPairReview(file, m.target(k)))
        val r = model.review.value!!
        assertFalse(r.view()!!.bankPair!!.gone)
        m.close()
        val v = r.view()!!
        assertTrue(v.bankPair!!.gone, "the import let go: its row can no longer be paired")
        assertFalse(v.canRecord)
        assertEquals(CloseOutcome.CLOSED, r.close(), "Close stays available")
    }

    // SPEC:R54 SPEC:R40 (the Goal is asked about the bank amount the pair records)
    @Test
    fun `a waiting receipt from a Goal holding its total asks first when its row takes more`() = withModel(listOf({ _, d, _ ->
        d.copy(goals = listOf(com.hazia.tesoriere.Fixture.goal("xmas", "Christmas", saved = "12.00").copy(profileId = "p-1")))
    })) { model, _ ->
        val m = model.read(statement("Date,Description,Amount\n09/12/2026,FARMACIA CENTRALE,-12.40\n"), waiting = listOf(farmacia))
        val k = m.key("FARMACIA")
        m.openHand(k)
        val file = m.pairByHand(k, m.handChoices(k).single().id)!!
        assertTrue(model.startPairReview(file, m.target(k)))
        val r = model.review.value!!
        r.setSource(com.hazia.tesoriere.payments.PaymentSource.Goal("xmas"))
        r.fileDifference("health")
        assertEquals(cents("0.40"), r.view()!!.goalShort?.fromSavings, "12.40 recorded from a Goal holding 12.00")
    }

    // SPEC:R38 SPEC:R118 (the review follows the Profile shown, not the one at the start of the read)
    @Test
    fun `a receipt recorded between the start and the end of the read still gets its bank row suggested, and so does one recorded later`() =
        withModel(listOf(recorded(coop, "pay-coop"))) { model, repo ->
            // the read starts on the Profile as it stood before the Coop receipt was recorded
            val before = model.state.value.profile!!.let { d -> d.copy(payments = emptyList(), receiptSettings = d.receiptSettings?.copy(recordedReceiptIds = emptyList())) }
            var first = true
            val m = StatementModel(statement(), model, data = { if (first) { first = false; before } else model.state.value.profile })
            m.read()
            val c = m.row("COOP")
            assertEquals(RowLook.PAIR_SUGGESTED, c.look, "the Coop row names its receipt")
            assertEquals(false, c.ticked, "and is not left ticked to record a second time")

            // the Farmacia receipt recorded while the import is open: its row is suggested once the review follows
            m.file(m.key("FARMACIA"), "health")
            m.leave(m.key("ATM"))
            m.file(m.key("ESSELUNGA"), "groceries")
            repo.updateWithApp("p-1") { app, d -> app to com.hazia.tesoriere.receipts.Receipts.confirm(app, d, com.hazia.tesoriere.receipts.Receipts.open(d, farmacia), com.hazia.tesoriere.TestClock(StatementFixture.today), "pay-farm") }
            model.reload()
            model.settled { s -> s.profile!!.payments.size == 2 }
            m.refresh(model.state.value.profile!!)
            assertEquals(RowLook.PAIR_SUGGESTED, m.row("FARMACIA").look)
            assertFalse(m.row("FARMACIA").ticked, "not left ticked to record a second time")
            // rows the receipts do not meet keep what the user did, under their own keys
            assertFalse(m.row("ATM").ticked)
            assertEquals("groceries", m.row("ESSELUNGA").categoryId)
            assertEquals(2, m.view()!!.count, "Esselunga and the transfer in")
        }

    // SPEC:R26 SPEC:R119 (a rebuild after a pair leaves the twin to record)
    @Test
    fun `of two identical coffee rows, the second paired by hand, the first stays to record and ticked, and Record gives two bank-keyed payments`() =
        withModel(listOf(recorded(com.hazia.tesoriere.Fixture.receipt("rc-bar", "Bar Centrale", LocalDate(2026, 12, 10),
            com.hazia.tesoriere.Fixture.line("Coffee", "4.50", "ch-groc", "Groceries")), "pay-bar"))) { model, repo ->
            val m = model.read(statement("Date,Description,Amount\n11/12/2026,BAR CENTRALE,-4.50\n11/12/2026,BAR CENTRALE,-4.50\n"))
            val (k1, k2) = m.view()!!.rows.map { it.key }
            m.notThis(k1)
            m.tick(k1, true)
            m.file(k1, "groceries")
            m.openHand(k2)
            m.pairByHand(k2, "p:pay-bar")
            model.awaitWrites()
            model.settled { s -> s.profile!!.payments.single().bankKeys != null }
            val first = m.view()!!.rows.first { it.key == k1 }
            assertEquals(RowLook.TO_RECORD, first.look, "the first coffee is not recorded by the second's pair")
            assertTrue(first.ticked)
            assertEquals(RowLook.PAIRED, m.view()!!.rows.first { it.key == k2 }.look)
            m.confirm()
            model.awaitWrites()
            assertEquals(2, repo.load("p-1")!!.payments.count { it.bankKeys != null }, "two coffees, each once")
        }

    // SPEC:R107 SPEC:R108 (a rebuild keeps the category the user filed)
    @Test
    fun `a row a payee rule pre-filled, filed again by the user, keeps the user's category after another row's Pair and at Record`() =
        withModel(listOf(recorded(coop, "pay-coop"), { _, d, _ ->
            d.copy(importState = d.importState.copy(payeeRules = mapOf("farmacia centrale" to "health")))
        })) { model, repo ->
            val m = model.read()
            val k = m.key("FARMACIA")
            assertEquals("health", m.row("FARMACIA").categoryId, "pre-filled by the rule")
            m.file(k, "groceries")
            m.askPair(m.key("COOP"))
            model.awaitWrites()
            model.settled { s -> s.profile!!.payments.single().bankKeys != null }
            assertEquals("groceries", m.row("FARMACIA").categoryId)
            m.only("FARMACIA")
            m.confirm()
            model.awaitWrites()
            assertEquals(listOf(Part("groceries", cents("12.00"))), repo.load("p-1")!!.payments.single { it.payee == "FARMACIA CENTRALE" }.parts)
        }

    // SPEC:R16 (actions off while a write runs)
    @Test
    fun `while Pair's write runs, Close is busy and every action does nothing`() {
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            withModel(listOf(recorded(coop, "pay-coop")), dispatcher = pool.asCoroutineDispatcher()) { model, repo ->
                val m = model.read()
                val held = java.util.concurrent.CountDownLatch(1)
                pool.submit { held.await() }
                m.askPair(m.key("COOP"))
                assertTrue(m.writing)
                assertEquals(CloseOutcome.BUSY, m.close())
                m.leave(m.key("ATM"))
                assertTrue(m.row("ATM").ticked, "no change while writing")
                assertFalse(m.done)
                held.countDown()
                model.awaitWrites()
                assertNotNull(repo.load("p-1")!!.payments.single().bankKeys)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    // SPEC:R141
    @Test
    fun `a Record that is not stored says so, and the next one records`() {
        var failing = false
        withModel(failing = { failing }) { model, repo ->
            val m = model.read()
            m.only("ATM")
            m.file(m.key("ATM"), "transport")
            failing = true
            m.confirm()
            model.awaitWrites()
            assertTrue(m.view()!!.failed)
            assertFalse(m.done)
            failing = false
            m.confirm()
            model.awaitWrites()
            assertFalse(m.failed)
            assertEquals(1, repo.load("p-1")!!.payments.size)
        }
    }
}
