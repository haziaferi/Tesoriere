package com.hazia.tesoriere.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.plan.PlanActions
import com.hazia.tesoriere.ui.screens.plan.NewMonthDialog
import com.hazia.tesoriere.ui.screens.plan.PlanScreen
import com.hazia.tesoriere.ui.screens.plan.newMonthState
import com.hazia.tesoriere.ui.screens.plan.planState
import com.hazia.tesoriere.ui.screens.reports.MonthPicker
import com.hazia.tesoriere.ui.screens.reports.ReportsActions
import com.hazia.tesoriere.ui.screens.reports.ReportsScreen
import com.hazia.tesoriere.ui.screens.reports.monthChoices
import com.hazia.tesoriere.ui.screens.reports.reportsState
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The reports' month picker and New Month's confirmation (SPEC R16, R70; mockups `pick-month`, `new-month`). */
@OptIn(ExperimentalTestApi::class)
class MonthStepsTest {
    private val d = MockupData.profile

    // SPEC:R16 SPEC:R99
    @Test
    fun `the months go from this one back to the first payment's, each with what its report totals`() {
        val months = monthChoices(d, MockupData.today, emptySet())
        assertEquals(listOf("2026-12", "2026-11", "2026-10", "2026-09"), months.map { it.ym })
        assertEquals(listOf(cents("440.00"), cents("2,811.67"), cents("2,811.67"), cents("2,811.66")), months.map { it.spent })
        assertEquals(months.map { it.spent }, months.map { reportsState(d, it.ym, MockupData.today, emptyMap()).spendingTotal })
        assertEquals(listOf("2026-12"), monthChoices(d.copy(payments = emptyList()), MockupData.today, emptySet()).map { it.ym })
    }

    // SPEC:R16
    @Test
    fun `the month picker keeps the frame, a panel beside Reports on the PC`() {
        val months = monthChoices(d, MockupData.today, emptySet())
        val texts = { l: Lang ->
            if (l == Lang.EN) listOf("Month", "For the reports", "December 2026, so far", "€440.00 spent", "September 2026")
            else listOf("Mese", "Per i resoconti", "dicembre 2026, finora", "€440,00 spesi")
        }
        checkScreen(FrameKind(null), texts) { phone, lang ->
            if (phone) MonthPicker(months, "2026-12", "2026-12", true, lang, {}, {})
            else ReportsScreen(reportsState(d, "2026-12", MockupData.today, emptyMap()), MockupData.today, false, lang, ReportsActions({}, PlaceNav.NONE),
                panel = { MonthPicker(months, "2026-12", "2026-12", false, lang, {}, {}) })
        }
    }

    // SPEC:R16 SPEC:R70
    @Test
    fun `New Month's dialog names the month left, the new one and what falls due on its 1st`() {
        val s = newMonthState(d, "2027-01")
        assertEquals(listOf("Rent" to cents("650.00")), s.due)
        checkScreen(FrameKind(Place.PLAN), { l ->
            if (l == Lang.EN) listOf("Start January?", "December stays as it is. January starts with every category at €0.00 spent and the same plans; Rent, €650.00, is due on 1 January.", "Not yet")
            else listOf("Iniziare gennaio?", "Gennaio inizia con ogni categoria a €0,00 spesi", "scade il 1° gennaio.", "Non ancora")
        }) { phone, lang ->
            PlanScreen(planState(d, MockupData.today).copy(nextMonth = "2027-01"), MockupData.today, phone, lang, PlanActions({}, {}, {}, {}, {}, {}, PlaceNav.NONE))
            NewMonthDialog(s, lang, {}, {})
        }
        // the builder's forms for none and for several
        assertEquals("December stays as it is. January starts with every category at €0.00 spent and the same plans.", En.newMonthBody("December", "January", "€0.00", emptyList()))
        assertEquals("December stays as it is. January starts with every category at €0.00 spent and the same plans; Rent, €650.00, and Phone, €12.00, are due on 1 January.",
            En.newMonthBody("December", "January", "€0.00", listOf("Rent, €650.00", "Phone, €12.00")))
    }

    private fun app(phone: Boolean, at: Place, block: suspend DesktopComposeUiTest.(AppModel, Nav) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val run: suspend DesktopComposeUiTest.() -> Unit = {
            val (repo, clock) = freshStore()
            repo.createProfile("Main", "p-1")
            val model = AppModel(repo, clock, { "x" }, TestPlatform("en"), scope)
            val nav = Nav(Screen.AtPlace(at))
            setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
            model.update { p ->
                // one month behind, as after the app stayed open across the 1st (SPEC R70)
                p.copy(categories = d.categories, payments = d.payments, settings = p.settings.copy(lastMonthProcessed = "2026-11"),
                    recurringExpenses = listOf(Fixture.recurring("rent", "650.00", Cadence.MONTHLY, LocalDate(2026, 1, 1), LocalDate(2026, 12, 1), name = "Rent", categoryId = "household")))
            }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile?.settings?.lastMonthProcessed == "2026-11" }
            waitForIdle()
            block(model, nav)
        }
        try { if (phone) phoneTest(run) else pcTest(run) } finally { scope.cancel() }
    }

    // SPEC:R70 SPEC:R16
    @Test
    fun `Start December asks first and Not yet changes nothing`() = app(true, Place.PLAN) { model, nav ->
        val before = model.state.value.profile
        onNodeWithText("Start December").performClick()
        onNodeWithText("Start December?").assertIsDisplayed()
        onNodeWithText("Not yet").performClick()
        waitForIdle()
        onNodeWithText("Start December?").assertDoesNotExist()
        model.awaitWrites()
        assertEquals(before, model.state.value.profile)
        assertEquals(Screen.AtPlace(Place.PLAN), nav.current)

        onNodeWithText("Start December").performClick()
        waitForIdle()
        onAllNodes(hasText("Start December")).onLast().performClick()
        waitUntil(timeoutMillis = 5_000) { model.state.value.profile!!.settings.lastMonthProcessed == "2026-12" }
        waitForIdle()
        onNodeWithText("Start December?").assertDoesNotExist()
    }

    // SPEC:R16 SPEC:R99
    @Test
    fun `Change month opens the months, and the one picked is the one the reports show`() {
        for (phone in listOf(true, false)) app(phone, Place.REPORTS) { _, nav ->
            onNodeWithText("Change month").performClick()
            waitForIdle()
            if (!phone) assertNotNull(boundsOf("panel"))
            onNodeWithText("October 2026").performClick()
            waitForIdle()
            assertEquals(Screen.AtPlace(Place.REPORTS), nav.current)
            onNodeWithText("Spending in October", substring = true).assertExists()
        }
    }
}
