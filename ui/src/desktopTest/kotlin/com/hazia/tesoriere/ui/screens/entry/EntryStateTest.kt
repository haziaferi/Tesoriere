package com.hazia.tesoriere.ui.screens.entry

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.state.EntryDraft
import com.hazia.tesoriere.ui.state.GoalShort
import com.hazia.tesoriere.ui.state.amount
import com.hazia.tesoriere.ui.state.entryOf
import com.hazia.tesoriere.ui.state.goalShort
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.It
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntryStateTest {
    private val d = MockupData.profile
    private val today = LocalDate(2026, 12, 2)
    private fun entry(amount: String, category: String? = "health", source: PaymentSource = PaymentSource.Savings, parts: List<Part> = emptyList()) =
        EntryDraft(amount, "Farmacia Centrale", today, category, source, parts)

    // SPEC:R20
    @Test
    fun `23,40 and 23_40 both give 2340 cents and letters give none`() {
        assertEquals(2340L, entry("23,40").amount())
        assertEquals(2340L, entry("23.40").amount())
        // the last separator is the decimal point, the other groups thousands (PR D review, M5)
        assertEquals(123456L, entry("1.234,56").amount())
        assertNull(entry("23,4x").amount())
        assertNull(entry("abc").amount())
        assertNull(entry("abc").toPaymentDraft())
    }

    // SPEC:R16
    // SPEC:R16 SPEC:R07
    @Test
    fun `a field being typed shows 1234_50 without grouping, in English 1234_50 and in Italian 1234,50, and reads back the same`() {
        assertEquals("1234.50", com.hazia.tesoriere.ui.state.typedAmount(123450, Lang.EN))
        assertEquals("1234,50", com.hazia.tesoriere.ui.state.typedAmount(123450, Lang.IT))
        assertEquals("-0,05", com.hazia.tesoriere.ui.state.typedAmount(-5, Lang.IT))
        for (lang in Lang.entries) assertEquals(123450L, entry(com.hazia.tesoriere.ui.state.typedAmount(123450, lang)).amount())
    }

    @Test
    fun `Save names the amount, Save payment, €23_40`() {
        assertEquals("Save payment, €23.40", saveLabel(En, entry("23,40"), Lang.EN))
        assertEquals("Salva pagamento, €23,40", saveLabel(It, entry("23.40"), Lang.IT))
    }

    // SPEC:R16 SPEC:R23
    @Test
    fun `a 120_00 payment with Household 70_00 and Gifts 30_00 shows 20_00 left to file and Save stays off`() {
        val e = entry("120.00", null, parts = listOf(Part("household", cents("70.00")), Part("gifts", cents("30.00"))))
        assertEquals(cents("20.00"), splitRemainder(e.amount()!!, e.parts))
        assertFalse(e.canSave(d, null), "Save stays off while 20.00 is left to file")
        val filed = e.copy(parts = e.parts + Part("gifts", cents("20.00")))
        assertEquals(0L, splitRemainder(filed.amount()!!, filed.parts))
        assertTrue(filed.canSave(d, null))
    }

    // SPEC:R16 SPEC:R25
    @Test
    fun `Health this month with this payment reads 35_40 of 40_00`() {
        val f = spentWithThisPayment(d, entry("23,40"), null)!!
        assertEquals(CategorySpent("health", "Health", cents("35.40"), cents("40.00")), f)
        // editing the 12.00 Farmacia payment to 23.40 counts the payment once
        val farm = d.payments.single { it.id == "farm" }
        assertEquals(cents("23.40"), spentWithThisPayment(d, entryOf(farm, Lang.EN).copy(amountText = "23.40"), "farm")!!.spent)
    }

    // SPEC:R12 SPEC:R54
    @Test
    fun `a Goal source above what the Goal holds shows R54's notice and Save stays on`() {
        val e = entry("450.00", source = PaymentSource.Goal("holiday"))
        assertTrue(e.canSave(d, null), "Save stays on: Savings pays the rest")
        val short = goalShort(d, e.toPaymentDraft()!!, null)!!
        assertEquals(GoalShort("Holiday", cents("400.00"), cents("50.00")), short)
        assertEquals("Holiday holds €400.00", En.goalHolds(short.goal, "€400.00"))
        assertNull(goalShort(d, entry("300.00", source = PaymentSource.Goal("holiday")).toPaymentDraft()!!, null), "a Goal holding enough asks nothing")
        // what the save then records: the Goal at 0.00 and 50.00 out of Savings (SPEC R54)
        val after = Payments.record(d, e.toPaymentDraft()!!, com.hazia.tesoriere.TestClock(today), "p-new")
        assertEquals(0L, after.goals.single { it.id == "holiday" }.saved)
        assertEquals(d.savings.amount!! - cents("50.00"), after.savings.amount)
    }

    // SPEC:R16
    @Test
    fun `payees used before match what is typed, latest first, with their category`() {
        val used = payeesUsed(d, "farm")
        assertEquals(listOf(PayeeUse("Farmacia Centrale", "health", LocalDate(2026, 12, 6))), used)
        assertTrue(payeesUsed(d, "").size > 5)
    }
}
