package com.hazia.tesoriere.ui.screens.plan

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.engine.Categories
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanStateTest {
    private val d = MockupData.profile
    private val today = MockupData.today

    // SPEC:R55
    @Test
    fun `Holiday 400_00 of 1,200_00 reads 100_00 a month until August`() {
        val holiday = planState(d, today).goals.first { it.name == "Holiday" }
        assertEquals(cents("400.00"), holiday.saved)
        assertEquals(cents("1,200.00"), holiday.target)
        assertEquals(cents("100.00"), holiday.monthly)
        assertEquals(LocalDate(2027, 8, 1), holiday.endMonth)
        assertEquals("€100.00 a month, until August", goalLine(holiday, today, En, Lang.EN))
        assertEquals("€100,00 al mese, fino ad agosto", goalLine(holiday, today, It, Lang.IT))
    }

    // SPEC:R55
    @Test
    fun `an end month a year or more away carries its year`() {
        val laptop = planState(d, today).goals.first { it.name == "New laptop" }
        // 690.00 left at 60.00 a month: 12 months, so December 2027
        assertEquals(LocalDate(2027, 12, 1), laptop.endMonth)
        assertEquals("€60.00 a month, until December 2027", goalLine(laptop, today, En, Lang.EN))
    }

    // SPEC:R55 SPEC:R56
    @Test
    fun `a goal that has reached its target shows no monthly line`() {
        val full = d.goals.map { it.copy(saved = it.target!!) }
        val goals = planState(d.copy(goals = full), today).goals
        assertTrue(goals.all { goalLine(it, today, En, Lang.EN) == null }, goals.toString())
    }

    // SPEC:R62
    @Test
    fun `a yearly 462_00 insurance reads 38_50 a month`() {
        val car = Fixture.recurring("car", "462.00", Cadence.YEARLY, LocalDate(2026, 3, 3), LocalDate(2027, 3, 3), name = "Car insurance")
        val line = planState(d.copy(recurringExpenses = listOf(car)), today).recurring.single()
        assertEquals(cents("38.50"), line.monthlyShare)
        assertEquals("due 3 March · yearly, €38.50 a month", recurringLine(line, today, En, Lang.EN))
        assertEquals("scade il 3 marzo · annuale, €38,50 al mese", recurringLine(line, today, It, Lang.IT))
        val rent = planState(d, today).recurring.first { it.name == "Rent" }
        assertEquals("due 1 January · monthly", recurringLine(rent, today, En, Lang.EN))
        assertEquals(MoneyText.format(cents("650.00"), Lang.EN), MoneyText.format(rent.amount, Lang.EN))
    }

    // SPEC:R70
    @Test
    fun `Start January processes December and starts January's spent at 0`() {
        val december = d.copy(recurringExpenses = emptyList())
        val clock = TestClock(LocalDate(2027, 1, 2))
        assertNull(planState(december, today).nextMonth, "December is processed")
        val p = planState(december, clock.today)
        assertEquals("2027-01", p.nextMonth)
        var n = 0
        val after = startMonth(december, clock) { "m-${++n}" }
        assertEquals("2027-01", after.settings.lastMonthProcessed)
        assertNull(planState(after, clock.today).nextMonth)
        assertTrue(Categories.month(after, "2027-01").all { it.spent == 0L })
        assertEquals(Categories.month(december, "2026-12"), Categories.month(after, "2026-12"), "December's spent is left as it was")
    }
}
