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

    // SPEC:R07 SPEC:R16
    @Test
    fun `a statement's days read as one month, across months and across years`() {
        val d = { m: Int, n: Int -> LocalDate(2026, m, n) }
        assertEquals("1–14 December", DateText.range(d(12, 1), d(12, 14), Lang.EN))
        assertEquals("1°–14 dicembre", DateText.range(d(12, 1), d(12, 14), Lang.IT))
        assertEquals("28 November–14 December", DateText.range(d(11, 28), d(12, 14), Lang.EN))
        assertEquals("28 novembre–14 dicembre", DateText.range(d(11, 28), d(12, 14), Lang.IT))
        assertEquals("28 December 2025–14 January 2026", DateText.range(LocalDate(2025, 12, 28), d(1, 14), Lang.EN))
        assertEquals("28 dicembre 2025–14 gennaio 2026", DateText.range(LocalDate(2025, 12, 28), d(1, 14), Lang.IT))
        assertEquals("14 December", DateText.range(d(12, 14), d(12, 14), Lang.EN))
        // a row's day: the first of a month is 1° in Italian, as the mockups' rows write it
        assertEquals("1° dic", DateText.rowDay(d(12, 1), Lang.IT))
        assertEquals("1 Dec", DateText.rowDay(d(12, 1), Lang.EN))
        assertEquals("14 dic", DateText.rowDay(d(12, 14), Lang.IT))
    }
}
