package com.hazia.tesoriere.ui.text

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyTextTest {
    // SPEC:R07 SPEC:R20
    @Test
    fun `figures read as the mockups write them in English and Italian`() {
        assertEquals("€4,820.00", MoneyText.format(482000, Lang.EN))
        assertEquals("4.820,00 €", MoneyText.format(482000, Lang.IT))
        assertEquals("−€48.70", MoneyText.format(-4870, Lang.EN, signed = true))
        assertEquals("−48,70 €", MoneyText.format(-4870, Lang.IT, signed = true))
        assertEquals("+1.850,00 €", MoneyText.format(185000, Lang.IT, signed = true))
        assertEquals("+€1,850.00", MoneyText.format(185000, Lang.EN, signed = true))
        assertEquals("€0.00", MoneyText.format(0, Lang.EN, signed = true))
        assertEquals("€0.99", MoneyText.format(99, Lang.EN))
    }

    // SPEC:R20
    @Test
    fun `an unsigned negative still shows its minus and large figures group by thousands`() {
        assertEquals("−€650.00", MoneyText.format(-65000, Lang.EN))
        assertEquals("1.234.567,89 €", MoneyText.format(123456789, Lang.IT))
        assertEquals("€1,234,567.89", MoneyText.format(123456789, Lang.EN))
    }

    // SPEC:R20
    @Test
    fun `the most negative amount a Long holds formats without overflow`() {
        assertEquals("−€92,233,720,368,547,758.08", MoneyText.format(Long.MIN_VALUE, Lang.EN))
    }
}
