package com.hazia.tesoriere.ui.text

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DateTextTest {
    private val d12 = LocalDate(2026, 12, 12)

    // SPEC:R07
    @Test
    fun `days and months read as the mockups write them`() {
        assertEquals("Saturday 12 December", DateText.dayLong(d12, Lang.EN, currentYear = 2026))
        assertEquals("sabato 12 dicembre", DateText.dayLong(d12, Lang.IT, currentYear = 2026))
        assertEquals("9 dic", DateText.dayShort(LocalDate(2026, 12, 9), Lang.IT))
        assertEquals("12 Dec", DateText.dayShort(d12, Lang.EN))
        assertEquals("dicembre 2026", DateText.month("2026-12", Lang.IT))
        assertEquals("December 2026", DateText.month("2026-12", Lang.EN))
        assertEquals("1 gennaio", DateText.dayMonth(LocalDate(2027, 1, 1), Lang.IT))
        assertEquals("agosto", DateText.monthName(8, Lang.IT))
    }

    // SPEC:R07
    @Test
    fun `a day of another year names its year`() {
        assertEquals("Wednesday 30 December 2026", DateText.dayLong(LocalDate(2026, 12, 30), Lang.EN, currentYear = 2027))
        assertEquals("mercoledì 30 dicembre 2026", DateText.dayLong(LocalDate(2026, 12, 30), Lang.IT, currentYear = 2027))
    }
}
