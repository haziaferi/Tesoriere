package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.GoalEditing
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.GoalMode
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.plan.recurringNote
import com.hazia.tesoriere.ui.screens.plan.soleExpense
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorsTest {
    private val d = MockupData.profile
    private val today = MockupData.today
    private val holiday = GoalForm.of(d.goals.first { it.id == "holiday" }, today, Lang.EN)
    private val laptop = GoalForm.of(d.goals.first { it.id == "laptop" }, today, Lang.EN)
    private val cleaning = Fixture.recurring("cleaning", "20.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 1), LocalDate(2026, 12, 15), name = "Cleaning", categoryId = "household")
        .copy(dueDate2 = LocalDate(2026, 1, 15))

    private fun recurring(id: String) = RecurringForm.of(d.recurringExpenses.first { it.id == id }, Lang.EN)

    // SPEC:R60
    @Test
    fun `every way to be due is read back from the expense it makes`() {
        CadenceChoice.entries.forEach { c ->
            val e = recurring("rent").copy(stored = null, choice = c).expense(Fixture.PROFILE, today)
            assertEquals(c, CadenceChoice.of(Recurring.derivePlan(e, today)))
        }
    }

    // SPEC:R16
    @Test
    fun `a form is changed only when what it would store is`() {
        val flow = FormFlow(CategoryForm())
        assertFalse(flow.changed, "nothing open")
        flow.open(CategoryForm.of(d.categories.first { it.id == "groceries" }, Lang.EN))
        assertEquals("300.00", flow.form.planText)
        flow.form = flow.form.copy(planText = "300", name = "Groceries ")
        assertFalse(flow.changed, "the same figure and name typed another way")
        flow.form = flow.form.copy(planText = "310")
        assertTrue(flow.changed)
        flow.open(flow.form)
        assertFalse(flow.changed, "opened again")
    }

    // SPEC:R59
    @Test
    fun `a category needs a name and a plan of zero or more, a blank one being zero`() {
        assertFalse(CategoryForm(name = "  ", planText = "10").canSave)
        assertFalse(CategoryForm(name = "Pets", planText = "-10").canSave)
        assertFalse(CategoryForm(name = "Pets", planText = "ten").canSave)
        assertEquals(0L, CategoryForm(name = " Pets ").draft(d)?.planned)
        assertEquals("Pets", CategoryForm(name = " Pets ").draft(d)?.name)
    }

    // SPEC:R55
    @Test
    fun `a goal's date and monthly amount each work out the other, and switching carries the figure`() {
        assertEquals(cents("100.00") to LocalDate(2027, 8, 1), holiday.plan(today))
        assertEquals(cents("60.00") to LocalDate(2027, 12, 1), laptop.plan(today))
        val byAmount = holiday.planBy(GoalMode.AMOUNT, today, Lang.EN)
        assertEquals("100.00", byAmount.monthlyText)
        assertEquals(LocalDate(2027, 8, 1), byAmount.planBy(GoalMode.DATE, today, Lang.EN).end)
        // 800.00 left at 200.00 a month ends in April
        assertEquals(LocalDate(2027, 4, 1), byAmount.copy(monthlyText = "200").planBy(GoalMode.DATE, today, Lang.EN).end)
        assertEquals(cents("133.34"), holiday.monthlyUntil(LocalDate(2027, 6, 1), today))
    }

    // SPEC:R55 SPEC:R56
    @Test
    fun `a goal with no target asks for nothing and needs only a name`() {
        val tally = GoalForm.new(today).copy(name = "Rainy day", targetText = "0")
        assertNull(tally.plan(today))
        assertTrue(tally.canSave)
        assertEquals(true, tally.draft(d, today)?.noTarget)
        assertNull(holiday.copy(savedText = "1200").plan(today), "target reached")
        assertFalse(laptop.copy(monthlyText = "").canSave, "a monthly amount is missing")
        assertFalse(holiday.copy(savedText = "-1").canSave)
    }

    // SPEC:R56
    @Test
    fun `a goal's stored day stays while its month does`() {
        val g = d.goals.first { it.id == "holiday" }.copy(targetDate = LocalDate(2027, 8, 20))
        val data = d.copy(goals = listOf(g))
        val form = GoalForm.of(g, today, Lang.EN)
        val clock = TestClock(today)
        fun saved(f: GoalForm) = GoalEditing.save(data, assertNotNull(f.draft(data, today)), clock) { "x" }.goals.single()
        assertEquals(LocalDate(2027, 8, 20), saved(form.copy(name = "Holidays")).targetDate)
        val moved = assertNotNull(saved(form.copy(end = LocalDate(2027, 10, 1))).targetDate)
        assertEquals(2027 to 10, moved.year to moved.month.ordinal + 1)
    }

    // SPEC:R65
    @Test
    fun `an expense whose schedule was not touched keeps it as stored`() {
        d.recurringExpenses.plus(cleaning).forEach { e -> assertEquals(e, RecurringForm.of(e, Lang.EN).expense(Fixture.PROFILE, today)) }
        val car = recurring("car")
        assertFalse(car.copy(amountText = "").canSave(d))
        assertFalse(car.copy(amountText = "0").canSave(d))
        assertFalse(car.copy(categoryId = null).canSave(d))
        assertTrue(car.canSave(d))
    }

    // SPEC:R60 SPEC:R61 SPEC:R65
    @Test
    fun `two days a month take dates that fall on those days`() {
        val form = RecurringForm.of(cleaning, Lang.EN)
        assertEquals(1 to 15, form.days)
        val e = form.copy(days = 31 to 10).expense(Fixture.PROFILE, LocalDate(2027, 2, 12))
        assertEquals(setOf(31, 10), setOf(e.firstDueDate.day, e.dueDate2?.day))
        assertFalse(form.copy(days = 15 to 15).canSave(d))
        // the second day moved while the first is next due: the first keeps its chain
        val next = cleaning.copy(dueDate = LocalDate(2027, 1, 1))
        val moved = RecurringForm.of(next, Lang.EN).copy(days = 1 to 20).expense(Fixture.PROFILE, LocalDate(2026, 12, 28))
        assertEquals(next.firstDueDate to next.dueDate, moved.firstDueDate to moved.dueDate)
        assertEquals(20, moved.dueDate2?.day)
    }

    // SPEC:R16 SPEC:R60 SPEC:R62
    @Test
    fun `the note under an expense says what saving would set`() {
        fun note(f: RecurringForm) = recurringNote(f, d, today, En, Lang.EN)
        assertEquals("Sets aside €38.50 a month in Transport until it is due.", note(recurring("car")))
        assertEquals("€40.00 a month. Next due 15 December, then 1 January.", note(RecurringForm.of(cleaning, Lang.EN)))
        val new = RecurringForm("new", "Swimming", "8.00", CadenceChoice.WEEK, LocalDate(2026, 12, 15), categoryId = "health")
        assertEquals("Next due 15 December, then 22 December.", note(new))
        // one 1st left before 3 January: all of it at once
        assertEquals("Sets aside €462.00 a month in Transport until it is due.", note(recurring("car").copy(due = LocalDate(2027, 1, 3))))
        assertNull(note(recurring("car").copy(amountText = "")))
    }

    // SPEC:R123
    @Test
    fun `a category's only expense is named, and more than one or an uneven one is not`() {
        assertEquals("Car insurance" to cents("38.50"), soleExpense(d, "transport", today))
        assertNull(soleExpense(d, "household", today), "Rent and Phone")
        val weekly = Fixture.recurring("w", "8.00", Cadence.WEEKLY, LocalDate(2026, 12, 1), LocalDate(2026, 12, 15), categoryId = "health")
        assertNull(soleExpense(d.copy(recurringExpenses = listOf(weekly)), "health", today))
    }
}
