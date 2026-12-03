package com.hazia.tesoriere.desktop

import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.TesoriereDatabase
import com.hazia.tesoriere.data.openTesoriereDatabase
import com.hazia.tesoriere.engine.SystemClock
import com.hazia.tesoriere.model.Category
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.state.AppModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class CloseTest {
    /** A store in its own folder, a model over it, and a save held open inside its transaction until [Held.release]. */
    private class Held(val repo: ProfileRepository, val model: AppModel, val inSave: CountDownLatch, val release: CountDownLatch, val scope: CoroutineScope)

    private fun held(block: suspend (Held) -> Unit) = runBlocking {
        val dir = Files.createTempDirectory("tesoriere-close").toFile()
        val db = (openTesoriereDatabase(File(dir, "tesoriere.db")) as StoreOpening.Opened<TesoriereDatabase>).store
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val release = CountDownLatch(1)
        try {
            val repo = ProfileRepository(db, SystemClock) { UUID.randomUUID().toString() }
            repo.createProfile("Main", "p-1")
            repo.update("p-1") { it.copy(categories = listOf(Category("health", "p-1", "Health"))) }
            // the save is held open inside its transaction: the payment's id is asked for there, and waits
            val inSave = CountDownLatch(1)
            val holding = AtomicBoolean(false)
            val ids = {
                if (holding.get()) { inSave.countDown(); release.await(10, TimeUnit.SECONDS) }
                UUID.randomUUID().toString()
            }
            val model = AppModel(repo, SystemClock, ids, DesktopPlatform(), scope)
            withTimeout(5_000) { model.state.first { !it.loading && it.profile != null } }
            holding.set(true)
            model.recordPayment(PaymentDraft(SystemClock.today(), 2340, PaymentSource.Savings, "Farmacia Centrale", listOf(Part("health", 2340))))
            assertTrue(inSave.await(5, TimeUnit.SECONDS), "the save started")
            block(Held(repo, model, inSave, release, scope))
        } finally {
            release.countDown()
            scope.cancel()
            db.close()
            dir.deleteRecursively()
        }
    }

    // PR C review (Medium, carried 2026-12-02): the process must not end in the middle of a save
    @Test
    fun `closing the window during a save keeps the payment`() = held { h ->
        var hidden = false
        val ended = CompletableDeferred<Unit>()
        closeAfterWrites(h.model, h.scope, hide = { hidden = true }, exit = { ended.complete(Unit) })
        assertTrue(hidden, "the window goes at once")
        delay(300)
        assertFalse(ended.isCompleted, "the process waits for the save")

        h.release.countDown()
        withTimeout(5_000) { ended.await() }
        assertEquals(1, h.repo.load("p-1")!!.payments.size, "the payment is stored")
    }

    // PR D review (M4): a write that never ends does not keep the process for ever
    @Test
    fun `closing the window during a save that hangs ends the process after the wait`() = held { h ->
        val ended = CompletableDeferred<Unit>()
        closeAfterWrites(h.model, h.scope, hide = {}, exit = { ended.complete(Unit) }, wait = 500.milliseconds)
        withTimeout(3_000) { ended.await() }
    }
}
