package com.hazia.tesoriere.ui.screens.firstrun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinRead
import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.Pinned
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.clickableUnder
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.overflowingText
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.settings.LanguagePicker
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.settled
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FirstRunScreenTest {
    private val none = FirstRunActions(startEmpty = {}, import = {}, changeLanguage = {})

    /**
     * First run's own checks (SPEC R16, mockup `first-run`): it has no header, no bar, strip or
     * action spot and no rail, as the mockup; at phone and PC sizes, both themes and both languages
     * no target is under 40 dp and no text is cut, nor at 200 % text on the phone; [texts] show.
     */
    private fun checkBare(texts: (Lang) -> List<String>, expected: (phone: Boolean) -> (Pinned) -> Unit, screen: @Composable (phone: Boolean, lang: Lang) -> Unit) {
        for (phone in listOf(true, false)) for (dark in listOf(false, true)) for (lang in Lang.entries) {
            val run: suspend DesktopComposeUiTest.() -> Unit = {
                show(dark = dark, lang = lang) { screen(phone, lang) }
                val where = "${if (phone) "phone" else "PC"}, ${if (dark) "dark" else "light"}, $lang"
                expected(phone)(pinned())
                assertTrue(clickableUnder().isEmpty(), "under 40 dp, $where: ${clickableUnder()}")
                assertTrue(overflowingText().isEmpty(), "cut text, $where: ${overflowingText()}")
                for (t in texts(lang)) assertTrue(onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "\"$t\" not shown, $where")
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
        for (lang in Lang.entries) phoneTest {
            show(fontScale = 2f, lang = lang) { screen(true, lang) }
            assertTrue(overflowingText().isEmpty(), "cut at 200 percent, $lang: ${overflowingText()}")
            assertTrue(clickableUnder().isEmpty(), "under 40 dp at 200 percent, $lang")
        }
    }

    private val noFrame: (Boolean) -> (Pinned) -> Unit = { _ -> { p -> assertEquals(Pinned(null, null, null, null, null), p, "first run has no header, bar, strip, action spot or rail") } }

    // SPEC:R16 SPEC:R07
    @Test
    fun `first run has no header and no action spot, and keeps its targets and text at every size, theme and language`() =
        checkBare({ lang ->
            if (lang == Lang.EN) listOf("Tesoriere", "Start empty", "Set your Savings and categories by hand.", "Import a Sci-Fin backup",
                "Brings over your ledger, categories, goals and settings.", "Savings, categories and the receipts Chatelaine sends, kept on this device.",
                "Language: English, as the device", "Change")
            else listOf("Inizia da zero", "Importa un backup di Sci-Fin", "Lingua: italiano, come il dispositivo", "Cambia")
        }, noFrame) { phone, lang -> FirstRunScreen(lang, LanguageChoice.DEVICE, none, phone) }

    // SPEC:R16 SPEC:R07
    @Test
    fun `the language picker of first run is a task screen on the phone and a panel beside first run on the PC`() =
        checkBare({ lang ->
            if (lang == Lang.EN) listOf("Language", "The words of the app; what you typed stays as typed", "As the device: English", "English", "Italiano")
            else listOf("Lingua", "Le parole dell’app; ciò che hai scritto resta com’è", "Come il dispositivo: italiano", "English", "Italiano")
        }, { phone ->
            { p ->
                if (phone) { assertNotNull(p.header); assertNotNull(p.strip); assertNotNull(p.dock); assertNull(p.bar) }
                else assertEquals(Pinned(null, null, null, null, null), p, "on the PC first run stays in view, with the panel beside it")
            }
        }) { phone, lang ->
            val picker = @Composable { LanguagePicker(LanguageChoice.DEVICE, lang, phone, onPick = {}, onClose = {}) }
            if (phone) picker() else FirstRunScreen(lang, LanguageChoice.DEVICE, none, phone, panel = picker)
        }

    private fun <T> withScope(block: suspend CoroutineScope.() -> T): T = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try { scope.block() } finally { scope.cancel() }
    }

    /** The whole app on a fresh store, on [device], at the phone's size. */
    private fun firstRun(device: TestPlatform = TestPlatform("en"), block: suspend DesktopComposeUiTest.(AppModel, Nav, com.hazia.tesoriere.data.ProfileRepository) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore()
                var n = 0
                val model = AppModel(repo, clock, { "new-${++n}" }, device, scope)
                val nav = Nav()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
                waitUntil(timeoutMillis = 5_000) { !model.state.value.loading }
                waitForIdle()
                block(model, nav, repo)
            }
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R16 SPEC:R49
    @Test
    fun `Start empty leads to This month with one Profile and Savings unset`() = firstRun { model, nav, repo ->
        onNodeWithText("Start empty").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
        waitForIdle()
        assertEquals(listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)), nav.stack.value)
        val profiles = runBlocking { repo.profiles() }
        assertEquals(1, profiles.size)
        assertEquals("Main", profiles.single().name, "SPEC R16 First run: Start empty names its Profile Main")
        assertNull(model.state.value.profile!!.savings.amount, "Savings unset (SPEC R49)")
        assertTrue(onAllNodes(hasText("This month")).fetchSemanticsNodes().isNotEmpty(), "This month is shown")
    }

    // SPEC:R16
    @Test
    fun `two taps on Start empty make one Profile`() = firstRun { model, _, repo ->
        // the second and third requests come from the model, not the screen: once the first write lands, first
        // run is gone and has no button left to tap (CI saw that race); the choices turning off is the next test's
        onNodeWithText("Start empty").performClick()
        model.startEmpty()
        model.startEmpty()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
        runBlocking { model.awaitWrites() }
        assertEquals(1, runBlocking { repo.profiles() }.size)
    }

    // SPEC:R16
    @Test
    fun `while the first Profile is written first run's choices are off`() = phoneTest {
        show { FirstRunScreen(Lang.EN, LanguageChoice.DEVICE, none, true, enabled = false) }
        onNodeWithText("Start empty").assertIsNotEnabled()
        onNodeWithText("Import a Sci-Fin backup").assertIsNotEnabled()
        onNodeWithText("Change").assertIsNotEnabled()
    }

    // SPEC:R16
    @Test
    fun `Start empty on an Italian device names its Profile Principale`() = firstRun(TestPlatform("it")) { model, _, repo ->
        onNodeWithText("Inizia da zero").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
        assertEquals("Principale", runBlocking { repo.profiles() }.single().name)
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `the language line names the device's language and Change switches it`() = firstRun(TestPlatform("it")) { model, _, _ ->
        onNodeWithText("Lingua: italiano, come il dispositivo").assertExists()
        onNodeWithText("Cambia").performClick()
        waitForIdle()
        onNodeWithText("Come il dispositivo: italiano").assertExists()
        onNodeWithText("English").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.lang == Lang.EN }
        waitForIdle()
        onNodeWithText("Language: English").assertExists()
        assertEquals(LanguageChoice.EN, model.state.value.choices.language)
        // and back to the device's
        onNodeWithText("Change").performClick()
        waitForIdle()
        onNodeWithText("As the device: Italian").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.lang == Lang.IT }
        waitForIdle()
        onNodeWithText("Lingua: italiano, come il dispositivo").assertExists()
    }

    // SPEC:R16 SPEC:R149 SPEC:R07
    @Test
    fun `Italian and Mauve picked on first run are still set after Start empty`() = withScope {
        val (repo, clock) = freshStore()
        val model = AppModel(repo, clock, { "p-new" }, TestPlatform("en"), this)
        model.settled { true }
        model.setLanguage(LanguageChoice.IT)
        model.setAccent(Accent.MAUVE)
        model.settled { it.lang == Lang.IT && it.look.accent == Accent.MAUVE }
        model.startEmpty()
        val ui = model.settled { it.profile != null && it.app?.lookAccent == Accent.MAUVE }
        assertEquals(Lang.IT, ui.lang)
        assertEquals(Accent.MAUVE, ui.look.accent)
        assertEquals(LanguageChoice.IT, repo.appState()?.lookLanguage)
        assertEquals(Accent.MAUVE, repo.appState()?.lookAccent)
        assertEquals("Principale", repo.profiles().single().name, "named in the language in use at that moment")
    }

    // SPEC:R141 SPEC:R16
    @Test
    fun `a first Profile whose look cannot be written is not there either`() = runBlocking {
        val (repo, _) = freshStore()
        assertTrue(runCatching { repo.createProfile("Main", "p-1") { error("disk full") } }.isFailure)
        assertTrue(repo.profiles().isEmpty())
        assertEquals(null, repo.appState())
    }

    // SPEC:R16 SPEC:R149 SPEC:R07 SPEC:R19
    @Test
    fun `Italian and Mauve picked on first run are still set after a Sci-Fin import`() = withScope {
        val (repo, clock) = freshStore()
        var n = 0
        val model = AppModel(repo, clock, { "new-${++n}" }, TestPlatform("en"), this)
        model.settled { true }
        model.setLanguage(LanguageChoice.IT)
        model.setAccent(Accent.MAUVE)
        model.settled { it.lang == Lang.IT && it.look.accent == Accent.MAUVE }
        model.addSciFin(confirmable(read("schema-10.json")))
        val ui = model.settled { it.profile != null && it.app?.lookAccent == Accent.MAUVE }
        assertEquals(Lang.IT, ui.lang)
        assertEquals(LanguageChoice.IT, repo.appState()?.lookLanguage)
        assertEquals(Accent.MAUVE, repo.appState()?.lookAccent)
        assertEquals(listOf("Casa Prova"), repo.profiles().map { it.name })
    }

    private fun read(name: String): SciFinRead.Ok {
        val root = System.getProperty("tesoriere.root") ?: error("tesoriere.root is not set")
        return assertIs<SciFinRead.Ok>(SciFinImport.read(File(root, "shared/src/desktopTest/resources/scifin-backups/$name").readText(), null))
    }

    /** [read] with a new category for each recurring expense and each card that asks one (SPEC R137, R139). */
    private fun confirmable(read: SciFinRead.Ok): SciFinRead.Ok {
        var r = read
        var n = 0
        read.profiles.forEach { p ->
            p.recurringExpenses.forEach { e -> r = SciFinImport.addCategoryForExpense(r, e.id, "Bills", "c-new-${++n}") }
            p.accounts.forEach { a -> r = SciFinImport.addCategoryForCard(r, a.id, "Card", "c-new-${++n}") }
        }
        assertTrue(SciFinImport.canConfirm(r))
        return r
    }
}
