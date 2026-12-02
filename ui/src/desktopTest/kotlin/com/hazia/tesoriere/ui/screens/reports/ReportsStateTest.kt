package com.hazia.tesoriere.ui.screens.reports

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.ui.screens.MockupData
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReportsStateTest {
    private val d = MockupData.profile
    private val today = MockupData.today

    // SPEC:R99 SPEC:R16
    @Test
    fun `spending is sorted by size and leaves out a category with nothing spent`() {
        val r = reportsState(d, "2026-12", today, emptyMap())
        assertEquals(listOf("groceries", "household", "eating", "transport", null, "health"), r.spending.map { it.categoryId })
        assertEquals(listOf(cents("212.40"), cents("96.10"), cents("58.50"), cents("41.00"), cents("20.00"), cents("12.00")), r.spending.map { it.amount })
        assertTrue(r.spending.none { it.categoryId == "gifts" }, "Gifts, 0.00 spent, is left out")
        assertEquals(cents("440.00"), r.spendingTotal)
        assertEquals(52, r.coverageDays)
    }

    // SPEC:R99
    @Test
    fun `a split payment counts in each of its categories`() {
        val split = MockupData.pay("split", LocalDate(2026, 12, 3), "100.00", "Ikea", Part("gifts", cents("60.00")), Part("health", cents("40.00")))
        val r = reportsState(d.copy(payments = d.payments + split), "2026-12", today, emptyMap())
        assertEquals(cents("60.00"), r.spending.single { it.categoryId == "gifts" }.amount)
        assertEquals(cents("52.00"), r.spending.single { it.categoryId == "health" }.amount)
    }

    // SPEC:R101 SPEC:R18
    @Test
    fun `income and expenses read newest first, the month so far first, and only while income is on`() {
        val on = d.copy(settings = d.settings.copy(incomeEnabled = true))
        val r = reportsState(on, "2026-12", today, emptyMap())
        assertEquals(LocalDate(2026, 12, 1), r.incomeExpenses.first().month)
        assertEquals(cents("1,850.00"), r.incomeExpenses.first().income)
        assertEquals(cents("440.00"), r.incomeExpenses.first().expenses)
        assertEquals(6, r.incomeExpenses.size)
        assertTrue(reportsState(d, "2026-12", today, emptyMap()).incomeExpenses.isEmpty(), "income off: no income and expenses (R18)")
    }

    // SPEC:R124
    @Test
    fun `a category in the Trash keeps its spending under its own name`() {
        val r = reportsState(d.copy(categories = d.categories.filter { it.id != "eating" }), "2026-12", today, mapOf("eating" to "Eating out"))
        val eating = r.spending.single { it.categoryId == "eating" }
        assertEquals("Eating out", eating.name)
        assertEquals(cents("58.50"), eating.amount)
    }
}
