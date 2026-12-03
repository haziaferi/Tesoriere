package com.hazia.tesoriere.ui.screens.scifin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.model.LanguageChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SciFinImportScreenTest {
    private val on = SciFinActions(close = {}, open = {}, pickAnother = {}, pick = {}, confirm = {}, nav = PlaceNav.NONE)

    private fun flow(name: String, confirmable: Boolean = false) = SciFinFlow().apply {
        open(SciFinImportStateTest.file(name))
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
                "1.250,00 €", "Righe del registro", "Conti", "Una categoria per ogni spesa ricorrente", "Importa 1 Profilo")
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
        val f = SciFinFlow().apply { open(OpenedFile("card.json", SciFinImportStateTest.CARD_FILE.encodeToByteArray())) }
        // each given its category, so the action's spot holds Import alone, as the bare frame's
        val given = SciFinFlow().apply {
            open(OpenedFile("card.json", SciFinImportStateTest.CARD_FILE.encodeToByteArray()))
            asks().forEach { pick(it, "c-home") }
        }
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("A category for each card’s payments",
                "Sci-Fin paid Orbita card off with no category. Its payments go into the category you give it, so what the card paid counts once.", "€40.00")
            else listOf("Una categoria per i pagamenti di ogni carta", "40,00 €")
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
            else listOf("Nuova categoria", "Per Rent", "Nome", "Viene creata nel Profilo “Casa Prova” al suo arrivo, con un piano di 0,00 €.", "Aggiungi")
        }) { phone, lang ->
            val editor = @Composable { SciFinNewCategory(rent, phone, lang, onAdd = {}, onClose = {}) }
            if (phone) editor() else SciFinImportScreen(f, false, lang, on, panel = editor, panelAction = true)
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
        f.tryPassword("violet staircase 4")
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
            val f = SciFinFlow().apply { open(OpenedFile("sci-fin-backup.json", text.encodeToByteArray())); tryPassword("violet staircase 42") }
            show { SciFinImportScreen(f, true, Lang.EN, on) }
            onNodeWithText(title).assertExists()
            assertTrue(onAllNodes(hasText("Nothing was imported", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodes(hasText("none of it was imported", substring = true)).fetchSemanticsNodes().isNotEmpty(), title)
        }
    }

    // SPEC:R19 SPEC:R16
    @Test
    fun `from first run, Import opens the backup, a new category is made in it, and Import 1 Profile opens This month`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore()
                val device = object : Platform by TestPlatform("en") {
                    override suspend fun openFile(kind: FileKind): OpenedFile? =
                        if (kind == FileKind.SCIFIN_BACKUP) SciFinImportStateTest.file("schema-10.json") else null
                }
                var n = 0
                val model = AppModel(repo, clock, { "new-${++n}" }, device, scope)
                val nav = Nav()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
                waitUntil(timeoutMillis = 5_000) { !model.state.value.loading }
                onNodeWithText("Import a Sci-Fin backup").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Import 1 Profile")).fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Import 1 Profile").assertIsNotEnabled()
                // Rent: a new category, typed
                onAllNodes(hasText("Pick or create a category")).fetchSemanticsNodes().size.let { assertTrue(it >= 1) }
                onAllNodes(hasText("Pick or create a category"))[0].performClick()
                waitForIdle()
                onNodeWithText("New category").performClick()
                waitForIdle()
                onNodeWithText("Name").assertExists()
                onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Housing")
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
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                waitForIdle()
                assertEquals(listOf<Screen>(Screen.AtPlace(Place.THIS_MONTH)), nav.stack.value)
                val d = assertNotNull(model.state.value.profile)
                assertEquals("Casa Prova", d.profile.name)
                assertEquals("Housing", d.categories.single { c -> c.id == d.recurringExpenses.single().categoryId }.name)
                assertEquals(1, runBlocking { repo.profiles() }.size)
            }
        } finally {
            scope.cancel()
        }
    }
}
