package com.hazia.tesoriere.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.GoalMode
import com.hazia.tesoriere.payments.BankKeys
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.ledger.PaymentActions
import com.hazia.tesoriere.ui.screens.ledger.PaymentDetail
import com.hazia.tesoriere.ui.screens.ledger.bankRowOf
import com.hazia.tesoriere.ui.screens.plan.CadencePicker
import com.hazia.tesoriere.ui.screens.plan.CategoryEditor
import com.hazia.tesoriere.ui.screens.plan.DueDayPicker
import com.hazia.tesoriere.ui.screens.plan.EditorActions
import com.hazia.tesoriere.ui.screens.plan.GoalEditor
import com.hazia.tesoriere.ui.screens.plan.GoalMonthPicker
import com.hazia.tesoriere.ui.screens.plan.PlanActions
import com.hazia.tesoriere.ui.screens.plan.PlanScreen
import com.hazia.tesoriere.ui.screens.plan.RecurringEditor
import com.hazia.tesoriere.ui.screens.plan.ReplaceCategory
import com.hazia.tesoriere.ui.screens.plan.planState
import com.hazia.tesoriere.ui.screens.thismonth.ReceiptsRow
import com.hazia.tesoriere.ui.screens.thismonth.SetSavings
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthActions
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthScreen
import com.hazia.tesoriere.ui.screens.thismonth.thisMonthState
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.CadenceChoice
import com.hazia.tesoriere.ui.state.CategoryForm
import com.hazia.tesoriere.ui.state.GoalForm
import com.hazia.tesoriere.ui.state.RecurringForm
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** Every editor, picker and dialog of the second set held to R16's frame checks, beside Plan on the PC. */
@OptIn(ExperimentalTestApi::class)
class EditorScreensTest {
    private val d = MockupData.profile
    private val today = MockupData.today
    private val on = EditorActions({}, {}, {})
    private val rent = d.recurringExpenses.first { it.id == "rent" }
    private val planOn = PlanActions({}, {}, {}, {}, {}, {}, PlaceNav.NONE)

    private fun beside(en: List<String>, it: List<String>, editor: @Composable (Boolean, Lang) -> Unit) =
        checkScreen(FrameKind(null), { l -> if (l == Lang.EN) en else it }) { phone, lang ->
            if (phone) editor(true, lang) else PlanScreen(planState(d, today), today, false, lang, planOn, panel = { editor(false, lang) })
        }

    // SPEC:R16 SPEC:R59
    @Test
    fun `the category editor, changed and new`() {
        beside(listOf("Spent in December: €212.40", "Plan per month", "Save Groceries", "Move to the Trash"), listOf("Salva Groceries", "Sposta nel Cestino")) { phone, lang ->
            CategoryEditor(CategoryForm.of(d.categories.first(), lang), cents("212.40"), today, phone, lang, {}, on.copy(failed = true))
        }
        beside(listOf("New category", "Save"), listOf("Nuova categoria", "Salva")) { phone, lang ->
            CategoryEditor(CategoryForm(), 0, today, phone, lang, {}, on.copy(trash = null))
        }
    }

    // SPEC:R16 SPEC:R55
    @Test
    fun `the goal editor, by a date, by an amount and new, and its months`() {
        beside(listOf("Plan it by", "A monthly amount", "August 2027", "€100.00 a month"), listOf("agosto 2027")) { phone, lang ->
            GoalEditor(GoalForm.of(d.goals[0], today, lang), today, phone, lang, {}, {}, on)
        }
        beside(listOf("Each month"), emptyList()) { phone, lang ->
            GoalEditor(GoalForm.of(d.goals[1], today, lang).also { assertEquals(GoalMode.AMOUNT, it.mode) }, today, phone, lang, {}, {}, on)
        }
        beside(listOf(En.noTargetNote, En.savedComesOutOfSavings), listOf(It.noTargetNote, It.savedComesOutOfSavings)) { phone, lang ->
            GoalEditor(GoalForm.new(today), today, phone, lang, {}, {}, on.copy(trash = null))
        }
        beside(listOf("January 2027"), listOf("gennaio 2027")) { phone, lang -> GoalMonthPicker(GoalForm.of(d.goals[0], today, lang), today, phone, lang, {}, {}) }
    }

    // SPEC:R16 SPEC:R60
    @Test
    fun `the recurring editor, monthly and twice a month, with its pickers`() {
        beside(listOf("Recurring expense", "Next due", "Save Rent"), listOf("Salva Rent")) { phone, lang ->
            RecurringEditor(RecurringForm.of(rent, lang), d, today, phone, lang, {}, {}, on)
        }
        beside(listOf("First day", "Second day", "Day 15"), emptyList()) { phone, lang ->
            RecurringEditor(RecurringForm.of(rent, lang).copy(choice = CadenceChoice.TWO_DAYS), d, today, phone, lang, {}, {}, on)
        }
        beside(listOf("Every 2 weeks", "How often Rent is due"), emptyList()) { phone, lang -> CadencePicker(RecurringForm.of(rent, lang), phone, {}, {}) }
        for (first in listOf(true, false)) beside(listOf(En.shortMonthNote), listOf(It.shortMonthNote)) { phone, lang ->
            DueDayPicker(RecurringForm.of(rent, lang), first, phone, {}, {})
        }
    }

    // SPEC:R16 SPEC:R123
    @Test
    fun `the category that takes another's place, for one expense and for many`() {
        beside(listOf("For Car insurance, before Transport goes to the Trash"), emptyList()) { phone, lang ->
            ReplaceCategory(d, "transport", "household", today, phone, lang, {}, on)
        }
        beside(listOf("Everything that files under Household"), emptyList()) { phone, lang -> ReplaceCategory(d, "household", null, today, phone, lang, {}, on) }
    }

    // SPEC:R16 SPEC:R58 SPEC:R66
    @Test
    fun `a dialog of three choices keeps the frame under it`() =
        checkScreen(FrameKind(Place.PLAN), { l -> if (l == Lang.EN) listOf("Move Holiday to the Trash?", "Keep Holiday") else listOf(It.moveAndReturn("€400,00")) }) { phone, lang ->
            val s = if (lang == Lang.EN) En else It
            val m = if (lang == Lang.EN) "€400.00" else "€400,00"
            Box {
                PlanScreen(planState(d, today), today, phone, lang, planOn)
                ConfirmDialog(s.moveToTrashAsk("Holiday"), s.goalTrashBody(m), s.moveAndReturn(m), s.keepItem("Holiday"), {}, {}, middle = s.moveWithIts(m) to {}, failed = true)
            }
        }

    // SPEC:R16 SPEC:R52
    @Test
    fun `Change Savings keeps the frame and names the correction`() =
        checkScreen(FrameKind(null), { l -> if (l == Lang.EN) listOf("Now €4,820.00", "+€180.00") else listOf("Ora €4.820,00", "+€180,00") }) { phone, lang ->
            val step = @Composable { SetSavings("5000", {}, phone, lang, {}, {}, now = cents("4,820.00")) }
            if (phone) step() else ThisMonthScreen(thisMonthState(d, ReceiptsRow.NoFolder, today), false, lang, ThisMonthActions({}, {}, {}, {}, {}, PlaceNav.NONE), step, true)
        }

    // SPEC:R16 SPEC:R26
    @Test
    fun `a payment's detail says which bank row it has`() {
        val esse = d.payments.first { it.id == "esse" }.copy(bankKeys = BankKeys(null, "syn:2026-12-10|-3820|ESSELUNGA MILANO"))
        assertEquals(LocalDate(2026, 12, 10) to "ESSELUNGA MILANO", bankRowOf(esse))
        assertNull(bankRowOf(esse.copy(bankKeys = BankKeys("f-1", "odd"))))
        val shown = listOf(esse to "ESSELUNGA MILANO, 10 Dec", d.payments.first { it.id == "coop" } to "not matched yet", d.payments.first { it.id == "gino" } to "none, entered by hand")
        for ((p, row) in shown) phoneTest {
            show { PaymentDetail(d, p, today, Lang.EN, PaymentActions({}, {}), {}) }
            onNodeWithText(row).assertExists()
            onNodeWithTag("edit").assertExists()
            assertEquals(p.id == "gino", onAllNodes(hasText("Date")).fetchSemanticsNodes().isNotEmpty(), p.id)
        }
    }

    // SPEC:R16 SPEC:R141 (mockup set-savings-save-failed)
    @Test
    fun `a failed save is said right above the button, however far the form is scrolled`() {
        for (phone in listOf(true, false)) (if (phone) ::phoneTest else ::pcTest) {
            show { Box { RecurringEditor(RecurringForm.of(rent, Lang.EN), d, today, phone, Lang.EN, {}, {}, on.copy(failed = true)) } }
            onNodeWithTag("trash").performScrollTo()
            val gap = boundsOf("save")!!.top - boundsOf("save-failed")!!.bottom
            assertTrue(gap in 0.dp..40.dp, "phone $phone: $gap")
        }
    }

    // SPEC:R16
    @Test
    fun `on a small phone at twice the text size a question of three choices still has room to be read`() {
        for (lang in Lang.entries) runDesktopComposeUiTest(360, 640) {
            val s = if (lang == Lang.EN) En else It
            show(fontScale = 2f, lang = lang) {
                ConfirmDialog(s.moveToTrashAsk("Holiday"), s.goalTrashBody("€400.00"), s.moveAndReturn("€400.00"), s.keepItem("Holiday"), {}, {}, middle = s.moveWithIts("€400.00") to {})
            }
            waitForIdle()
            val body = onNodeWithText(s.goalTrashBody("€400.00")).fetchSemanticsNode().boundsInRoot
            assertTrue(body.height >= 100f, "$lang ${body.height}")
            onNodeWithText(s.keepItem("Holiday")).performScrollTo().assertIsDisplayed()
        }
    }

    // SPEC:R16
    @Test
    fun `a screen reader gets each field's name with what it holds, and the choice in force`() = phoneTest {
        var picking by mutableStateOf(false)
        show {
            if (picking) ReplaceCategory(d, "transport", "household", today, true, Lang.EN, {}, on)
            else RecurringEditor(RecurringForm.of(rent, Lang.EN), d, today, true, Lang.EN, {}, {}, on)
        }
        onNodeWithTag("name").assertContentDescriptionEquals("Name, Rent")
        onNodeWithTag("category").assertContentDescriptionEquals("Category, " + d.categories.first { it.id == rent.categoryId }.name)
        picking = true
        waitForIdle()
        onNode(hasText("Household") and hasClickAction()).assertIsSelected()
    }

    // SPEC:R123 (mockup trash-category-only)
    @Test
    fun `the only category in use says another is needed first`() {
        val only = d.copy(categories = d.categories.filter { it.id == "household" })
        beside(listOf(En.onlyCategory("Household")), listOf(It.onlyCategory("Household"))) { phone, lang -> ReplaceCategory(only, "household", null, today, phone, lang, {}, on) }
    }
}
