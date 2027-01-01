package com.hazia.tesoriere.ui.screens.scifin

import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinProfileCounts
import com.hazia.tesoriere.engine.SciFinRefusal
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.SciFinFlow
import com.hazia.tesoriere.ui.state.SciFinStep
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshDatabase
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.sciFinStep
import com.hazia.tesoriere.ui.state.settled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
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
    fun `Confirm stays off until each recurring expense has a category`() = runBlocking {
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
    fun `a card whose 40_00 sweep needs a payoff category asks for one beside its expense, and Confirm waits for both`() = runBlocking {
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

    // SPEC:R133 SPEC:R16
    @Test
    fun `the password's key is derived off the main thread, and Open is off while it runs`() {
        val main = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try {
            runBlocking(main) {
                val flow = SciFinFlow()
                flow.open(file("schema-10-encrypted.json"))
                assertFalse(flow.busy)
                val trying = launch { flow.tryPassword(password) }
                yield()
                assertTrue(flow.busy, "Open is off while the password is tried")
                // the main thread is free while the key is derived: this runs before the try ends
                val ranMeanwhile = async { trying.isActive }.await()
                assertTrue(ranMeanwhile, "the main thread was held while the key was derived")
                trying.join()
                assertFalse(flow.busy)
                assertIs<SciFinStep.Review>(flow.step)
            }
        } finally {
            main.close()
        }
    }

    /** [block] on a thread of its own, standing for the main thread, while the key is derived elsewhere. */
    private fun onMain(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        val main = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try { runBlocking(main, block) } finally { main.close() }
    }

    // SPEC:R133 SPEC:R19
    @Test
    fun `a password try that finishes after Close leaves the import closed`() = onMain {
        val flow = SciFinFlow()
        flow.open(file("schema-10-encrypted.json"))
        val trying = launch { flow.tryPassword(password) }
        yield()
        assertTrue(flow.busy)
        flow.clear()
        assertFalse(flow.busy, "Close lets the try go")
        trying.join()
        assertFalse(flow.started, "the late result is dropped")
        assertEquals(null, flow.read)
        assertFalse(flow.busy)
    }

    // SPEC:R133 SPEC:R19
    @Test
    fun `a password try that finishes after another file is opened leaves the other file's step`() = onMain {
        val flow = SciFinFlow()
        flow.open(file("schema-10-encrypted.json"))
        val trying = launch { flow.tryPassword(password) }
        yield()
        flow.open(file("schema-11.json"))
        trying.join()
        assertEquals(11, assertIs<SciFinStep.Refused>(flow.step).problem.schema, "the second file's step stands")
        assertEquals("schema-11.json", flow.name)
        assertFalse(flow.busy)
    }

    // SPEC:R134
    @Test
    fun `a file over 50 MB is refused as no backup, unread`() = runBlocking {
        val flow = SciFinFlow()
        flow.open(OpenedFile("huge.json", ByteArray(0), tooLarge = true))
        assertEquals(SciFinRefusal.NOT_A_BACKUP, assertIs<SciFinStep.Refused>(flow.step).problem.reason)
        assertEquals(50L * 1024 * 1024, MAX_OPENED_BYTES)
    }

    // SPEC:R137
    @Test
    fun `the asks are worked out once per read`() = runBlocking {
        val flow = SciFinFlow()
        flow.open(OpenedFile("card.json", CARD_FILE.encodeToByteArray()))
        val first = flow.asks()
        assertSame(first, flow.asks(), "the same read gives the same asks")
        flow.pick(first.single { !it.card }, "c-home")
        assertNotSame(first, flow.asks(), "a new read, new asks")
    }

    // SPEC:R19
    @Test
    fun `clearing the import drops the file and what was read of it`() = runBlocking {
        val flow = SciFinFlow()
        flow.open(file("schema-10.json"))
        assertTrue(flow.started)
        flow.clear()
        assertFalse(flow.started)
        assertEquals(null, flow.step)
        assertEquals(null, flow.read)
        assertEquals("", flow.name)
        assertTrue(flow.asks().isEmpty())
    }

    // SPEC:R19 SPEC:R16
    @Test
    fun `two taps on Import on first run add the file's Profiles once`() = withScope {
        val (repo, clock) = freshStore()
        var n = 0
        val model = AppModel(repo, clock, { "new-${++n}" }, TestPlatform(), this)
        model.settled { true }
        val read = confirmed(file("schema-10.json"))
        model.addSciFin(read)
        model.addSciFin(read)
        model.awaitWrites()
        assertEquals(listOf("Casa Prova"), repo.profiles().map { it.name })
        model.startEmpty()
        model.awaitWrites()
        assertEquals(listOf("Casa Prova"), repo.profiles().map { it.name }, "first run's choices do nothing once a Profile exists")
    }

    // SPEC:R141 SPEC:R19
    @Test
    fun `an import the store refuses says so, and adds nothing`() = withScope {
        val db = freshDatabase()
        val clock = com.hazia.tesoriere.TestClock(LocalDate(2026, 12, 12))
        var n = 0
        val repo = com.hazia.tesoriere.data.ProfileRepository(db, clock) { "id-${++n}" }
        repo.createProfile("Main", "p-1")
        // the same store under an id source that fails mid-write, as a store failing (disk full, busy): the transaction rolls back
        val failing = com.hazia.tesoriere.data.ProfileRepository(db, clock) { error("no id") }
        val model = AppModel(failing, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        var done: Boolean? = null
        model.addSciFin(confirmed(file("schema-10.json"))) { done = it }
        model.awaitWrites()
        assertEquals(false, done)
        assertTrue(model.state.value.storeError)
        assertEquals(listOf("Main"), repo.profiles().map { it.name })
        var fine: Boolean? = null
        AppModel(repo, clock, { "x-${System.nanoTime()}" }, TestPlatform(), this).apply {
            settled { it.profile != null }
            addSciFin(confirmed(file("schema-10.json"))) { fine = it }
            awaitWrites()
        }
        assertEquals(true, fine)
    }

    // SPEC:R141 SPEC:R19 SPEC:R16
    @Test
    fun `a first-run import whose write fails leaves no Profile, and the retry adds one copy with the look picked`() = withScope {
        val db = freshDatabase()
        val clock = com.hazia.tesoriere.TestClock(LocalDate(2026, 12, 12))
        var n = 0
        val repo = com.hazia.tesoriere.data.ProfileRepository(db, clock) { "id-${++n}" }
        // the store fails mid-write: Profiles and look are one write, so neither is left
        val failing = com.hazia.tesoriere.data.ProfileRepository(db, clock) { error("no id") }
        val model = AppModel(failing, clock, { "x" }, TestPlatform(), this)
        model.settled { true }
        model.setAccent(com.hazia.tesoriere.model.Accent.MAUVE)
        var done: Boolean? = null
        model.addSciFin(confirmed(file("schema-10.json"))) { done = it }
        model.awaitWrites()
        assertEquals(false, done)
        assertTrue(repo.profiles().isEmpty(), "no Profile without its look")
        assertEquals(null, repo.appState())
        // the retry, on a store that works, adds one copy, with the look
        val retry = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        retry.settled { true }
        retry.setAccent(com.hazia.tesoriere.model.Accent.MAUVE)
        retry.addSciFin(confirmed(file("schema-10.json")))
        retry.awaitWrites()
        assertEquals(listOf("Casa Prova"), repo.profiles().map { it.name })
        assertEquals(com.hazia.tesoriere.model.Accent.MAUVE, repo.appState()?.lookAccent)
    }

    // SPEC:R70 SPEC:R19 SPEC:R74
    @Test
    fun `a first-run import of a March backup on 1 January opens with its ten missed rents processed`() = withScope {
        val (repo, clock) = freshStore(LocalDate(2027, 1, 1))
        var n = 0
        val model = AppModel(repo, clock, { "new-${++n}" }, TestPlatform(), this)
        model.settled { true }
        val read = confirmed(file("schema-10.json"))
        assertEquals(125_000L, read.review.profiles.single().savings)
        var done: Boolean? = null
        model.addSciFin(read) { done = it }
        model.awaitWrites()
        assertEquals(true, done)

        val shown = model.state.value.profile!!
        assertEquals(-825_000L, shown.savingsAmount, "1,250.00 less ten rents of 950.00")
        val rents = shown.transactions.filter { it.key.startsWith("rec:") && it.date > LocalDate(2026, 3, 31) }.map { it.date }.sorted()
        assertEquals((4..12).map { LocalDate(2026, it, 1) } + LocalDate(2027, 1, 1), rents)
        assertEquals("2027-01", shown.settings.lastMonthProcessed)
        assertTrue(shown.settings.catchUpSummaryPending, "the absence is told")
        assertEquals(shown, repo.load(shown.profileId), "stored as shown")

        // the next launch finds nothing left to process
        val again = AppModel(repo, clock, { "again-${++n}" }, TestPlatform(), this).settled { it.profile != null }
        assertEquals(shown, again.profile)
    }

    // SPEC:R19 SPEC:R70
    @Test
    fun `an import keeps the file's figures until its Profile is opened, and leaves the open one's new month to the user`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        var n = 0
        val model = AppModel(repo, clock, { "new-${++n}" }, TestPlatform(), this)
        model.settled { it.profile != null }
        clock.setDay(LocalDate(2027, 1, 1))
        model.addSciFin(confirmed(file("schema-10.json")))
        model.awaitWrites()
        val added = repo.load(repo.profiles().single { it.name == "Casa Prova" }.id)!!
        assertEquals(125_000L, added.savingsAmount, "as the review showed")
        assertEquals("2026-02", added.settings.lastMonthProcessed)
        assertEquals("2026-12", model.state.value.profile?.settings?.lastMonthProcessed, "Main was open already: Start January is asked")

        // opened, its months are processed
        assertEquals(null, repo.switchTo(added.profileId))
        val opened = AppModel(repo, clock, { "open-${++n}" }, TestPlatform(), this).settled { it.profile != null }.profile!!
        assertEquals("Casa Prova", opened.profile.name)
        assertEquals(-825_000L, opened.savingsAmount)
    }

    // SPEC:R141 SPEC:R70
    @Test
    fun `an import that landed is not reported as failed when its missed months cannot be written`() = withScope {
        val (repo, clock) = freshStore(LocalDate(2027, 1, 1))
        // an id that cannot be had for the rents' rows stands for the store failing during the catch-up
        val model = AppModel(repo, clock, { error("disk full") }, TestPlatform(), this)
        model.settled { true }
        var done: Boolean? = null
        model.addSciFin(confirmed(file("schema-10.json"))) { done = it }
        model.awaitWrites()
        assertEquals(true, done, "the Profile is there: a second Import would add it twice")
        assertTrue(model.state.value.storeError)
        assertFalse(model.state.value.unread)
        assertEquals(125_000L, model.state.value.profile?.savingsAmount, "shown as stored")
        assertEquals(listOf("Casa Prova"), repo.profiles().map { it.name })
        // the next launch processes them
        var n = 0
        assertEquals(-825_000L, AppModel(repo, clock, { "new-${++n}" }, TestPlatform(), this).settled { it.profile != null }.profile?.savingsAmount)
    }

    /** [f] read, each ask given a new category. */
    private suspend fun confirmed(f: OpenedFile): com.hazia.tesoriere.engine.SciFinRead.Ok {
        val flow = SciFinFlow()
        flow.open(f)
        flow.asks().forEachIndexed { i, a -> flow.create(a, "Bills $i", "c-new-$i") }
        assertTrue(flow.canConfirm)
        return flow.read!!
    }

    companion object {
        /** A linked card with no charge logged and a 40.00 sweep (SPEC R139), as SciFinImportTest's card file. */
        val CARD_FILE = """{"app":"sci-fin","schemaVersion":10,"profiles":[{"id":"p","name":"Mine","savings":100000,"settings":{},
            "categories":[{"id":"c-fun","profileId":"p","name":"Fun"},{"id":"c-home","profileId":"p","name":"Home"}],
            "recurringExpenses":[{"id":"r-card","profileId":"p","name":"Orbita card payment","amount":4000,"cadence":"monthly",
              "firstDueDate":"2026-03-01","dueDate":"2026-04-01","dueDateAnchorDay":1,"dateMode":"fixedDate","lastSweptMonth":"2026-03","linkedAccountId":"a-card"}],
            "accounts":[{"id":"a-card","profileId":"p","name":"Orbita card","type":"credit","balance":4000,"linkedRecurringExpenseId":"r-card"}],
            "transactions":[{"id":"t-s0","profileId":"p","date":"2026-03-01","loggedAt":0,"payee":"Recurring sweep","amount":4000,"key":"rec:r-card","targetLabel":"x"}]}]}"""

        /** [CARD_FILE] with a second recurring expense, Phone: three names wait for a category. */
        val THREE_FILE = CARD_FILE.replace("""linkedAccountId":"a-card"}]""", """linkedAccountId":"a-card"},
            {"id":"r-phone","profileId":"p","name":"Phone","amount":1200,"cadence":"monthly","firstDueDate":"2026-03-05","dueDate":"2026-04-05",
              "dueDateAnchorDay":5,"dateMode":"fixedDate","lastSweptMonth":"2026-03"}]""")

        fun text(name: String): String {
            val root = System.getProperty("tesoriere.root") ?: error("tesoriere.root is not set")
            return File(root, "shared/src/desktopTest/resources/scifin-backups/$name").readText()
        }

        fun file(name: String) = OpenedFile(name, text(name).encodeToByteArray())
    }
}
