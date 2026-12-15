package com.hazia.tesoriere.ui.screens.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.ReceiptLine
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.DeviceState
import com.hazia.tesoriere.ui.state.LookChoices
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.SettingsStepKind
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The steps Settings' rows open (SPEC R16, R34; mockups `pick-theme`, `pick-language`, `category-links`). */
@OptIn(ExperimentalTestApi::class)
class SettingsStepsTest {
    private val at = kotlin.time.Instant.parse("2026-12-01T10:00:00Z")
    private val d = MockupData.profile.copy(
        receiptSettings = Fixture.receiptSettings("Documents/Chatelaine").copy(categoryLinks = mapOf("ch-pet" to "groceries", "ch-clean" to "household")),
        payments = listOf(
            MockupData.pay("coop", LocalDate(2026, 12, 1), "3.20", "Coop", Part("groceries", cents("1.20")), Part("household", cents("2.00"))).copy(
                receiptId = "r-1", loggedAt = at,
                receiptLines = listOf(
                    ReceiptLine("Treats", null, 1, cents("1.20"), "ch-pet", "Pet food", "groceries"),
                    ReceiptLine("Bin bags", null, 1, cents("2.00"), "ch-clean", "Cleaning", "household"),
                ),
            ),
        ),
    )
    private val off = SettingsActions({}, {}, {}, {}, {}, {}, {}, PlaceNav.NONE)
    private val links = listOf(LinkLine("ch-clean", "Cleaning", "household", "Household"), LinkLine("ch-pet", "Pet food", "groceries", "Groceries"))

    private fun step(texts: (Lang) -> List<String>, picker: @androidx.compose.runtime.Composable (Boolean, Lang) -> Unit) =
        checkScreen(FrameKind(null), texts) { phone, lang ->
            if (phone) picker(true, lang)
            else SettingsScreen(settingsState(d, null, LookChoices(), lang, DeviceState()), false, lang, off, panel = { picker(false, lang) })
        }

    // SPEC:R10 SPEC:R16
    @Test
    fun `the theme picker offers as the device, light and dark, at every size, theme and language`() =
        step({ if (it == Lang.EN) listOf("Light or dark", "As the device", "Light", "Dark") else listOf("Chiaro o scuro", "Come il dispositivo", "Chiaro", "Scuro") }) { phone, _ ->
            ThemePicker(ThemeChoice.DEVICE, phone, {}, {})
        }

    // SPEC:R16 SPEC:R34
    @Test
    fun `the category links name each Chatelaine category, where it files and that recorded receipts stay`() =
        step({ if (it == Lang.EN) listOf("Category links", "A change files the next receipts", "Cleaning", "→ Household ›", "Pet food")
            else listOf("Collegamenti categorie", "Una modifica vale per i prossimi scontrini", "Cleaning") }) { phone, _ ->
            CategoryLinks(links, phone, {}, {})
        }

    private fun app(phone: Boolean, block: suspend DesktopComposeUiTest.(AppModel, Nav) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val run: suspend DesktopComposeUiTest.() -> Unit = {
            val (repo, clock) = freshStore()
            repo.createProfile("Main", "p-1")
            val model = AppModel(repo, clock, { "x" }, TestPlatform("en"), scope)
            val nav = Nav(Screen.Settings)
            setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
            model.updateWithApp { a, p ->
                a.copy(receiptProfileId = "p-1") to p.copy(categories = d.categories, receiptSettings = d.receiptSettings, payments = d.payments)
            }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile?.receiptSettings != null }
            waitForIdle()
            block(model, nav)
        }
        try { if (phone) phoneTest(run) else pcTest(run) } finally { scope.cancel() }
    }

    // SPEC:R10 SPEC:R16
    @Test
    fun `tapping Theme opens its picker, and Dark applies at once, closes and reads on the row`() {
        for (phone in listOf(true, false)) app(phone) { model, nav ->
            onNodeWithText("Theme").performClick()
            waitForIdle()
            if (!phone) assertNotNull(boundsOf("panel"), "a panel beside Settings on the PC")
            onNodeWithText("Dark").performClick()
            waitUntil(timeoutMillis = 5_000) { model.state.value.look.dark }
            waitForIdle()
            assertEquals(Screen.Settings, nav.current)
            onNodeWithText("Dark ›", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `tapping Language opens its picker, and Italiano switches the words and reads on the row`() = app(true) { model, nav ->
        onNodeWithText("Language").performClick()
        onNodeWithText("Italiano").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.choices.language == LanguageChoice.IT }
        waitForIdle()
        assertEquals(Screen.Settings, nav.current)
        onNodeWithText("Italiano ›", useUnmergedTree = true).assertIsDisplayed()
    }

    // SPEC:R34 SPEC:R16
    @Test
    fun `on the phone a link is changed from the links' own screen, which comes back with the new category`() = app(true) { model, nav ->
        onNodeWithText("Category links").performClick()
        onNodeWithText("Pet food").performClick()
        onNodeWithText("Link Pet food").assertIsDisplayed()
        val before = model.state.value.profile!!.payments
        onNodeWithText("Household").performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.receiptSettings!!.categoryLinks["ch-pet"] == "household" }
        waitForIdle()
        assertEquals(Screen.SettingsStep(SettingsStepKind.LINKS), nav.current)
        assertEquals(before, model.state.value.profile!!.payments, "the receipt recorded stays as it was filed")
    }

    // SPEC:R34 SPEC:R16
    @Test
    fun `on the PC a link is changed in a panel, and a row picked beside it replaces the panel`() = app(false) { _, nav ->
        onNode(hasText("Pet food") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithText("Link Pet food").assertIsDisplayed()
        onNodeWithText("Theme").performClick()
        waitForIdle()
        onNodeWithText("Link Pet food").assertDoesNotExist()
        onNodeWithText("Light or dark").assertIsDisplayed()
        onNodeWithTag("close").performClick()
        waitForIdle()
        assertEquals(Screen.Settings, nav.current)
        assertNull(boundsOf("panel"))
    }
}
