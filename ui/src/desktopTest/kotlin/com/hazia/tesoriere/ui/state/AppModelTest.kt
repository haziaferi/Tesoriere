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
}
