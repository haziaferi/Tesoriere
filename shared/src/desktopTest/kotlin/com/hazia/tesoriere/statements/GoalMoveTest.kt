package com.hazia.tesoriere.statements

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Ids
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Spent
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A ticked outflow moved into a Goal, as cash drawn to spend later from it (SPEC R107, R54, R50); figures are R107's own. */
class GoalMoveTest {
    private val clock = TestClock(LocalDate(2026, 3, 31))
    private val cash = BankRow(LocalDate(2026, 3, 9), -cents("100.00"), "PRELIEVO BANCOMAT", null)

    private fun world(): ProfileData = profile(categories = listOf(category("home", "Household"), category("food", "Food"), category("cash-c", "Cash")))
        .let { it.copy(goals = listOf(Fixture.goal("cash", "Cash", saved = "0.00"))) }

    // SPEC:R107 SPEC:R54
    @Test
    fun `PRELIEVO BANCOMAT -100_00 moved into the Cash goal leaves it at 100_00 and Savings 100_00 lower, in no spent, and arrives DUPLICATE next`() {
        val d = world()
        val before = d.savingsAmount
        val row = StatementImport.review(d, listOf(cash), clock.today()).single().copy(intoGoalId = "cash")
        assertTrue(StatementImport.canConfirm(d, listOf(row)))
        val sum = StatementImport.confirmSummary(d, listOf(row))
        assertEquals(ConfirmSummary(1, cents("100.00"), 0, movedIntoGoals = cents("100.00")), sum)
        val after = StatementImport.confirm(d, listOf(row), clock, Ids()::next)
        assertEquals(cents("100.00"), after.goals.single().saved)
        assertEquals(before - cents("100.00"), after.savingsAmount)
        // in no spent of any category
        for (c in after.categories) assertEquals(0L, Spent.of(after, c.id, "2026-03"), c.name)
        assertTrue(after.payments.isEmpty(), "a move into a Goal is no payment")
        assertEquals(RowStatus.DUPLICATE, StatementImport.review(after, listOf(cash), clock.today()).single().status)
    }

    // SPEC:R107
    @Test
    fun `a move into a Goal deleted before Confirm keeps Confirm off, and money in can never be moved`() {
        val d = world()
        val row = StatementImport.review(d, listOf(cash), clock.today()).single().copy(intoGoalId = "gone")
        assertFalse(StatementImport.canConfirm(d, listOf(row)))
        val inflow = StatementImport.review(d, listOf(cash.copy(amount = cents("100.00"))), clock.today()).single().copy(intoGoalId = "cash")
        assertFalse(StatementImport.canConfirm(d, listOf(inflow)))
    }
}
