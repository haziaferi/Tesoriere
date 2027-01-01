package com.hazia.tesoriere.ui.screens.scifin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import com.hazia.tesoriere.ui.PHONE_W
import com.hazia.tesoriere.ui.checkCutLine
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Cadence
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.Pinned
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.clickableUnder
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.overflowingText
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunActions
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunScreen
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Platform
import com.hazia.tesoriere.ui.state.SciFinFlow
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SciFinImportScreenTest {
    private val on = SciFinActions(close = {}, open = {}, pickAnother = {}, pick = {}, confirm = {}, nav = PlaceNav.NONE)

    private fun flowOf(file: OpenedFile) = SciFinFlow().apply { runBlocking { open(file) } }

    private fun flow(name: String, confirmable: Boolean = false) = flowOf(SciFinImportStateTest.file(name)).apply {
        if (confirmable) {
            asks().filter { !it.card }.forEach { pick(it, "c-groc") }
            asks().filter { it.card }.forEach { create(it, "Card payments", "c-card") }
        }
    }

    // SPEC:R16 SPEC:R19 SPEC:R134
    @Test
    fun `the review keeps the frame's pinned elements, its targets and its text at every size, theme and language`() {
        val f = flow("schema-10.json", confirmable = true)
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Import a Sci-Fin backup", "Schema 10 · exported 22 March", "Profile “Casa Prova”, arrives as a new Profile",
                "€1,250.00", "Goals", "Ledger rows", "Accounts", "A category for each recurring expense",
                "Sci-Fin kept none. Each one’s payments go into the category you give it from now on.", "Rent", "€950.00", "Groceries", "Import 1 Profile")
            else listOf("Importa un backup di Sci-Fin", "Schema 10 · esportato il 22 marzo", "Profilo “Casa Prova”, arriva come nuovo Profilo",
                "€1.250,00", "Righe del registro", "Conti", "Una categoria per ogni spesa ricorrente", "Importa 1 Profilo")
        }) { phone, lang -> SciFinImportScreen(f, phone, lang, on) }
    }

    // SPEC:R137 SPEC:R12
    @Test
    fun `Confirm stays off on screen, naming what waits, until each recurring expense has a category`() {
        val f = flow("schema-10.json")
        f.asks().filter { it.card }.forEach { f.create(it, "Card payments", "c-card") }
        for (phone in listOf(true, false)) {
            val run: suspend DesktopComposeUiTest.() -> Unit = {
                show { SciFinImportScreen(f, phone, Lang.EN, on) }
                onNodeWithText("Import 1 Profile").assertIsNotEnabled()
                onNodeWithText("Rent needs a category before this can be imported.").assertExists()
                onNodeWithText("Pick or create a category").assertExists()
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
        f.pick(f.asks().single { !it.card }, "c-fun")
        phoneTest {
            show { SciFinImportScreen(f, true, Lang.EN, on) }
            onNodeWithText("Import 1 Profile").assertIsEnabled()
            assertTrue(onAllNodes(hasText("needs a category", substring = true)).fetchSemanticsNodes().isEmpty())
        }
    }

    // SPEC:R139 SPEC:R16
    @Test
    fun `a card whose payments need a category has its own section, and the note names it with the expense`() {
        val f = flowOf(OpenedFile("card.json", SciFinImportStateTest.CARD_FILE.encodeToByteArray()))
        // each given its category, so the action's spot holds Import alone, as the bare frame's
        val given = flowOf(OpenedFile("card.json", SciFinImportStateTest.CARD_FILE.encodeToByteArray())).apply {
            asks().forEach { pick(it, "c-home") }
        }
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("A category for each card’s payments",
                "Sci-Fin paid Orbita card off with no category. Its payments go into the category you give it, so what the card paid counts once.", "€40.00")
            else listOf("Una categoria per i pagamenti di ogni carta", "€40,00")
        }) { phone, lang -> SciFinImportScreen(given, phone, lang, on) }
        pcTest {
            show { SciFinImportScreen(f, false, Lang.EN, on) }
            onNodeWithText("Orbita card payment and Orbita card need a category before this can be imported.").assertExists()
            onNodeWithText("Import 1 Profile").assertIsNotEnabled()
        }
    }

    // SPEC:R16 SPEC:R137
    @Test
    fun `the category picker and New category are task screens on the phone and panels beside the review on the PC`() {
        val f = flow("schema-10.json")
        val rent = f.asks().single { !it.card }
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Category", "For Rent, €950.00 a month", "in Profile “Casa Prova”", "New category", "Groceries", "Fun")
            else listOf("Categoria", "nel Profilo “Casa Prova”", "Nuova categoria", "Groceries")
        }) { phone, lang ->
            val picker = @Composable { SciFinCategoryPicker(f, rent, phone, lang, onPick = {}, onNew = {}, onClose = {}) }
            if (phone) picker() else SciFinImportScreen(f, false, lang, on, panel = picker)
        }
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("New category", "For Rent", "Name", "It is created in Profile “Casa Prova” as it arrives, with a plan of €0.00.", "Add")
            else listOf("Nuova categoria", "Per Rent", "Nome", "Viene creata nel Profilo “Casa Prova” al suo arrivo, con un piano di €0,00.", "Aggiungi")
        }) { phone, lang ->
            val editor = @Composable { SciFinNewCategory(rent, phone, lang, onAdd = {}, onClose = {}) }
            if (phone) editor() else SciFinImportScreen(f, false, lang, on, panel = editor, panelAction = true)
        }
    }

    // SPEC:R16 SPEC:R137
    @Test
    fun `a long expense name in the category picker's line is cut in the middle with an ellipsis, so the header keeps its height`() {
        val f = flow("schema-10.json")
        // a yearly expense of the file's Profile, its name longer than the phone's header line holds; made up
        val name = "Assicurazione auto e moto, polizza annuale con furto e incendio"
        val ask = f.asks().single { !it.card }.copy(name = name, figure = 46200, cadence = Cadence.YEARLY, profileName = "Main")
        // the bare frame's header at 100 %, on phone and PC, in both languages and themes; at 200 % nothing overflows and the header may grow
        checkScreen(FrameKind(null)) { phone, lang ->
            val picker = @Composable { SciFinCategoryPicker(f, ask, phone, lang, onPick = {}, onNew = {}, onClose = {}) }
            if (phone) picker() else SciFinImportScreen(f, false, lang, on, panel = picker)
        }
        for (lang in Lang.entries) {
            val end = if (lang == Lang.EN) ", €462.00 a year · in Profile “Main”" else ", €462,00 all’anno · nel Profilo “Main”"
            val full = (if (lang == Lang.EN) "For " else "Per ") + name + end
            val start = if (lang == Lang.EN) "For Assic" else "Per Assic"
            phoneTest {
                show(lang = lang) { SciFinCategoryPicker(f, ask, true, lang, onPick = {}, onNew = {}, onClose = {}) }
                val h = pinned().header!!
                assertEquals(117.dp, h.bottom - h.top, "header height, $lang")
                // the line ends at the 16 dp margin, as the content's text does
                checkCutLine(full, start, "dio$end", (PHONE_W - 16).dp, "phone, $lang")
                assertTrue(onAllNodes(hasContentDescription(full)).fetchSemanticsNodes().isNotEmpty(), "$lang: the whole line read by its semantics")
            }
            // at 200 % the name is still cut, to as few lines as its shortest cut takes: a name never grows the header
            phoneTest {
                show(fontScale = 2f, lang = lang) { SciFinCategoryPicker(f, ask, true, lang, onPick = {}, onNew = {}, onClose = {}) }
                checkCutLine(full, start.take(5), "o$end", (PHONE_W - 16).dp, "phone at 200 percent, $lang", lines = 2)
            }
        }
    }

    /**
     * The password and a refusal (SPEC R16 Sci-Fin import): a task screen on the phone, held to the
     * bare frame; on the PC a dialog over first run, with no frame. No target under 40 dp, no text
     * cut, at any theme and language, nor at 200 % on the phone; [texts] show.
     */
    private fun checkStep(f: SciFinFlow, texts: (Lang) -> List<String>) {
        var ref: Pinned? = null
        phoneTest { show { PhoneFrame("x", null, null, emptyList(), null, {}, null, null) {} }; ref = pinned() }
        val firstRun = @Composable { lang: Lang -> FirstRunScreen(lang, LanguageChoice.DEVICE, FirstRunActions({}, {}, {}), false) }
        for (phone in listOf(true, false)) for (dark in listOf(false, true)) for (lang in Lang.entries) {
            val run: suspend DesktopComposeUiTest.() -> Unit = {
                show(dark = dark, lang = lang) { SciFinImportScreen(f, phone, lang, on, behind = { firstRun(lang) }) }
                val where = "${if (phone) "phone" else "PC"}, ${if (dark) "dark" else "light"}, $lang"
                if (phone) assertEquals(ref, pinned(), "pinned elements, $where")
                else assertEquals(Pinned(null, null, null, null, null), pinned(), "a dialog over first run, $where")
                assertTrue(clickableUnder().isEmpty(), "under 40 dp, $where: ${clickableUnder()}")
                assertTrue(overflowingText().isEmpty(), "cut text, $where: ${overflowingText()}")
                for (t in texts(lang)) assertTrue(onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "\"$t\" not shown, $where")
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
        for (lang in Lang.entries) phoneTest {
            show(fontScale = 2f, lang = lang) { SciFinImportScreen(f, true, lang, on) }
            assertTrue(overflowingText().isEmpty(), "cut at 200 percent, $lang: ${overflowingText()}")
        }
    }

    // SPEC:R16 SPEC:R133
    @Test
    fun `the password asks on a task screen, or a dialog over first run on the PC, and says so after a wrong one`() {
        val f = flow("schema-10-encrypted.json")
        checkStep(f) { lang ->
            if (lang == Lang.EN) listOf("Import a Sci-Fin backup", "schema-10-encrypted.json", "Password of the backup", "Open the backup")
            else listOf("Password del backup", "Apri il backup")
        }
        pcTest {
            show { SciFinImportScreen(f, false, Lang.EN, on) }
            for (t in listOf("The backup", "Exported", "22 March 2026", "Encrypted", "yes, with a password",
                "Each Sci-Fin Profile in it arrives as a new Profile here; nothing is merged into this one.")) onNodeWithText(t).assertExists()
            assertTrue(onAllNodes(hasText("That password does not open", substring = true)).fetchSemanticsNodes().isEmpty(), "no wrong-password line before a wrong try")
        }
        runBlocking { f.tryPassword("violet staircase 4") }
        checkStep(f) { lang ->
            if (lang == Lang.EN) listOf("That password does not open this file. Nothing was imported. Try again.")
            else listOf("Questa password non apre il file. Non è stato importato nulla. Riprova.")
        }
    }

    // SPEC:R16 SPEC:R134
    @Test
    fun `each refusal has its own words, Nothing was imported, and Pick another file`() {
        val cases = listOf(
            "schema-11.json" to listOf("This backup is from a newer Sci-Fin", "Its schema is 11; Tesoriere reads Sci-Fin backups up to schema 10. Nothing was imported."),
            "other-app.json" to listOf("This backup is from another app", "It was not made by Sci-Fin. Nothing was imported."),
        )
        for ((name, texts) in cases) checkStep(flow(name)) { lang -> if (lang == Lang.EN) texts + "Pick another file" else listOf("Scegli un altro file") }
        val others = mapOf(
            "not a backup" to "This is not a Sci-Fin backup",
            "{\"app\": \"sci-fin\", \"schemaVersion\": 10}" to "This backup is damaged",
            SciFinImportStateTest.text("schema-10-encrypted.json").replace("\"encrypted\": 1", "\"encrypted\": 2") to "This backup is locked in a newer way",
        )
        for ((text, title) in others) phoneTest {
            val f = flowOf(OpenedFile("sci-fin-backup.json", text.encodeToByteArray())).apply { runBlocking { tryPassword("violet staircase 42") } }
            show { SciFinImportScreen(f, true, Lang.EN, on) }
            onNodeWithText(title).assertExists()
            assertTrue(onAllNodes(hasText("Nothing was imported", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodes(hasText("none of it was imported", substring = true)).fetchSemanticsNodes().isNotEmpty(), title)
        }
    }

    // SPEC:R16 SPEC:R137
    @Test
    fun `the review as it opens, Import off and three names waiting, keeps its frame with the note above Import at every size`() {
        val f = flowOf(OpenedFile("three.json", SciFinImportStateTest.THREE_FILE.encodeToByteArray()))
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Orbita card payment, Phone and Orbita card need a category before this can be imported.", "Import 1 Profile")
            else listOf("Orbita card payment, Phone e Orbita card hanno bisogno di una categoria prima di importare.", "Importa 1 Profilo")
        }) { phone, lang -> SciFinImportScreen(f, phone, lang, on) }
    }

    // SPEC:R49 SPEC:R16
    @Test
    fun `a Sci-Fin Profile with Savings unset reads Not set yet`() {
        val f = flowOf(OpenedFile("unset.json", SciFinImportStateTest.CARD_FILE.replace("\"savings\":100000,", "").encodeToByteArray()))
        phoneTest {
            show { SciFinImportScreen(f, true, Lang.EN, on) }
            onNodeWithText("Not set yet").assertExists()
        }
    }

    /**
     * The whole app on a fresh store (with Main when [withProfile]) whose file picker gives [picked],
     * at the phone's size, or the PC's; [generation] composes it anew, as an Activity recreated.
     */
    private fun appOn(
        picked: suspend () -> OpenedFile?, withProfile: Boolean = false, phone: Boolean = true,
        block: suspend DesktopComposeUiTest.(AppModel, Nav, com.hazia.tesoriere.data.ProfileRepository, androidx.compose.runtime.MutableState<Int>) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val run: suspend DesktopComposeUiTest.() -> Unit = {
                val (repo, clock) = freshStore()
                if (withProfile) runBlocking { repo.createProfile("Main", "p-1") }
                val device = object : Platform by TestPlatform("en") {
                    override suspend fun openFile(kind: FileKind): OpenedFile? = if (kind == FileKind.SCIFIN_BACKUP) picked() else null
                }
                var n = 0
                val model = AppModel(repo, clock, { "new-${++n}" }, device, scope)
                val nav = Nav()
                val generation = androidx.compose.runtime.mutableStateOf(0)
                setContent {
                    androidx.compose.runtime.key(generation.value) {
                        CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) }
                    }
                }
                waitUntil(timeoutMillis = 5_000) { !model.state.value.loading }
                waitForIdle()
                block(model, nav, repo, generation)
            }
            if (phone) phoneTest(run) else pcTest(run)
        } finally {
            scope.cancel()
        }
    }

    private fun DesktopComposeUiTest.waitForText(t: String) =
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    // SPEC:R19 SPEC:R16
    @Test
    fun `from first run, Import opens the backup, a new category is made in it, and Import 1 Profile opens This month`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }) { model, nav, repo, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Import 1 Profile")
            onNodeWithText("Import 1 Profile").assertIsNotEnabled()
            // Rent: a new category, typed
            onAllNodes(hasText("Pick or create a category"))[0].performClick()
            waitForIdle()
            onNodeWithText("New category").performClick()
            waitForIdle()
            onNodeWithText("Name").assertExists()
            onNodeWithTag("category-name").performTextInput("Housing")
            waitForIdle()
            onNodeWithText("Add Housing").performClick()
            waitForIdle()
            // any card still asking takes Groceries, the file's own
            while (onAllNodes(hasText("Pick or create a category")).fetchSemanticsNodes().isNotEmpty()) {
                onAllNodes(hasText("Pick or create a category"))[0].performClick()
                waitForIdle()
                onNodeWithText("Groceries").performClick()
                waitForIdle()
            }
            onNodeWithText("Housing").assertExists()
            onNodeWithText("Import 1 Profile").assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null && nav.stack.value == listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)) }
            waitForIdle()
            val d = assertNotNull(model.state.value.profile)
            assertEquals("Casa Prova", d.profile.name)
            assertEquals("Housing", d.categories.single { c -> c.id == d.recurringExpenses.single().categoryId }.name)
            assertEquals(1, runBlocking { repo.profiles() }.size)
            assertFalse(model.sciFin.started, "the file and its read are let go after Import (L9)")
        }

    // SPEC:R19 SPEC:R133
    @Test
    fun `an encrypted backup opened from first run, a wrong password and Close write nothing`() =
        appOn({ SciFinImportStateTest.file("schema-10-encrypted.json") }) { model, nav, repo, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Password of the backup")
            onNodeWithTag("open").assertIsNotEnabled()
            onNodeWithTag("password").performTextInput("violet staircase 4")
            onNodeWithTag("open").performClick()
            waitForText("That password does not open this file")
            onNodeWithTag("close").performClick()
            waitForIdle()
            assertEquals(listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)), nav.stack.value)
            onNodeWithText("Start empty").assertExists()
            model.awaitWrites()
            assertTrue(runBlocking { repo.profiles() }.isEmpty(), "nothing written")
            assertFalse(model.sciFin.started, "Close lets the file go (L9)")
        }

    // SPEC:R133
    @Test
    fun `Enter on the password opens the backup`() =
        appOn({ SciFinImportStateTest.file("schema-10-encrypted.json") }) { _, _, _, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Password of the backup")
            onNodeWithTag("password").performTextInput("violet staircase 42")
            onNodeWithTag("password").performImeAction()
            waitForText("Profile “Casa Prova”, arrives as a new Profile")
        }

    // SPEC:R19
    @Test
    fun `a schema-11 file opened from first run is refused, and Close writes nothing`() =
        appOn({ SciFinImportStateTest.file("schema-11.json") }) { model, nav, repo, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("This backup is from a newer Sci-Fin")
            onNodeWithTag("close").performClick()
            waitForIdle()
            assertEquals(listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)), nav.stack.value)
            model.awaitWrites()
            assertTrue(runBlocking { repo.profiles() }.isEmpty(), "nothing written")
        }

    // SPEC:R16
    @Test
    fun `an open review outlives the screen composed anew, as when Android recreates the activity`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }) { model, nav, _, generation ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Import 1 Profile")
            onAllNodes(hasText("Pick or create a category"))[0].performClick()
            waitForIdle()
            onNodeWithText("Groceries").performClick()
            waitForIdle()
            generation.value++
            waitForIdle()
            assertEquals(Screen.SciFinImport, nav.current)
            onNodeWithText("Import 1 Profile").assertExists()
            assertTrue(model.sciFin.asks().any { it.categoryId == "c-groc" }, "the category given is kept")
        }

    // SPEC:R16
    @Test
    fun `the import with no file open goes back to first run`() = appOn({ null }) { _, nav, _, _ ->
        nav.go(Screen.SciFinImport)
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        waitForIdle()
        onNodeWithText("Start empty").assertExists()
    }

    // SPEC:R16 SPEC:R19
    @Test
    fun `while Import is written the review's Import is off`() {
        val f = flow("schema-10.json", confirmable = true)
        for (phone in listOf(true, false)) {
            val run: suspend DesktopComposeUiTest.() -> Unit = {
                show { SciFinImportScreen(f, phone, Lang.EN, on, writing = true) }
                onNodeWithText("Import 1 Profile").assertIsNotEnabled()
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
    }

    // SPEC:R19 SPEC:R16
    @Test
    fun `Settings' Import a Sci-Fin backup adds the file's Profiles beside Main and returns to Settings`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }, withProfile = true) { model, nav, repo, _ ->
            nav.go(Screen.Settings)
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").performScrollTo().performClick()
            waitForText("Import 1 Profile")
            assertEquals(Screen.SciFinImport, nav.current)
            while (onAllNodes(hasText("Pick or create a category")).fetchSemanticsNodes().isNotEmpty()) {
                onAllNodes(hasText("Pick or create a category"))[0].performClick()
                waitForIdle()
                onNodeWithText("Groceries").performClick()
                waitForIdle()
            }
            onNodeWithText("Import 1 Profile").assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 5_000) { nav.current == Screen.Settings }
            model.awaitWrites()
            assertEquals(listOf("Casa Prova", "Main"), runBlocking { repo.profiles() }.map { it.name }.sorted())
            assertEquals("Main", model.state.value.profile?.profile?.name, "Main stays open")
        }

    // SPEC:R16 SPEC:R19
    @Test
    fun `on the PC the password from Settings is a dialog over Settings`() =
        appOn({ SciFinImportStateTest.file("schema-10-encrypted.json") }, withProfile = true, phone = false) { _, nav, _, _ ->
            nav.go(Screen.Settings)
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").performScrollTo().performClick()
            waitForText("Password of the backup")
            onNodeWithText("Look and language").assertExists()
        }

    // SPEC:R16 SPEC:R19
    @Test
    fun `while a file is read, first run's Start empty, Import and Change are off`() {
        val gate = kotlinx.coroutines.CompletableDeferred<OpenedFile?>()
        appOn({ gate.await() }) { model, _, repo, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitUntil(timeoutMillis = 5_000) { model.reading.value }
            waitForIdle()
            onNodeWithText("Start empty").assertIsNotEnabled()
            onNodeWithText("Import a Sci-Fin backup").assertIsNotEnabled()
            onNodeWithText("Change").assertIsNotEnabled()
            // a second read, or Start empty, asked for by any way meanwhile, does nothing
            model.openSciFin { error("no second read") }
            model.startEmpty()
            model.awaitWrites()
            assertTrue(runBlocking { repo.profiles() }.isEmpty())
            gate.complete(null)
            waitUntil(timeoutMillis = 5_000) { !model.reading.value }
            waitForIdle()
            onNodeWithText("Start empty").assertIsEnabled()
        }
    }

    // SPEC:R16 SPEC:R19
    @Test
    fun `while a file is read from Settings, its row is off`() {
        val gate = kotlinx.coroutines.CompletableDeferred<OpenedFile?>()
        appOn({ gate.await() }, withProfile = true) { model, nav, _, _ ->
            nav.go(Screen.Settings)
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { model.reading.value }
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").assertIsNotEnabled()
            gate.complete(null)
            waitUntil(timeoutMillis = 5_000) { !model.reading.value }
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").assertIsEnabled()
        }
    }

    // SPEC:R16
    @Test
    fun `the back gesture out of the import lets the file go`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }) { model, nav, _, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Import 1 Profile")
            assertTrue(nav.back())
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
            onNodeWithText("Start empty").assertExists()
        }

    // SPEC:R16 (the stack is then the one drawn last, so nothing drawn says the import was ever open)
    @Test
    fun `the back gesture before the import is drawn once lets the file go too`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }) { model, nav, _, _ ->
            waitForIdle()
            val from = nav.current
            model.openSciFin { nav.go(Screen.SciFinImport) }
            // no frame is drawn while this thread waits
            runBlocking { withTimeout(5_000) { model.reading.first { !it } } }
            assertEquals(Screen.SciFinImport, nav.current)
            assertTrue(model.sciFin.started)
            assertTrue(nav.systemBack())
            assertEquals(from, nav.current)
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
        }

    // SPEC:R16
    @Test
    fun `a place chosen from the review's rail lets the file go`() =
        appOn({ SciFinImportStateTest.file("schema-10.json") }, withProfile = true, phone = false) { model, nav, _, _ ->
            nav.go(Screen.Settings)
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").performScrollTo().performClick()
            waitForText("Import 1 Profile")
            onNodeWithTag("place-LEDGER").performClick()
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
            assertEquals(listOf<Screen>(Screen.AtPlace(Place.LEDGER)), nav.stack.value)
        }

    // SPEC:R16
    @Test
    fun `back during a second file's read lets that file go once it is read`() {
        val gate = kotlinx.coroutines.CompletableDeferred<OpenedFile?>()
        var picks = 0
        appOn({ if (++picks == 1) SciFinImportStateTest.file("schema-11.json") else gate.await() }) { model, nav, _, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Pick another file")
            onNodeWithTag("pick-another").performClick()
            waitUntil(timeoutMillis = 5_000) { model.reading.value }
            assertTrue(nav.back())
            waitForIdle()
            gate.complete(SciFinImportStateTest.file("schema-10.json"))
            waitUntil(timeoutMillis = 10_000) { !model.reading.value }
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
            assertEquals(listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)), nav.stack.value)
        }
    }

    // SPEC:R16 (the file left and the one read next are never drawn apart)
    @Test
    fun `a second file read before the way back is drawn is let go too`() {
        val gate = kotlinx.coroutines.CompletableDeferred<OpenedFile?>()
        var picks = 0
        appOn({ if (++picks == 1) SciFinImportStateTest.file("schema-11.json") else gate.await() }) { model, nav, _, _ ->
            onNodeWithText("Import a Sci-Fin backup").performClick()
            waitForText("Pick another file")
            model.openSciFin {}
            waitForIdle()
            assertTrue(nav.back())
            // what waits on the stack runs, with the clock not moved on to a frame
            mainClock.scheduler.runCurrent()
            assertFalse(model.sciFin.started, "the file left is let go before the next one is read")
            gate.complete(SciFinImportStateTest.file("schema-10.json"))
            // no frame is drawn while this thread waits
            runBlocking { withTimeout(5_000) { model.reading.first { !it } } }
            assertTrue(model.sciFin.started)
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
        }
    }

    // SPEC:R16
    @Test
    fun `a place picked on the PC while a file is read from Settings stays shown, and the file is let go`() {
        val gate = kotlinx.coroutines.CompletableDeferred<OpenedFile?>()
        appOn({ gate.await() }, withProfile = true, phone = false) { model, nav, _, _ ->
            nav.go(Screen.Settings)
            waitForIdle()
            onNodeWithText("Import a Sci-Fin backup").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { model.reading.value }
            onNodeWithTag("place-LEDGER").performClick()
            waitForIdle()
            gate.complete(SciFinImportStateTest.file("schema-10.json"))
            waitUntil(timeoutMillis = 10_000) { !model.reading.value }
            waitForIdle()
            assertEquals(listOf<Screen>(Screen.AtPlace(Place.LEDGER)), nav.stack.value, "the import is not pushed over the place picked")
            waitUntil(timeoutMillis = 5_000) { !model.sciFin.started }
        }
    }

    // SPEC:R16
    @Test
    fun `on the PC with no Profile the review's rail holds the monogram only, its size unchanged`() {
        val f = flow("schema-10.json")
        var ref: Pinned? = null
        pcTest { show { com.hazia.tesoriere.ui.frame.PcFrame("x", null, {}, null, {}, {}) {} }; ref = pinned() }
        pcTest {
            show { SciFinImportScreen(f, false, Lang.EN, on, railPlaces = false) }
            assertEquals(ref, pinned(), "the pinned elements, the rail's width included, hold")
            for (tag in listOf("place-THIS_MONTH", "place-LEDGER", "place-PLAN", "place-REPORTS", "place-settings")) {
                assertTrue(onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isEmpty(), "$tag is hidden")
            }
        }
    }
}
