package com.hazia.tesoriere.ui.screens.thismonth

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.text.En
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThisMonthStateTest {
    private val d = MockupData.profile
    private val today = MockupData.today

    // SPEC:R16 SPEC:R25 SPEC:R59
    @Test
    fun `Savings 4,820_00 with 610_00 held in 2 goals and the categories' spent against plan for December`() {
        val s = thisMonthState(d, ReceiptsRow.Counted(3, LocalDate(2026, 12, 12), 0), today)
        assertEquals("2026-12", s.month)
        assertEquals(cents("4,820.00"), s.savings)
        assertEquals(cents("610.00"), s.heldInGoals)
        assertEquals(2, s.goalCount)
        assertEquals(52, s.coverageDays)
        assertEquals(42000, s.spentTotal)
        assertEquals(56000, s.plannedTotal)
        assertEquals(listOf("Groceries", "Household", "Eating out", "Transport", "Health", "Gifts"), s.categories.map { it.name })
        assertEquals(listOf(cents("212.40"), cents("96.10"), cents("58.50"), cents("41.00"), cents("12.00"), 0L), s.categories.map { it.spent })
        assertEquals(ReceiptsRow.Counted(3, LocalDate(2026, 12, 12), 0), s.receipts)
        assertEquals("2026-12", s.lastStatementMonth, "the Esselunga bank row was the last imported")
        assertEquals(listOf("coop", "to-holiday", "ikea", "gino"), s.recent.map { it.id })
    }

    // SPEC:R16
    @Test
    fun `with no receipts waiting the line says none`() {
        val s = thisMonthState(d.copy(payments = MockupData.payments.filter { it.bankKeys == null }), ReceiptsRow.Counted(0, null, 0), today)
        assertEquals(ReceiptsRow.Counted(0, null, 0), s.receipts)
        assertNull(s.lastStatementMonth, "no bank row recorded: no line")
        // none waiting reads as the fourth set of mockups words it (`this-month-quiet`), not as a count of 0
        assertEquals("No receipts waiting", En.receiptsWaiting(0))
    }

    // SPEC:R49
    @Test
    fun `Savings unset reads as no figure, not as zero`() {
        val s = thisMonthState(d.copy(savings = d.savings.copy(amount = null)), ReceiptsRow.Counted(0, null, 0), today)
        assertNull(s.savings)
        assertNull(s.coverageDays)
    }
}
