package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppModelTest {
    private fun <T> withScope(block: suspend CoroutineScope.() -> T): T = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try { scope.block() } finally { scope.cancel() }
    }

    // SPEC:R16 SPEC:R149 SPEC:R07
    @Test
    fun `a fresh install opens on first run with Steel, the device's theme and language`() = withScope {
        val (repo, clock) = freshStore()
        val device = TestPlatform("it", dark = true)
        val ui = AppModel(repo, clock, { "x" }, device, this).settled { true }
        assertNull(ui.profile, "no Profile: first run")
        assertTrue(ui.storeOpen)
        assertEquals(Look(dark = true, accent = Accent.STEEL), ui.look)
        assertEquals(Lang.IT, ui.lang)
        assertEquals(It, ui.strings)

        device.deviceDark.value = false
        assertEquals(Look(dark = false, accent = Accent.STEEL), AppModel(repo, clock, { "x" }, device, this).settled { true }.look)
    }

    // SPEC:R149 SPEC:R16
    @Test
    fun `choosing Mauve changes the accent and is kept after a restart`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val first = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        first.settled { it.profile != null }
        first.setAccent(Accent.MAUVE)
        assertEquals(Accent.MAUVE, first.settled { it.look.accent == Accent.MAUVE }.look.accent)
        assertEquals(Accent.MAUVE, repo.appState()?.lookAccent)

        val again = AppModel(repo, clock, { "x" }, TestPlatform(), this).settled { it.profile != null }
        assertEquals(Look(dark = false, accent = Accent.MAUVE), again.look)
        assertEquals(ThemeChoice.DEVICE, again.choices.theme)
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `an Italian device reads Italian until English is chosen`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val model = AppModel(repo, clock, { "x" }, TestPlatform("it-IT"), this)
        assertEquals(Lang.IT, model.settled { it.profile != null }.lang)
        model.setLanguage(LanguageChoice.EN)
        val ui = model.settled { it.lang == Lang.EN }
        assertEquals(En, ui.strings)
        assertEquals(LanguageChoice.EN, repo.appState()?.lookLanguage)
    }

    // SPEC:R16
    @Test
    fun `a dark theme chosen holds whatever the device does`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val device = TestPlatform(dark = false)
        val model = AppModel(repo, clock, { "x" }, device, this)
        model.settled { it.profile != null }
        model.setTheme(ThemeChoice.DARK)
        assertTrue(model.settled { it.look.dark }.look.dark)
        model.setTheme(ThemeChoice.DEVICE)
        assertFalse(model.settled { !it.look.dark }.look.dark)
        device.deviceDark.value = true
        assertTrue(model.settled { it.look.dark }.look.dark, "as the device, the device's change is followed")
    }

    // SPEC:R141 SPEC:R145
    @Test
    fun `a write that fails leaves the app open on what was stored, and says so`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        val before = model.settled { it.profile != null }
        // a step that throws stands for the store failing mid-transaction (disk full, busy): the scope must not die
        model.update { error("disk full") }
        val after = model.settled { it.storeError }
        assertEquals(before.profile, after.profile, "nothing written, the Profile as stored")
        model.setAccent(Accent.MAUVE)
        val again = model.settled { it.look.accent == Accent.MAUVE }
        assertFalse(again.storeError, "the next write that succeeds clears it")
    }

    // SPEC:R141 SPEC:R145
    @Test
    fun `storeError survives a device theme change and a reload, and only a write that succeeds clears it`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val device = TestPlatform(dark = false)
        val model = AppModel(repo, clock, { "x" }, device, this)
        model.settled { it.profile != null }
        model.update { error("disk full") }
        model.settled { it.storeError }
        device.deviceDark.value = true
        assertTrue(model.settled { it.look.dark }.storeError, "the device's theme changing is no write")
        clock.setDay(kotlinx.datetime.LocalDate(2027, 1, 1))
        model.reload()
        assertTrue(model.settled { it.today.year == 2027 }.storeError, "a read is no write")
        model.setAccent(Accent.MAUVE)
        assertFalse(model.settled { it.look.accent == Accent.MAUVE }.storeError)
    }

    // SPEC:R141 SPEC:R21 (Save leaves the form on success only)
    @Test
    fun `a payment's saved callback runs once it is stored, and not when the write fails`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        repo.update("p-1") { it.copy(categories = listOf(com.hazia.tesoriere.Fixture.category("groc", "Groceries").copy(profileId = "p-1"))) }
        var n = 0
        var failing = false
        // an id that cannot be had stands for the store failing mid-write
        val model = AppModel(repo, clock, { if (failing) error("disk full") else "pay-${++n}" }, TestPlatform(), this)
        model.settled { it.profile != null }
        val draft = com.hazia.tesoriere.payments.PaymentDraft(clock.today(), 1240, com.hazia.tesoriere.payments.PaymentSource.Savings, "Shop",
            listOf(com.hazia.tesoriere.payments.Part("groc", 1240)))
        var saved = 0
        model.recordPayment(draft) { saved++ }.join()
        assertEquals(1, saved)
        assertEquals(1, repo.load("p-1")!!.payments.size)
        failing = true
        model.recordPayment(draft) { saved++ }.join()
        assertEquals(1, saved, "a write that fails leaves the form where it is")
        assertTrue(model.state.value.storeError)
    }

    // SPEC:R16 SPEC:R20
    @Test
    fun `a reload reads the day again`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        clock.setDay(kotlinx.datetime.LocalDate(2027, 1, 1))
        model.reload()
        assertEquals(kotlinx.datetime.LocalDate(2027, 1, 1), model.settled { it.today.year == 2027 }.today)
    }

    // SPEC:R70 SPEC:R141
    @Test
    fun `the window's close waits for the month catch-up written at open`() = runBlocking {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        // the model's work runs on this one thread: nothing of the open has run when the close asks
        val scope = CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        try {
            val model = AppModel(repo, clock, { "x" }, TestPlatform(), scope)
            model.awaitWrites()
            assertFalse(model.state.value.loading, "the open, with its catch-up write, is waited for")
            assertEquals("Main", model.state.value.profile?.profile?.name)
        } finally {
            scope.cancel()
        }
    }

    /** [clock], whose day the month catch-up and the show after it cannot have for the next [failures] tries: an open that fails with nothing written. */
    private class FailingClock(private val clock: com.hazia.tesoriere.engine.Clock) : com.hazia.tesoriere.engine.Clock by clock {
        @Volatile var failures = 0
        override fun today(): kotlinx.datetime.LocalDate {
            if (failures > 0 && Thread.currentThread().stackTrace.any { it.methodName == "runCatchUp" || it.methodName == "show" }) { failures--; error("unreadable") }
            return clock.today()
        }
    }

    /** A model on this one thread whose open meets [failures] failures, its Profile last processed in December and opened on 1 January. */
    private fun openFailing(failures: Int, block: suspend (AppModel, FailingClock) -> Unit) = runBlocking {
        val (repo, day) = freshStore()
        repo.createProfile("Main", "p-1")
        day.setDay(kotlinx.datetime.LocalDate(2027, 1, 1))
        val clock = FailingClock(day)
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val model = AppModel(repo, clock, { "x" }, TestPlatform(), scope)
            clock.failures = failures
            model.awaitWrites()
            block(model, clock)
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R70 SPEC:R144
    @Test
    fun `a Profile first read on the return to the app has its missed months processed`() = openFailing(Int.MAX_VALUE) { model, clock ->
        assertTrue(model.state.value.unread)
        assertNull(model.state.value.profile)
        clock.failures = 0
        model.reload()
        assertEquals("2027-01", model.settled { it.profile != null }.profile?.settings?.lastMonthProcessed)
    }

    // SPEC:R70 SPEC:R141
    @Test
    fun `a Profile shown after an open that failed once has its missed months processed`() = openFailing(1) { model, _ ->
        assertTrue(model.state.value.storeError)
        assertEquals("2027-01", model.state.value.profile?.settings?.lastMonthProcessed)
    }

    // SPEC:R70
    @Test
    fun `a return to an app left open across the 1st leaves the new month to the user`() = withScope {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), this)
        model.settled { it.profile != null }
        clock.setDay(kotlinx.datetime.LocalDate(2027, 1, 1))
        model.reload()
        model.awaitWrites()
        assertEquals(2027, model.state.value.today.year, "the day is read again")
        assertEquals("2026-12", model.state.value.profile?.settings?.lastMonthProcessed)
        model.startMonth().join()
        assertEquals("2027-01", model.state.value.profile?.settings?.lastMonthProcessed)
    }

    // SPEC:R144 SPEC:R145
    @Test
    fun `a store not opened still opens the app, with its notice and no data`() = withScope {
        val model = AppModel(null, com.hazia.tesoriere.TestClock(kotlinx.datetime.LocalDate(2026, 12, 12)), { "x" }, TestPlatform(), this,
            listOf(StartNotice.StoreBusy))
        val ui = model.settled { true }
        assertFalse(ui.storeOpen)
        assertNull(ui.profile)
        assertEquals(listOf<StartNotice>(StartNotice.StoreBusy), ui.notices)
    }

    // a write whose launch is cancelled before it starts leaves nothing to wait for
    @Test
    fun `a write cancelled before it starts never holds the window's close`() = runBlocking {
        val (repo, clock) = freshStore()
        repo.createProfile("Main", "p-1")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val model = AppModel(repo, clock, { "x" }, TestPlatform(), scope)
        model.settled { it.profile != null }
        scope.cancel()
        model.startMonth()
        kotlinx.coroutines.withTimeout(2_000) { model.awaitWrites() }
    }
}
