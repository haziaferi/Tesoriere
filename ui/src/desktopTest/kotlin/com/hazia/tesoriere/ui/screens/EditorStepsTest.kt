package com.hazia.tesoriere.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.model.Account
import com.hazia.tesoriere.model.AccountType
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.Transaction
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.closeApp
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.goalShort
import com.hazia.tesoriere.ui.state.sourceGone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate

/** What the editors of Plan, Savings and a payment do in the app: save, ask before losing changes, move to the Trash (SPEC R16, R52, R55, R58–R66, R123). */
@OptIn(ExperimentalTestApi::class, ExperimentalTime::class)
class EditorStepsTest {
    private val d = MockupData.profile

    @Volatile private var failing = false

    private fun filled(p: ProfileData) = p.copy(
        categories = d.categories.map { it.copy(profileId = p.profileId) }, payments = d.payments.map { it.copy(profileId = p.profileId) },
        goals = d.goals.map { it.copy(profileId = p.profileId) }, recurringExpenses = d.recurringExpenses.map { it.copy(profileId = p.profileId) },
        savings = p.savings.copy(amount = cents("4,820.00")),
    )

    private fun app(phone: Boolean, at: Place, more: (ProfileData) -> ProfileData = { it }, block: suspend DesktopComposeUiTest.(AppModel, Nav, ProfileRepository) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val run: suspend DesktopComposeUiTest.() -> Unit = {
            val (repo, clock) = freshStore()
            repo.createProfile("Main", "p-1")
            repo.update("p-1") { more(filled(it)) }
            var n = 0
            val model = AppModel(repo, clock, { if (failing) error("disk full") else "x-${++n}" }, TestPlatform("en"), scope)
            val nav = Nav(Screen.AtPlace(at))
            setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) } }
            waitUntil(timeoutMillis = 5_000) { model.state.value.profile != null }
            waitForIdle()
            block(model, nav, repo)
        }
        try { if (phone) phoneTest(run) else pcTest(run) } finally { scope.cancel() }
    }

    private fun ComposeUiTest.shown(text: String) = onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.tap(text: String) { onNodeWithText(text).performClick(); waitForIdle() }
    private fun ComposeUiTest.row(text: String) { onNodeWithText(text).performScrollTo().performClick(); waitForIdle() }
    private fun ComposeUiTest.tag(tag: String) { onNodeWithTag(tag).performClick(); waitForIdle() }
    private fun ComposeUiTest.fill(tag: String, text: String) { onNodeWithTag(tag).performTextReplacement(text); waitForIdle() }
    private fun ComposeUiTest.until(what: () -> Boolean) { waitUntil(timeoutMillis = 5_000, condition = what); waitForIdle() }
    private val AppModel.data get() = state.value.profile!!
    private val plan = Screen.AtPlace(Place.PLAN)

    // SPEC:R16 SPEC:R59
    @Test
    fun `a category opened from Plan is renamed, its plan changed, and its icon and spending kept`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Groceries")
        assertEquals(Screen.CategoryEditor("groceries"), nav.current)
        assertTrue(shown("Spent in December: €212.40"))
        fill("name", "Food")
        fill("plan", "320")
        tap("Save Food")
        until { model.data.categories.any { it.name == "Food" } }
        assertEquals(plan, nav.current)
        assertEquals(cents("320.00"), model.data.categories.first { it.id == "groceries" }.planned)
        assertEquals(d.categories.size, model.data.categories.size)
    }

    // SPEC:R16
    @Test
    fun `Save with nothing changed goes back, and Close asks only when something was changed`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Groceries")
        tag("save")
        until { nav.current == plan }
        row("Groceries")
        fill("plan", "300")
        tag("close")
        assertEquals(plan, nav.current, "300 typed over 300.00 is no change")
        row("Groceries")
        fill("name", "Food")
        tag("close")
        assertTrue(shown("Close without saving?"))
        tap("Keep editing")
        assertEquals(Screen.CategoryEditor("groceries"), nav.current)
        assertTrue(shown("Save Food"), "what was typed is kept")
        // the back gesture asks as Close does, and takes the question away when it is already asked
        nav.systemBack(); waitForIdle()
        assertTrue(shown("Close without saving?"))
        nav.systemBack(); waitForIdle()
        assertTrue(!shown("Close without saving?") && shown("Save Food"))
        tag("close")
        tap("Close and lose the changes")
        assertEquals(plan, nav.current)
        assertEquals("Groceries", model.data.categories.first { it.id == "groceries" }.name)
    }

    // SPEC:R16
    @Test
    fun `on the PC another row and the rail ask too, and go where they were tapped`() = app(false, Place.PLAN) { _, nav, _ ->
        row("Groceries")
        fill("name", "Food")
        row("Transport")
        assertTrue(shown("Close without saving?"))
        assertEquals(Screen.CategoryEditor("groceries"), nav.current)
        tap("Close and lose the changes")
        assertEquals(listOf(plan, Screen.CategoryEditor("transport")), nav.stack.value)
        fill("name", "Trains")
        tap("Ledger")
        assertTrue(shown("Close without saving?"))
        tap("Close and lose the changes")
        assertEquals(Screen.AtPlace(Place.LEDGER), nav.current)
    }

    // SPEC:R16
    @Test
    fun `on the PC a category's month asks before its Close drops the editor's changes`() = app(false, Place.THIS_MONTH) { _, nav, _ ->
        row("Transport")
        tag("edit")
        assertEquals(Screen.CategoryEditor("transport"), nav.current)
        fill("name", "Trains")
        onAllNodes(hasTestTag("close"))[0].performClick()
        waitForIdle()
        assertTrue(shown("Close without saving?"))
        tap("Close and lose the changes")
        assertTrue(nav.stack.value.none { it is Screen.CategoryEditor })
    }

    // SPEC:R123
    @Test
    fun `a category nothing files under goes straight to the Trash, one in use asks for another first`() = app(true, Place.PLAN) { model, nav, repo ->
        row("Gifts")
        tag("trash")
        until { model.data.categories.none { it.id == "gifts" } }
        assertEquals(plan, nav.current)
        row("Transport")
        tag("trash")
        assertEquals(Screen.ReplaceCategory("transport"), nav.current)
        assertTrue(shown("Car insurance, €38.50 a month, goes into the category you pick from now on."))
        onNodeWithTag("trash").assertIsNotEnabled()
        tap("Household")
        assertEquals(Screen.ReplaceCategory("transport"), nav.current, "a tap picks, the button moves")
        tap("Move Transport to the Trash")
        until { model.data.categories.none { it.id == "transport" } }
        assertEquals(plan, nav.current)
        assertEquals("household", model.data.recurringExpenses.first { it.id == "car" }.categoryId)
        assertEquals(setOf("category" to "Gifts", "category" to "Transport"), repo.trash().map { it.kind to it.name }.toSet())
    }

    // SPEC:R52 SPEC:R55
    @Test
    fun `a goal's month is picked, and its saved money changed moves Savings`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Holiday")
        tag("by")
        assertTrue(nav.current is Screen.EditorStep)
        row("June 2027")
        assertEquals(Screen.GoalEditor("holiday"), nav.current)
        fill("saved", "500")
        tap("Save Holiday")
        until { nav.current == plan }
        val g = model.data.goals.first { it.id == "holiday" }
        assertEquals(cents("500.00"), g.saved)
        assertEquals("2027-06", g.targetDate.toString().take(7))
        assertEquals(cents("4,720.00"), model.data.savings.amount)
    }

    // SPEC:R58
    @Test
    fun `a goal moved to the Trash returns its money, or takes it along, or stays`() = app(true, Place.PLAN) { model, nav, repo ->
        row("Holiday")
        tag("trash")
        assertTrue(shown("Move Holiday to the Trash?"))
        tap("Keep Holiday")
        assertEquals(Screen.GoalEditor("holiday"), nav.current)
        tag("trash")
        tap("Move it, return €400.00")
        until { model.data.goals.none { it.id == "holiday" } }
        assertEquals(plan, nav.current)
        assertEquals(cents("5,220.00"), model.data.savings.amount)
        row("New laptop")
        tag("trash")
        tap("Move it with its €210.00")
        until { model.data.goals.isEmpty() }
        assertEquals(cents("5,220.00"), model.data.savings.amount)
        assertEquals(2, repo.trash().count { it.kind == "goal" })
    }

    // SPEC:R58 SPEC:R141
    @Test
    fun `a move to the Trash that is not stored keeps the question and says so, and the next one lands`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Holiday")
        tag("trash")
        failing = true
        tap("Move it, return €400.00")
        until { onAllNodes(hasTestTag("save-failed")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(shown("Move Holiday to the Trash?"))
        assertEquals(cents("4,820.00"), model.data.savings.amount)
        failing = false
        tap("Move it, return €400.00")
        until { model.data.goals.none { it.id == "holiday" } }
        assertEquals(plan, nav.current)
    }

    // SPEC:R60 SPEC:R64 SPEC:R65 SPEC:R66
    @Test
    fun `an expense is added, its edit asks about the month already counted, and its removal offers what was set aside`() = app(true, Place.PLAN) { model, nav, _ ->
        onAllNodes(hasText("Add"))[2].performScrollTo().performClick(); waitForIdle()
        onNodeWithTag("save").assertIsNotEnabled()
        fill("name", "Gym")
        fill("amount", "30")
        tag("every")
        row("Every month, on the same date")
        tag("due")
        tag("day-20")
        tag("category")
        tap("Health")
        assertEquals(Screen.RecurringEditor(null), nav.current)
        tap("Save Gym")
        until { model.data.recurringExpenses.any { it.name == "Gym" } }
        assertEquals(plan, nav.current)
        val gym = model.data.recurringExpenses.first { it.name == "Gym" }
        assertEquals(listOf(Cadence.MONTHLY, LocalDate(2026, 12, 20), "health"), listOf(gym.cadence, gym.dueDate, gym.categoryId))
        val before = model.data.savings.amount!!

        row("Gym")
        fill("amount", "40")
        tap("Save Gym")
        until { shown("Change December too?") }
        assertTrue(shown("Gym takes €10.00 more from Savings, on 20 December."))
        assertEquals(plan, nav.current)
        tap("Take €10.00 from Savings")
        until { model.data.savings.amount == before - cents("10.00") }
        assertTrue(!shown("Change December too?"))

        row("Gym")
        tag("trash")
        assertTrue(shown("€40.00 is set aside for 20 December. Returned to Savings, it counts as −€40.00 in Health for December."))
        tap("Move it, return €40.00")
        until { model.data.recurringExpenses.none { it.name == "Gym" } }
        assertEquals(before + cents("30.00"), model.data.savings.amount)
        assertEquals(plan, nav.current)
    }

    // SPEC:R65
    @Test
    fun `leaving the month as it is moves nothing`() = app(true, Place.PLAN) { model, _, _ ->
        onAllNodes(hasText("Add"))[2].performScrollTo().performClick(); waitForIdle()
        fill("name", "Gym"); fill("amount", "30")
        tag("category"); tap("Health"); tap("Save Gym")
        until { model.data.recurringExpenses.any { it.name == "Gym" } }
        val before = model.data.savings.amount
        row("Gym"); fill("amount", "25"); tap("Save Gym")
        until { shown("Change December too?") }
        assertTrue(shown("takes €5.00 less from Savings"))
        tap("Leave December as it is")
        assertEquals(before, model.data.savings.amount)
        assertEquals(cents("25.00"), model.data.recurringExpenses.first { it.name == "Gym" }.amount)
    }

    // SPEC:R16 SPEC:R21 SPEC:R59
    @Test
    fun `New category from a payment's picker comes back to the payment with it picked`() {
        for (phone in listOf(true, false)) app(phone, Place.THIS_MONTH) { model, nav, _ ->
            tap("Add payment")
            onNodeWithTag("amount").performClick()
            onNodeWithTag("amount").performTextInput("12")
            tag("category")
            tap("New category")
            assertEquals(Screen.CategoryEditor(null), nav.current)
            fill("name", "Books")
            tap("Save Books")
            until { nav.current == Screen.AddPayment }
            tag("save")
            until { model.data.payments.any { it.total == cents("12.00") && it.date == MockupData.today } }
            val books = model.data.categories.first { it.name == "Books" }
            assertTrue(model.data.payments.any { it.parts == listOf(Part(books.id, cents("12.00"))) }, "phone $phone")
        }
    }

    // SPEC:R16 SPEC:R59
    @Test
    fun `New category from an expense's picker comes back to the expense with it picked`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Phone")
        tag("category")
        tap("New category")
        fill("name", "Bills")
        tap("Save Bills")
        until { nav.current == Screen.RecurringEditor("phone") }
        tap("Save Phone")
        until { nav.current == plan || shown("Change December too?") }
        assertEquals(model.data.categories.first { it.name == "Bills" }.id, model.data.recurringExpenses.first { it.id == "phone" }.categoryId)
    }

    // SPEC:R49 SPEC:R52
    @Test
    fun `Change Savings names the correction, stores it, and asks before losing a figure typed`() {
        for (phone in listOf(true, false)) app(phone, Place.THIS_MONTH) { model, nav, _ ->
            tag("change-savings")
            assertTrue(shown("Now €4,820.00"))
            fill("amount", "5000")
            assertTrue(shown("Adds a correction of +€180.00 to the ledger."))
            if (phone) tag("close") else row("Transport")
            assertTrue(shown("Close without saving?"))
            tap("Keep editing")
            tag("set-savings")
            until { model.data.savings.amount == cents("5,000.00") }
            assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        }
    }

    // SPEC:R24
    @Test
    fun `Edit opens a payment filled in, and Save changes that payment and goes back to it`() = app(true, Place.LEDGER) { model, nav, _ ->
        row("Trattoria Da Gino")
        tag("edit")
        assertEquals(Screen.AddPayment, nav.current)
        assertTrue(shown("Edit the payment") && shown("Trattoria Da Gino · 10 December"))
        tag("close")
        assertEquals(Screen.PaymentDetail("gino"), nav.current, "nothing changed, nothing asked")
        tag("edit")
        fill("amount", "45")
        tag("close")
        assertTrue(shown("Close without saving?"))
        tap("Keep editing")
        tag("save")
        until { nav.current == Screen.PaymentDetail("gino") }
        assertEquals(cents("45.00"), model.data.payments.first { it.id == "gino" }.total)
        assertEquals(d.payments.size, model.data.payments.size)
        assertEquals(cents("4,817.00"), model.data.savings.amount)
    }

    private fun ComposeUiTest.last(text: String) {
        val all = onAllNodes(hasText(text))
        all[all.fetchSemanticsNodes().size - 1].performClick()
        waitForIdle()
    }
    private fun ComposeUiTest.has(tag: String) = onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    // SPEC:R16 SPEC:R41
    @Test
    fun `on the PC a second click on Move to the Trash finds no other payment under it`() = app(false, Place.LEDGER) { model, _, _ ->
        tag("trash")
        until { model.data.payments.none { it.id == "coop" } }
        assertTrue(!has("trash"), "nothing takes its place")
        row("Ikea San Giuliano")
        assertTrue(has("trash"))
        assertEquals(d.payments.size - 1, model.data.payments.size)
    }

    private fun sweep(profile: String) = Transaction("sw", profile, LocalDate(2026, 12, 18), Instant.parse("2026-12-01T10:00:00Z"), "Phone", cents("12.00"), "rec:phone", "Phone", categoryId = "household")

    private fun linked(type: AccountType, balance: String) = { p: ProfileData ->
        p.copy(accounts = listOf(Account("acc", p.profileId, "Visa", type = type, balance = cents(balance), linkedRecurringExpenseId = "phone")),
            recurringExpenses = p.recurringExpenses.map { if (it.id == "phone") it.copy(linkedAccountId = "acc") else it })
    }

    // SPEC:R66
    @Test
    fun `an expense that pays a loan or a card names it before both go to the Trash`() {
        app(true, Place.PLAN, linked(AccountType.LOAN, "4,000.00")) { model, nav, _ ->
            row("Phone")
            tag("trash")
            assertTrue(shown("The loan Visa, with €4,000.00 still owed, goes to the Trash with it. The Trash keeps both for 30 days."))
            tap("Keep Phone")
            assertEquals(1, model.data.accounts.size)
            tag("trash")
            last("Move to the Trash")
            until { model.data.recurringExpenses.none { it.id == "phone" } }
            assertTrue(model.data.accounts.isEmpty())
            assertEquals(plan, nav.current)
        }
        app(true, Place.PLAN, linked(AccountType.CREDIT, "0.00")) { _, _, _ ->
            row("Phone")
            tag("trash")
            assertTrue(shown("The card Visa goes to the Trash with it."), "nothing owed, nothing said of it")
        }
        app(true, Place.PLAN, { p -> linked(AccountType.CREDIT, "120.00")(p).let { q -> q.copy(recurringExpenses = q.recurringExpenses.map { it.copy(lastSweptMonth = "2026-12") },
            transactions = listOf(sweep(q.profileId))) } }) { model, _, _ ->
            row("Phone")
            tag("trash")
            assertTrue(shown("€12.00 is set aside for 18 December.") && shown("The Trash keeps the expense for 30 days. The card Visa, with €120.00 still owed, goes to the Trash with it."))
            tap("Move it, return €12.00")
            until { model.data.accounts.isEmpty() }
            assertEquals(cents("4,832.00"), model.data.savings.amount)
        }
    }

    private fun gone(source: PaymentSource) = { p: ProfileData -> p.copy(payments = p.payments.map { if (it.id == "gino") it.copy(source = source) else it }) }

    // SPEC:R54
    @Test
    fun `a payment whose goal was deleted says where its money goes before it is changed or moves to the Trash`() =
        app(true, Place.LEDGER, gone(PaymentSource.Goal("old"))) { model, nav, _ ->
            row("Trattoria Da Gino")
            tag("trash")
            assertTrue(shown("The goal it came from was deleted") && shown("€42.00 goes back to Savings instead."))
            tap("Keep the payment")
            assertEquals(Screen.PaymentDetail("gino"), nav.current)
            tag("edit")
            fill("amount", "50")
            tag("save")
            assertTrue(shown("€8.00 comes out of Savings instead."))
            tap("Change the payment")
            assertEquals(Screen.AddPayment, nav.current)
            fill("amount", "12")
            tag("save")
            assertTrue(shown("€30.00 goes back to Savings instead."))
            last("Save payment, €12.00")
            until { nav.current == Screen.PaymentDetail("gino") }
            assertEquals(cents("4,850.00"), model.data.savings.amount)
            tag("trash")
            assertTrue(shown("€12.00 goes back to Savings instead."))
            last("Move to the Trash")
            until { model.data.payments.none { it.id == "gino" } }
            assertEquals(cents("4,862.00"), model.data.savings.amount)
        }

    // SPEC:R54
    @Test
    fun `a payment whose account was deleted says its balance does not change, and filing it elsewhere asks nothing`() =
        app(true, Place.LEDGER, gone(PaymentSource.Account("old"))) { model, nav, _ ->
            row("Trattoria Da Gino")
            tag("trash")
            assertTrue(shown("The account it was charged to was deleted") && shown("It is no longer in the app, so its balance does not change."))
            tap("Keep the payment")
            tag("edit")
            tag("category")
            row("Gifts")
            tag("save")
            until { nav.current == Screen.PaymentDetail("gino") }
            assertEquals("gifts", model.data.payments.first { it.id == "gino" }.parts.single().categoryId)
        }

    // SPEC:R54
    @Test
    fun `a payment moved from a deleted goal to one that is short says each amount once`() {
        val old = d.payments.first { it.id == "gino" }.copy(source = PaymentSource.Goal("old"))
        val p = d.copy(payments = listOf(old), goals = d.goals.map { if (it.id == "holiday") it.copy(saved = cents("20.00")) else it.copy(saved = 0) })
        fun to(goal: String) = PaymentDraft(old.date, old.total, PaymentSource.Goal(goal), old.payee, old.parts)
        for ((goal, rest) in listOf("holiday" to cents("22.00"), "laptop" to cents("42.00"))) {
            assertEquals(cents("42.00"), sourceGone(p, "gino", to(goal))!!.toSavings)
            assertEquals(rest, goalShort(p, to(goal), "gino")!!.fromSavings)
        }
    }

    /** Taps [node] twice as it was first drawn, the second time once the first one's write has [landed]: the tap that beats the next frame. */
    private suspend fun ComposeUiTest.twice(model: AppModel, node: SemanticsNodeInteraction, landed: () -> Boolean) {
        val tap = node.fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        runOnUiThread { tap() }
        model.awaitWrites()
        assertTrue(landed(), "the first tap is stored")
        runOnUiThread { tap() }
        waitForIdle()
        model.awaitWrites()
        waitForIdle()
    }

    // SPEC:R59 SPEC:R21 SPEC:R65
    @Test
    fun `a second tap before the screen changes stores nothing twice`() {
        app(true, Place.PLAN) { model, nav, _ ->
            onAllNodes(hasText("Add"))[0].performScrollTo().performClick(); waitForIdle()
            fill("name", "Pets")
            twice(model, onNodeWithTag("save")) { model.data.categories.any { it.name == "Pets" } }
            assertEquals(1, model.data.categories.count { it.name == "Pets" })
            assertEquals(plan, nav.current)
        }
        app(true, Place.THIS_MONTH) { model, nav, _ ->
            val before = model.data.payments.size
            tap("Add payment")
            fill("amount", "5")
            tag("category")
            row("Gifts")
            twice(model, onNodeWithTag("save")) { model.data.payments.size == before + 1 }
            assertEquals(before + 1, model.data.payments.size)
            assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        }
        app(true, Place.PLAN) { model, _, _ ->
            onAllNodes(hasText("Add"))[2].performScrollTo().performClick(); waitForIdle()
            fill("name", "Gym"); fill("amount", "30")
            tag("category"); tap("Health"); tap("Save Gym")
            until { model.data.recurringExpenses.any { it.name == "Gym" } }
            row("Gym"); fill("amount", "40"); tap("Save Gym")
            until { shown("Change December too?") }
            val before = model.data.savings.amount!!
            twice(model, onNodeWithText("Take €10.00 from Savings")) { model.data.savings.amount == before - cents("10.00") }
            assertEquals(before - cents("10.00"), model.data.savings.amount)
        }
    }

    // SPEC:R16
    @Test
    fun `a form stored while another screen stood over it is left as it shows again`() = app(true, Place.PLAN) { model, nav, _ ->
        row("Groceries")
        fill("name", "Food")
        nav.go(Screen.Settings); waitForIdle()
        model.editors.category.finish()
        nav.back()
        until { nav.current == plan }
    }

    // SPEC:R16
    @Test
    fun `closing the window asks while a form holds changes, and only then`() = app(false, Place.PLAN) { model, nav, _ ->
        var closed = 0
        fun close() { closeApp(model, nav) { closed++ }; waitForIdle() }
        close()
        assertEquals(1, closed)
        row("Groceries")
        close()
        assertEquals(2, closed, "a form with nothing changed is no reason to ask")
        fill("name", "Food")
        close()
        assertEquals(2, closed)
        tap("Keep editing")
        assertEquals(Screen.CategoryEditor("groceries"), nav.current)
        // a save that was not stored leaves its changes, so it asks too
        failing = true
        model.editors.category.form = model.editors.category.form.copy(planText = "")
        close()
        tap("Close and lose the changes")
        assertEquals(3, closed)
    }

    // SPEC:R16
    @Test
    fun `a question takes the focus from the field typed into, and Tab stays in it`() = app(false, Place.PLAN) { _, _, _ ->
        row("Groceries")
        fill("name", "Food")
        onNodeWithTag("name").performClick()
        onNodeWithTag("name").assertIsFocused()
        onAllNodes(hasTestTag("close")).onLast().performClick(); waitForIdle()
        assertTrue(shown("Close without saving?"))
        onNodeWithTag("name").assertIsNotFocused()
        val reached = mutableSetOf<String>()
        repeat(12) {
            onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            onAllNodes(isFocused()).fetchSemanticsNodes().forEach { n -> n.config.getOrNull(SemanticsProperties.Text)?.let { reached += it.joinToString("") { l -> l.text } } }
            onNodeWithTag("name").assertIsNotFocused()
        }
        assertEquals(setOf("Keep editing", "Close and lose the changes"), reached)
    }

    // SPEC:R16 SPEC:R141
    @Test
    fun `a question whose write failed still holds the focus`() = app(false, Place.PLAN) { _, _, _ ->
        row("Holiday")
        onNodeWithTag("trash").performScrollTo(); tag("trash")
        failing = true
        onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Tab) }; waitForIdle()
        onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Enter) }
        until { has("save-failed") }
        repeat(8) {
            onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            val on = onAllNodes(isFocused()).fetchSemanticsNodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } }
            assertTrue(on.single() in listOf("Move it, return €400.00", "Move it with its €400.00", "Keep Holiday"), "Tab reached $on")
        }
    }

    // SPEC:R16
    @Test
    fun `on the PC a payment being changed stays the one shown`() = app(false, Place.LEDGER) { _, nav, _ ->
        val newest = d.payments.maxBy { it.date }
        onNodeWithTag("edit").performClick(); waitForIdle()
        assertEquals(Screen.AddPayment, nav.current)
        assertEquals(newest.date, d.payments.first { it.id == nav.picked.value }.date)
    }

    // SPEC:R16 SPEC:R23
    @Test
    fun `an amount changed under a split says why Save waits, and under one category it follows`() = app(true, Place.LEDGER) { _, _, _ ->
        row("Trattoria Da Gino")
        tag("edit")
        onNodeWithText("Split across categories").performScrollTo().performClick()
        waitForIdle()
        tag("close")
        fill("amount", "50")
        assertTrue(!has("save-off"), "one part is no split")
        onNodeWithTag("save").assertIsEnabled()
        tag("close")
        tap("Close and lose the changes")
        tag("close")
        row("Ikea San Giuliano")
        tag("edit")
        assertTrue(shown("Pick a category to save."), "one of its parts has none")
        fill("amount", "100")
        assertTrue(shown("The split comes to €90.75, not €100.00. Change its parts to save."))
        onNodeWithTag("save").assertIsNotEnabled()
    }
}
