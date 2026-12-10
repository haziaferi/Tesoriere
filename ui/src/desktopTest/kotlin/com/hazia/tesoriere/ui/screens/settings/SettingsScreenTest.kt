package com.hazia.tesoriere.ui.screens.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.ReceiptLine
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.clickables
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.DeviceState
import com.hazia.tesoriere.ui.state.LookChoices
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlin.reflect.KProperty1
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest {
    private val at = kotlin.time.Instant.parse("2026-12-01T10:00:00Z")

    /** The receipt Profile of the mockups: two Chatelaine categories linked, one receipt recorded with a Pet food line in Groceries. */
    private val d = MockupData.profile.copy(
        receiptSettings = Fixture.receiptSettings("Documents/Chatelaine").copy(categoryLinks = mapOf("ch-pet" to "groceries", "ch-clean" to "household")),
        payments = listOf(
            MockupData.pay("coop", LocalDate(2026, 12, 1), "3.20", "Coop", Part("groceries", cents("3.20"))).copy(
                receiptId = "r-1", loggedAt = at,
                receiptLines = listOf(
                    ReceiptLine("Treats", null, 1, cents("1.20"), "ch-pet", "Pet food", "groceries"),
                    ReceiptLine("Bin bags", null, 1, cents("2.00"), "ch-clean", "Cleaning", "household"),
                ),
            ),
        ),
    )
    private val app = AppState(activeProfileId = Fixture.PROFILE, receiptProfileId = Fixture.PROFILE)
    private val on = SettingsActions({}, {}, {}, {}, {}, {}, {}, PlaceNav.NONE)
    private fun state(lang: Lang = Lang.EN) = settingsState(d, app, LookChoices(), lang, DeviceState(trashItems = 3))

    // SPEC:R16
    @Test
    fun `Settings keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Look and language", "Steel", "Mauve", "As the device", "English, as the device", "Documents/Chatelaine",
                "When the app opens", "2 linked", "3 items", "Off")
            else listOf("Aspetto e lingua", "Acciaio", "Malva", "Come il dispositivo", "Italiano, come il dispositivo", "All’apertura dell’app",
                "2 collegate", "3 elementi", "No")
        }) { phone, lang -> SettingsScreen(state(lang), phone, lang, on) }

    // SPEC:R16 SPEC:R28
    @Test
    fun `the receipt folder is named as the device names it`() {
        val tree = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FChatelaine"
        val s = settingsState(d.copy(receiptSettings = d.receiptSettings!!.copy(folder = tree)), app, LookChoices(), Lang.EN, DeviceState()) {
            if (it == tree) "Documents/Chatelaine" else it
        }
        assertEquals("Documents/Chatelaine", s.folder)
        assertTrue(s.receipts)
    }

    // SPEC:R28 SPEC:R112
    @Test
    fun `a Profile while another holds the receipt folder has no Chatelaine receipts section`() {
        val other = settingsState(d, app.copy(receiptProfileId = "p-other"), LookChoices(), Lang.EN, DeviceState(trashItems = 3))
        assertEquals(false, other.receipts)
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Look and language", "Your data", "3 items") else listOf("Aspetto e lingua", "I tuoi dati", "3 elementi")
        }) { phone, lang -> SettingsScreen(other.copy(deviceLang = lang), phone, lang, on) }
        phoneTest {
            show { SettingsScreen(other, true, Lang.EN, on) }
            for (t in listOf("Chatelaine receipts", "Receipt folder", "Pick up receipts", "Category links")) onNodeWithText(t, substring = true).assertDoesNotExist()
        }
        pcTest {
            show { SettingsScreen(other, false, Lang.EN, on) }
            onNodeWithText("Category links", substring = true).assertDoesNotExist()
        }
    }

    // SPEC:R34
    @Test
    fun `changing a link re-files later receipts only`() {
        val after = Receipts.changeLink(d, "ch-pet", "household")
        val links = settingsState(after, app, LookChoices(), Lang.EN, DeviceState()).links
        assertEquals(LinkLine("ch-pet", "Pet food", "household", "Household"), links.single { it.chatelaineId == "ch-pet" })
        assertEquals(d.payments, after.payments, "the receipt recorded keeps its lines where they were filed")
        assertEquals("Cleaning", links.single { it.chatelaineId == "ch-clean" }.chatelaineName)
        val later = Receipts.open(after, Fixture.receipt("r-2", "Coop", LocalDate(2026, 12, 2), Fixture.line("Treats", "1.20", "ch-pet", "Pet food")))
        assertEquals(listOf<String?>("household"), later.lineCategories, "a later receipt's Pet food line is filed under Household")
    }

    // SPEC:R16
    @Test
    fun `no Back button, the header has no left button`() = phoneTest {
        show { SettingsScreen(state(), true, Lang.EN, on) }
        val header = boundsOf("header")!!
        val inHeader = clickables().filter { (_, r) -> r.top >= header.top && r.bottom <= header.bottom }
        assertTrue(inHeader.isEmpty(), "clickables in the header: $inHeader")
    }

    private fun appOn(block: suspend androidx.compose.ui.test.DesktopComposeUiTest.(AppModel) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore()
                repo.createProfile("Main", "p-1")
                val model = AppModel(repo, clock, { "x" }, TestPlatform("en"), scope)
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, Nav(Screen.Settings)) } }
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                waitForIdle()
                block(model)
            }
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R149
    @Test
    fun `Mauve switches the accent at once and nothing else`() = appOn { model ->
        val before = onRoot().captureToImage().toPixelMap()
        onNodeWithText("Mauve").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.look.accent == Accent.MAUVE }
        waitForIdle()
        val ui = model.state.value
        assertEquals(LookChoices(ThemeChoice.DEVICE, Accent.MAUVE, LanguageChoice.DEVICE), ui.choices)
        assertEquals(false, ui.look.dark)
        // the page around the header is the same colour before and after
        val after = onRoot().captureToImage().toPixelMap()
        assertEquals(before[400, 40], after[400, 40])
    }

    // SPEC:R07
    @Test
    fun `Italian switches every string on screen`() = appOn { model ->
        model.setLanguage(LanguageChoice.IT)
        waitUntil(timeoutMillis = 5_000) { model.state.value.lang == Lang.IT }
        waitForIdle()
        val shown = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }.toSet()
        @Suppress("UNCHECKED_CAST")
        val englishOnly = Strings::class.memberProperties.filter { it.returnType.classifier == String::class }
            .map { it as KProperty1<Strings, String> }.map { it.get(En) to it.get(It) }.filter { (e, i) -> e != i }.map { it.first }.toSet()
        assertTrue((shown intersect englishOnly).isEmpty(), "English still shown: ${shown intersect englishOnly}")
        assertTrue("Impostazioni" in shown && "Aspetto e lingua" in shown, shown.toString())
    }
}
