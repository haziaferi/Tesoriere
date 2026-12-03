package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.receipts.Refusal
import com.hazia.tesoriere.ui.screens.thismonth.ReceiptsRow
import com.hazia.tesoriere.ui.screens.thismonth.receiptsRow
import com.hazia.tesoriere.ui.screens.thismonth.refusalText
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentSource
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The receipts counted on open (SPEC R29, R30, R116): a real folder of synthetic receipt files
 * under build/, read through FileReceiptFolder, and deleted after each test. Every store, id and
 * figure here is made up.
 */
class ReceiptInboxTest {
    private fun <T> withFolder(block: suspend CoroutineScope.(File) -> T): T = runBlocking {
        val run = File("build/receipt-inbox-test/${UUID.randomUUID()}").absoluteFile
        val dir = File(run, "Chatelaine").apply { mkdirs() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            scope.block(dir)
        } finally {
            scope.cancel()
            run.deleteRecursively()
            run.parentFile.delete()
        }
    }

    /** One receipt as Chatelaine's spec, rule 123, writes it: one line, its price the total. */
    private fun receipt(id: String, day: String, cents: Long, currency: String = "EUR") =
        """{"format":1,"receiptId":"$id","store":"Mercato Lume","date":"$day","currency":"$currency","totalPaid":$cents,""" +
            """"lines":[{"name":"bread","quantity":1,"pricePaid":$cents,"categoryId":"ch-groc","categoryName":"Groceries"}]}"""

    private fun File.write(name: String, text: String) = File(this, name).writeText(text, Charsets.UTF_8)

    /** The files of [dir] by name, with their bytes, to show the folder untouched. */
    private fun contents(dir: File) = dir.listFiles().orEmpty().sortedBy { it.name }.map { it.name to it.readBytes().toList() }

    /** The test device, counting how often a receipt folder is asked for. */
    private class CountingPlatform(private val inner: TestPlatform = TestPlatform()) : Platform by inner {
        var asked = 0
        override fun receiptFolder(ref: String): ReceiptFolder? { asked++; return inner.receiptFolder(ref) }
    }

    /** A store whose Profile p-1 is the receipt Profile with [dir] as its folder (SPEC R112). */
    private suspend fun storeWithFolder(dir: File) = freshStore().also { (repo, _) ->
        repo.createProfile("Main", "p-1")
        repo.updateWithApp("p-1") { app, d -> Receipts.chooseFolder(app, d, dir.path) }
    }

    // SPEC:R29 SPEC:R116
    @Test
    fun `three new files give three waiting on open and change nothing`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 1290))
        dir.write("chatelaine-receipt-rc-2.json", receipt("rc-2", "2026-12-12", 4870))
        dir.write("chatelaine-receipt-rc-3.json", receipt("rc-3", "2026-12-10", 820))
        dir.write("notes.txt", "not a receipt")
        val (repo, clock) = storeWithFolder(dir)
        val before = repo.open() to repo.appState()
        val files = contents(dir)

        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        val inbox: ReceiptInbox = model.receipts
        inbox.scan().join()
        val s = inbox.waiting.value

        assertEquals(listOf("rc-1", "rc-2", "rc-3"), s.ready.map { it.receiptId })
        assertEquals(emptyList(), s.refused)
        assertTrue(s.reachable)
        assertEquals(LocalDate(2026, 12, 12), s.lastDate, "the newest of the waiting receipts' days")
        val ui = model.state.value
        assertEquals(ReceiptsRow.Counted(3, LocalDate(2026, 12, 12), 0), receiptsRow(ui.profile!!, ui.app, s))
        // nothing recorded, and the folder as it was (SPEC R27, R30)
        model.awaitWrites()
        assertEquals(before, repo.open() to repo.appState())
        assertEquals(files, contents(dir))
    }

    // SPEC:R30
    @Test
    fun `a folder taken away gives a notice and no count`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 1290))
        val (repo, clock) = storeWithFolder(dir)
        val stored = repo.open() to repo.appState()
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        model.receipts.scan().join()
        assertEquals(1, model.receipts.waiting.value.ready.size)

        dir.deleteRecursively()
        // back to the app: the folder is read again
        model.receipts.scan().join()
        val s = model.receipts.waiting.value
        assertEquals(false, s.reachable)
        assertEquals(emptyList(), s.ready, "no count")
        val ui = model.state.value
        assertEquals(ReceiptsRow.Unreachable(dir.path), receiptsRow(ui.profile!!, ui.app, s), "named as the device names it, once, at the scan")
        assertEquals("Chatelaine is gone or no longer allowed. No receipt was recorded.", En.folderGone("Chatelaine"))
        model.awaitWrites()
        assertEquals(stored, repo.open() to repo.appState(), "nothing recorded (SPEC R30)")
    }

    // SPEC:R112
    @Test
    fun `a Profile other than the receipt Profile scans nothing`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 1290))
        val (repo, clock) = storeWithFolder(dir)
        // a second Profile, opened: p-1 keeps the receipt folder
        repo.createProfile("Holiday flat", "p-2")
        val device = CountingPlatform()
        val model = AppModel(repo, clock, { "x" }, device, this)
        val ui = model.settled { it.profile?.profileId == "p-2" }
        model.receipts.scan().join()

        assertEquals(0, device.asked, "the folder is never asked for")
        val s = model.receipts.waiting.value
        assertEquals(emptyList(), s.ready)
        assertEquals(emptyList(), s.refused)
        assertEquals(ReceiptsRow.Hidden, receiptsRow(ui.profile!!, ui.app, s), "no receipts row on This month")
    }

    // SPEC:R30
    @Test
    fun `a file refused for currency is listed with both currencies`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 1290))
        dir.write("chatelaine-receipt-rc-32.json", receipt("rc-32", "2026-12-11", 2500, currency = "USD"))
        val (repo, clock) = storeWithFolder(dir)
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        model.receipts.scan().join()
        val s = model.receipts.waiting.value

        assertEquals(listOf("rc-1"), s.ready.map { it.receiptId })
        val refusal = Refusal.OtherCurrency("USD", "EUR")
        assertEquals(listOf("chatelaine-receipt-rc-32.json" to refusal), s.refused)
        assertEquals("In USD; this Profile is in EUR", refusalText(refusal, En))
        assertEquals("In USD; questo Profilo è in EUR", refusalText(refusal, It))
        val ui = model.state.value
        assertEquals(ReceiptsRow.Counted(1, LocalDate(2026, 12, 9), 1), receiptsRow(ui.profile!!, ui.app, s))
    }

    /** The receipt folder on [dir], counting each listing and each file read; the very first read waits at [gate]. */
    private class WatchedPlatform(private val gated: Boolean = false) : Platform by TestPlatform() {
        val listed = AtomicInteger()
        val reads = AtomicInteger()
        val entered = CountDownLatch(1)
        val gate = CountDownLatch(1)
        var picked: String? = null
        val released = mutableListOf<String>()
        override suspend fun pickFolder(): String? = picked
        override fun releaseFolder(ref: String) { released += ref }
        override fun receiptFolder(ref: String): ReceiptFolder? {
            val inner = TestPlatform().receiptFolder(ref) ?: return null
            return object : ReceiptFolder {
                override fun names(): List<String> { listed.incrementAndGet(); return inner.names() }
                override fun read(name: String): ByteArray? {
                    if (reads.incrementAndGet() == 1 && gated) { entered.countDown(); gate.await(5, TimeUnit.SECONDS) }
                    return inner.read(name)
                }
            }
        }
    }

    /** A payment holding receipt id [receiptId], on [day], filed under Groceries. */
    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun paid(receiptId: String, day: LocalDate) = Payment(
        "pay-$receiptId", "p-1", day, kotlin.time.Instant.parse("2026-12-12T10:00:00Z"), 240, PaymentSource.Savings,
        "Mercato Lume", listOf(Part("groc", 240)), receiptId = receiptId,
    )

    // SPEC:R29 SPEC:R116
    @Test
    fun `a write reads the folder no more and drops the receipt it recorded`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 240))
        dir.write("chatelaine-receipt-rc-2.json", receipt("rc-2", "2026-12-10", 820))
        val (repo, clock) = storeWithFolder(dir)
        repo.update("p-1") { it.copy(categories = listOf(Fixture.category("groc", "Groceries").copy(profileId = "p-1"))) }
        val device = WatchedPlatform()
        val model = AppModel(repo, clock, { "x" }, device, this)
        model.settled { it.profile != null }
        model.receipts.scan().join()
        assertEquals(listOf("rc-1", "rc-2"), model.receipts.waiting.value.ready.map { it.receiptId })
        val (listed, reads) = device.listed.get() to device.reads.get()

        model.update { it.copy(payments = it.payments + paid("rc-1", LocalDate(2026, 12, 9))) }
        model.awaitWrites()
        delay(300)
        assertEquals(listed to reads, device.listed.get() to device.reads.get(), "the folder is not listed or read after a write")
        assertEquals(listOf("rc-2"), model.receipts.waiting.value.ready.map { it.receiptId })
        assertEquals(LocalDate(2026, 12, 10), model.receipts.waiting.value.lastDate)
    }

    // SPEC:R29
    @Test
    fun `two scans started back to back read the folder once to completion and the newest wins`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 240))
        dir.write("chatelaine-receipt-rc-2.json", receipt("rc-2", "2026-12-10", 820))
        dir.write("chatelaine-receipt-rc-3.json", receipt("rc-3", "2026-12-11", 190))
        val (repo, clock) = storeWithFolder(dir)
        val device = WatchedPlatform(gated = true)
        val model = AppModel(repo, clock, { "x" }, device, this)
        model.settled { it.profile != null }
        // the open's scan waits in its first read; a fourth file arrives, and the app comes back
        assertTrue(device.entered.await(5, TimeUnit.SECONDS), "the first scan reads")
        dir.write("chatelaine-receipt-rc-4.json", receipt("rc-4", "2026-12-12", 310))
        val second = model.receipts.scan()
        device.gate.countDown()
        second.join()
        delay(300)
        assertEquals(1 + 4, device.reads.get(), "the first scan stops after the read it was in")
        assertEquals(listOf("rc-1", "rc-2", "rc-3", "rc-4"), model.receipts.waiting.value.ready.map { it.receiptId })
    }

    // SPEC:R29
    @Test
    fun `the last receipt's day comes from a recorded payment newer than every waiting file`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 240))
        val (repo, clock) = storeWithFolder(dir)
        repo.update("p-1") {
            it.copy(categories = listOf(Fixture.category("groc", "Groceries").copy(profileId = "p-1")), payments = listOf(paid("rc-0", LocalDate(2026, 12, 11))))
        }
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        model.receipts.scan().join()
        assertEquals(listOf("rc-1"), model.receipts.waiting.value.ready.map { it.receiptId })
        assertEquals(LocalDate(2026, 12, 11), model.receipts.waiting.value.lastDate)
    }

    // SPEC:R30
    @Test
    fun `a folder that cannot be listed gives the folder-gone notice, not none waiting`() = withFolder { dir ->
        val (repo, clock) = storeWithFolder(dir)
        val device = object : Platform by TestPlatform() {
            override fun receiptFolder(ref: String): ReceiptFolder = object : ReceiptFolder {
                override fun names(): List<String> = throw IOException("not allowed")
                override fun read(name: String): ByteArray? = null
            }
        }
        val model = AppModel(repo, clock, { "x" }, device, this)
        val ui = model.settled { it.profile != null }
        model.receipts.scan().join()
        assertEquals(false, model.receipts.waiting.value.reachable)
        assertEquals(ReceiptsRow.Unreachable(dir.path), receiptsRow(ui.profile!!, ui.app, model.receipts.waiting.value))
    }

    // SPEC:R29 SPEC:R16
    @Test
    fun `before the first scan, and for another folder, the row shows no count`() = withFolder { dir ->
        dir.write("chatelaine-receipt-rc-1.json", receipt("rc-1", "2026-12-09", 240))
        val (repo, clock) = storeWithFolder(dir)
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        val ui = model.settled { it.profile != null }
        val d = ui.profile!!
        assertEquals(ReceiptsRow.NotScanned, receiptsRow(d, ui.app, InboxState.NOT_SCANNED))
        model.receipts.scan().join()
        val s = model.receipts.waiting.value
        assertEquals(ReceiptsRow.Counted(1, LocalDate(2026, 12, 9), 0), receiptsRow(d, ui.app, s))
        val moved = d.copy(receiptSettings = d.receiptSettings!!.copy(folder = File(dir.parentFile, "Elsewhere").path))
        assertEquals(ReceiptsRow.NotScanned, receiptsRow(moved, ui.app, s), "a scan of another folder counts nothing here")
    }

    // SPEC:R28 SPEC:R112
    @Test
    fun `a new folder lets the old one go, and a folder another Profile holds lets the new one go`() = withFolder { dir ->
        val (repo, clock) = storeWithFolder(dir)
        val next = File(dir.parentFile, "Receipts").apply { mkdirs() }
        val device = WatchedPlatform().apply { picked = next.path }
        val model = AppModel(repo, clock, { "x" }, device, this)
        model.settled { it.profile != null }
        model.chooseReceiptFolder()
        model.settled { it.profile?.receiptSettings?.folder == next.path }
        model.awaitWrites()
        delay(200)
        assertEquals(listOf(dir.path), device.released)

        repo.createProfile("Holiday flat", "p-2")
        val other = WatchedPlatform().apply { picked = dir.path }
        val second = AppModel(repo, clock, { "x" }, other, this)
        second.settled { it.profile?.profileId == "p-2" }
        second.chooseReceiptFolder()
        delay(500)
        second.awaitWrites()
        assertEquals(listOf(dir.path), other.released, "nothing changed: the grant just taken goes")
        assertEquals(next.path, repo.load("p-1")!!.receiptSettings!!.folder)
    }
}
