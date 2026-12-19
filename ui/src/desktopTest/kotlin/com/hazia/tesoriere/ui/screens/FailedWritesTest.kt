package com.hazia.tesoriere.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.useWriterConnection
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.TesoriereDatabase
import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Platform
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the app says when the store cannot be written or read, where it happened (SPEC R141, R144). */
@OptIn(ExperimentalTestApi::class)
class FailedWritesTest {
    private val day = MockupData.today
    @Volatile private var full = false

    /** Reading the store fails while [unreadable]: what the model shows of it is worked out from the device's language. */
    private class Device(private val folder: String? = null) : Platform by TestPlatform() {
        override suspend fun pickFolder() = folder
        @Volatile var unreadable = false
        override val deviceLanguage: String get() = if (unreadable && Thread.currentThread().stackTrace.any { it.methodName == "show" }) error("unreadable") else "en"
    }

    private fun app(
        phone: Boolean, nav: Nav, profile: Boolean = true, device: () -> Device = { Device() },
        block: suspend DesktopComposeUiTest.(AppModel, ProfileRepository, TesoriereDatabase) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val run: suspend DesktopComposeUiTest.() -> Unit = {
            val db = freshDatabase(day)
            var n = 0
            val clock = TestClock(day)
            val repo = ProfileRepository(db, clock) { "id-${++n}" }
            if (profile) {
                repo.createProfile("Main", "p-1")
                repo.update("p-1") { p -> p.copy(payments = MockupData.payments.map { it.copy(profileId = "p-1") }, settings = p.settings.copy(lastMonthProcessed = "2026-12")) }
            }
            val model = AppModel(repo, clock, { if (full) error("disk full") else "x-${++n}" }, device(), scope)
            setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
            waitUntil(timeoutMillis = 5_000) { !model.state.value.loading }
            waitForIdle()
            block(model, repo, db)
        }
        try { if (phone) phoneTest(run) else pcTest(run) } finally { scope.cancel() }
    }

    /** From now on the store takes no change, and is still read. */
    private suspend fun TesoriereDatabase.refuse() = useWriterConnection { c ->
        for (table in listOf("app_state", "settings")) for (change in listOf("INSERT", "UPDATE")) {
            c.usePrepared("CREATE TRIGGER full_${table}_$change BEFORE $change ON $table BEGIN SELECT RAISE(ABORT, 'full'); END") { it.step() }
        }
    }

    private fun ComposeUiTest.shown(text: String) = onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.failedLine() = onAllNodes(hasTestTag("save-failed")).fetchSemanticsNodes().isNotEmpty()

    // SPEC:R141 SPEC:R16
    @Test
    fun `a change in Settings that is not stored says so there, until Settings is left`() {
        for (phone in listOf(true, false)) {
            val nav = Nav(Screen.AtPlace(Place.PLAN))
            app(phone, nav) { model, _, db ->
                nav.go(Screen.Settings); waitForIdle()
                assertFalse(failedLine())
                db.refuse()
                model.setAccent(Accent.entries.last())
                waitUntil(timeoutMillis = 5_000) { failedLine() }
                assertTrue(shown("This could not be saved."))
                nav.back(); waitForIdle()
                nav.go(Screen.Settings); waitForIdle()
                assertFalse(failedLine(), "phone $phone")
            }
        }
    }

    // SPEC:R70 SPEC:R141
    @Test
    fun `a month that is not stored keeps its question, with the line`() {
        val nav = Nav(Screen.AtPlace(Place.PLAN))
        app(true, nav) { model, _, db ->
            model.update { p -> p.copy(settings = p.settings.copy(lastMonthProcessed = "2026-11")) }
            waitUntil(timeoutMillis = 5_000) { shown("Start December") }
            onNodeWithText("Start December").performClick()
            waitForIdle()
            db.refuse()
            onAllNodes(hasText("Start December")).onLast().performClick()
            waitUntil(timeoutMillis = 5_000) { failedLine() }
            assertEquals(Screen.NewMonth, nav.current)
            assertTrue(shown("Start December?"))
            onNodeWithText("Not yet").performClick()
            waitForIdle()
            assertEquals(Screen.AtPlace(Place.PLAN), nav.current)
        }
    }

    // SPEC:R16 SPEC:R141
    @Test
    fun `Start empty that is not stored says so on first run`() {
        for (phone in listOf(true, false)) app(phone, Nav(), profile = false) { model, _, _ ->
            full = true
            onNodeWithText("Start empty").performClick()
            waitUntil(timeoutMillis = 5_000) { failedLine() }
            assertNull(model.state.value.profile)
            assertTrue(shown("Start empty"), "phone $phone")
            full = false
            onNodeWithText("Start empty").performClick()
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
        }
    }

    // SPEC:R144 SPEC:R16
    @Test
    fun `a store that cannot be read shows the notice, never first run, and Try again opens it`() {
        lateinit var device: Device
        app(true, Nav(), device = { Device().also { device = it; it.unreadable = true } }) { model, _, _ ->
            assertTrue(model.state.value.unread)
            assertFalse(shown("Start empty"))
            onNodeWithText("Try again").performClick()
            waitForIdle()
            model.awaitWrites()
            waitForIdle()
            assertTrue(model.state.value.unread, "still unread")
            device.unreadable = false
            waitForIdle()
            onNodeWithText("Try again").performClick()
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
            waitForIdle()
            assertFalse(shown("Try again"))
        }
        app(false, Nav(), device = { Device().also { it.unreadable = true } }) { _, _, _ -> assertTrue(shown("Try again") && !shown("Start empty")) }
    }

    // SPEC:R141
    @Test
    fun `a payment whose move landed is gone from the screen though the store could not be read after it`() {
        lateinit var device: Device
        app(true, Nav(Screen.AtPlace(Place.LEDGER)), device = { Device().also { device = it } }) { model, repo, _ ->
            device.unreadable = true
            var landed = false
            model.trashPayment("ikea") { landed = true }
            model.awaitWrites()
            device.unreadable = false
            assertTrue(landed)
            assertTrue(model.state.value.profile!!.payments.none { it.id == "ikea" })
            assertFalse(model.state.value.storeError)
            assertTrue(repo.load("p-1")!!.payments.none { it.id == "ikea" })
        }
    }

    // SPEC:R141 SPEC:R28
    @Test
    fun `a receipt folder picked from This month and not stored says so there`() {
        val nav = Nav(Screen.AtPlace(Place.THIS_MONTH))
        app(true, nav, device = { Device("no-such-folder") }) { _, _, db ->
            db.refuse()
            onNodeWithText("Choose").performClick()
            waitUntil(timeoutMillis = 5_000) { failedLine() }
            nav.toPlace(Place.PLAN); waitForIdle()
            nav.toPlace(Place.THIS_MONTH); waitForIdle()
            assertFalse(failedLine())
        }
    }

    // SPEC:R141 SPEC:R07
    @Test
    fun `a look stored is shown though the store could not be read after it`() {
        lateinit var device: Device
        app(true, Nav(Screen.AtPlace(Place.PLAN)), device = { Device().also { device = it } }) { model, repo, _ ->
            device.unreadable = true
            model.setAccent(Accent.entries.last())
            model.awaitWrites()
            assertEquals(Accent.entries.last(), model.state.value.look.accent)
            assertFalse(model.settingFailed)
            assertEquals(Accent.entries.last(), repo.appState()!!.lookAccent)
        }
    }
}
