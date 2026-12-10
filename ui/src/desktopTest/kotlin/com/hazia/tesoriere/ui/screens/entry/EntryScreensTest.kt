package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.EntryFlow
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class EntryScreensTest {
    /** The whole app on the PC, on a fresh store with one Profile holding Household and Gifts and the Ikea payment. */
    private fun appOnPc(block: suspend DesktopComposeUiTest.(Nav) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            pcTest {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 12))
                runBlocking {
                    repo.createProfile("Main", "p-1")
                    repo.update("p-1") {
                        it.copy(
                            categories = listOf(Fixture.category("household", "Household", "80.00"), Fixture.category("gifts", "Gifts", "30.00"))
                                .map { c -> c.copy(profileId = "p-1") },
                            payments = listOf(MockupData.pay("ikea", LocalDate(2026, 12, 11), "120.00", "Ikea San Giuliano", Part("household", cents("120.00")))
                                .copy(profileId = "p-1")),
                        )
                    }
                }
                val model = AppModel(repo, clock, { "pay-1" }, TestPlatform("en"), scope)
                val nav = Nav()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
                waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
                block(nav)
            }
        } finally {
            scope.cancel()
        }
    }

    // SPEC:R16 (code review 2026-12-07, H1)
    @Test
    fun `a second field clicked beside an open panel replaces the panel`() {
        appOnPc { nav ->
            onNodeWithText("Add payment").performClick()
            onNodeWithTag("payee").performClick()
            waitForIdle()
            assertEquals(Screen.Pick(Picker.PAYEE), nav.current)
            onNodeWithTag("date").performClick()
            waitForIdle()
            assertEquals(listOf(Screen.AtPlace(Place.THIS_MONTH), Screen.AddPayment, Screen.Pick(Picker.DATE)), nav.stack.value)
            assertNotNull(boundsOf("month-prev"), "the date panel is shown")
            assertNotNull(boundsOf("save"), "the form stays beside it")
            assertNotNull(boundsOf("rail"), "and the frame with it")
        }
        appOnPc { nav ->
            nav.toPlace(Place.LEDGER)
            waitForIdle()
            onNodeWithText("Split").performClick()
            waitForIdle()
            onNodeWithTag("date").performClick()
            waitForIdle()
            onNodeWithTag("part-category-0").performClick()
            waitForIdle()
            assertEquals(listOf(Screen.AtPlace(Place.LEDGER), Screen.Split("ikea"), Screen.Pick(Picker.CATEGORY, 0)), nav.stack.value)
            assertNotNull(boundsOf("save"), "the split editor stays beside the panel")
            assertNotNull(boundsOf("rail"))
        }
    }

    // SPEC:R16 (code review 2026-12-07, H1)
    @Test
    fun `a stack holding two pickers draws the form under the top one`() = pcTest {
        val flow = EntryFlow().apply { start(LocalDate(2026, 12, 2)) }
        val stack = listOf(Screen.AtPlace(Place.THIS_MONTH), Screen.AddPayment, Screen.Pick(Picker.PAYEE), Screen.Pick(Picker.DATE))
        val on = EntryActions(change = {}, pick = { _, _ -> }, split = {}, save = {}, close = {}, nav = PlaceNav.NONE)
        show { EntryScreens(MockupData.profile, stack, flow, LocalDate(2026, 12, 2), Place.THIS_MONTH, false, Lang.EN, on, {}) }
        assertNotNull(boundsOf("month-prev"))
        assertNotNull(boundsOf("save"))
    }
}
