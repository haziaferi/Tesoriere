package com.hazia.tesoriere.ui.screens.scifin

import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinProfileCounts
import com.hazia.tesoriere.engine.SciFinRefusal
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.settled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The Sci-Fin import's steps over the synthetic fixtures in shared/src/desktopTest/resources/scifin-backups/. */
class SciFinImportStateTest {
    private val password = "violet staircase 42"

    private fun <T> withScope(block: suspend CoroutineScope.() -> T): T = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try { scope.block() } finally { scope.cancel() }
    }

    // SPEC:R19 SPEC:R134
    @Test
    fun `a schema-10 backup shows each Profile's counts and imports them as new Profiles`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        var n = 0
        val model = AppModel(repo, clock, { "new-${++n}" }, TestPlatform(), this)
        model.settled { it.profile != null }

        val flow = SciFinFlow()
        flow.open(file("schema-10.json"))
        val review = assertIs<SciFinStep.Review>(flow.step)
        assertEquals(listOf(SciFinProfileCounts("Casa Prova", goals = 1, categories = 2, recurringExpenses = 1, accounts = 1, ledgerRows = 10, savings = 125000)),
            review.read.review.profiles)
        assertEquals(LocalDate(2026, 3, 22), review.read.exportedAt)
        assertEquals(10, review.read.version)
        // Rent asks for a category; Groceries is the file's own
        val rent = flow.asks().single { it.name == "Rent" }
        flow.pick(rent, "c-groc")
        flow.asks().filter { it.card }.forEach { flow.create(it, "Card payments", "c-card") }
        assertTrue(flow.canConfirm, "every ask has its category")

        model.addSciFin(flow.read!!)
        model.awaitWrites()
        assertEquals(listOf("Casa Prova", "Main"), repo.profiles().map { it.name }.sorted(), "arrives beside Main, not into it")
        val added = repo.profiles().single { it.name == "Casa Prova" }
        assertFalse(added.id == "sf-p-1", "a new id (SPEC R136)")
        assertEquals("p-1", repo.appState()?.activeProfileId, "the open Profile stays open")
    }

    // SPEC:R19 SPEC:R133
    @Test
    fun `an encrypted backup asks for the password, a wrong one asks again and writes nothing`() = withScope {
        val (repo, _) = freshStore()
        val flow = SciFinFlow()
        flow.open(file("schema-10-encrypted.json"))
        assertEquals(SciFinStep.NeedsPassword, flow.step)
        assertEquals(LocalDate(2026, 3, 22), flow.envelopeExportedAt, "the date outside the envelope, before any password")
        flow.tryPassword("violet staircase 4")
        assertEquals(SciFinStep.WrongPassword(1), flow.step)
        flow.tryPassword("violet staircase 41")
        assertEquals(SciFinStep.WrongPassword(2), flow.step)
        assertTrue(repo.profiles().isEmpty(), "nothing written")
        flow.tryPassword(password)
        assertEquals("Casa Prova", assertIs<SciFinStep.Review>(flow.step).read.review.profiles.single().name)
        assertEquals(SciFinStep.NeedsPassword, sciFinStep(text("schema-10-encrypted.json"), null))
        assertEquals(SciFinStep.WrongPassword(1), sciFinStep(text("schema-10-encrypted.json"), "violet staircase 4"))
    }

    // SPEC:R19
    @Test
    fun `a schema-11 file is refused whole and nothing is written`() = withScope {
        val (repo, _) = freshStore()
        val flow = SciFinFlow()
        flow.open(file("schema-11.json"))
        val refused = assertIs<SciFinStep.Refused>(flow.step)
        assertEquals(SciFinRefusal.NEWER_SCHEMA, refused.problem.reason)
        assertEquals(11, refused.problem.schema)
        assertEquals(null, flow.read)
        assertFalse(flow.canConfirm)
        assertTrue(repo.profiles().isEmpty(), "nothing written")
        assertEquals(SciFinRefusal.OTHER_APP, assertIs<SciFinStep.Refused>(sciFinStep(text("other-app.json"), null)).problem.reason)
        assertEquals(SciFinRefusal.NOT_A_BACKUP, assertIs<SciFinStep.Refused>(sciFinStep("a receipt", null)).problem.reason)
    }

    // SPEC:R137 SPEC:R12
    @Test
    fun `Confirm stays off until each recurring expense has a category`() {
        val flow = SciFinFlow()
        flow.open(file("schema-10.json"))
        // the card's payoff is filed first, so only the expense holds Confirm
        flow.asks().filter { it.card }.forEach { flow.create(it, "Card payments", "c-card") }
        val rent = flow.asks().single { !it.card }
        assertEquals(null, rent.categoryId)
        assertFalse(flow.canConfirm)
        assertEquals(listOf("Rent"), flow.waiting())
        flow.create(rent, "Housing", "c-housing")
        assertTrue(flow.canConfirm)
        assertEquals("Housing", flow.read!!.profiles.single().categories.single { it.id == flow.asks().single { !it.card }.categoryId }.name)
        assertTrue(flow.waiting().isEmpty())
        assertTrue(SciFinImport.canConfirm(flow.read!!))
    }

    // SPEC:R139 SPEC:R137
    @Test
    fun `a card whose 40_00 sweep needs a payoff category asks for one beside its expense, and Confirm waits for both`() {
        val flow = SciFinFlow()
        flow.open(OpenedFile("card.json", CARD_FILE.encodeToByteArray()))
        val asks = flow.asks()
        assertEquals(listOf("Orbita card payment" to false, "Orbita card" to true), asks.map { it.name to it.card })
        assertEquals(4000L, asks.single { it.card }.figure, "what the card's rows to file paid")
        assertEquals(listOf("Orbita card payment", "Orbita card"), flow.waiting())
        flow.pick(asks.single { !it.card }, "c-home")
        assertFalse(flow.canConfirm)
        flow.create(flow.asks().single { it.card }, "Card spending", "c-card")
        assertTrue(flow.canConfirm)
        assertEquals("c-card", flow.asks().single { it.card }.categoryId)
    }

    companion object {
        /** A linked card with no charge logged and a 40.00 sweep (SPEC R139), as SciFinImportTest's card file. */
        val CARD_FILE = """{"app":"sci-fin","schemaVersion":10,"profiles":[{"id":"p","name":"Mine","savings":100000,"settings":{},
            "categories":[{"id":"c-fun","profileId":"p","name":"Fun"},{"id":"c-home","profileId":"p","name":"Home"}],
            "recurringExpenses":[{"id":"r-card","profileId":"p","name":"Orbita card payment","amount":4000,"cadence":"monthly",
              "firstDueDate":"2026-03-01","dueDate":"2026-04-01","dueDateAnchorDay":1,"dateMode":"fixedDate","lastSweptMonth":"2026-03","linkedAccountId":"a-card"}],
            "accounts":[{"id":"a-card","profileId":"p","name":"Orbita card","type":"credit","balance":4000,"linkedRecurringExpenseId":"r-card"}],
            "transactions":[{"id":"t-s0","profileId":"p","date":"2026-03-01","loggedAt":0,"payee":"Recurring sweep","amount":4000,"key":"rec:r-card","targetLabel":"x"}]}]}"""


        fun text(name: String): String {
            val root = System.getProperty("tesoriere.root") ?: error("tesoriere.root is not set")
            return File(root, "shared/src/desktopTest/resources/scifin-backups/$name").readText()
        }

        fun file(name: String) = OpenedFile(name, text(name).encodeToByteArray())
    }
}
