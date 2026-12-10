package com.hazia.tesoriere.ui.text

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * Days and months as the mockups write them (SPEC R07, R16), from fixed tables so the device's
 * locale settings change nothing. Italian day and month names are lower case.
 */
object DateText {
    private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December")
    private val monthsIt = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto",
        "settembre", "ottobre", "novembre", "dicembre")
    private val shortEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val shortIt = listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic")
    private val daysEn = mapOf(
        DayOfWeek.MONDAY to "Monday", DayOfWeek.TUESDAY to "Tuesday", DayOfWeek.WEDNESDAY to "Wednesday",
        DayOfWeek.THURSDAY to "Thursday", DayOfWeek.FRIDAY to "Friday", DayOfWeek.SATURDAY to "Saturday",
        DayOfWeek.SUNDAY to "Sunday",
    )
    private val daysIt = mapOf(
        DayOfWeek.MONDAY to "lunedì", DayOfWeek.TUESDAY to "martedì", DayOfWeek.WEDNESDAY to "mercoledì",
        DayOfWeek.THURSDAY to "giovedì", DayOfWeek.FRIDAY to "venerdì", DayOfWeek.SATURDAY to "sabato",
        DayOfWeek.SUNDAY to "domenica",
    )

    /** Month [m] (1–12): `August`, `agosto`. */
    fun monthName(m: Int, lang: Lang): String = (if (lang == Lang.EN) monthsEn else monthsIt)[m - 1]

    /** `Saturday 12 December`, `sabato 12 dicembre`; the year follows when it is not [currentYear]. */
    fun dayLong(d: LocalDate, lang: Lang, currentYear: Int): String {
        val day = (if (lang == Lang.EN) daysEn else daysIt).getValue(d.dayOfWeek)
        val base = "$day ${dayMonth(d, lang)}"
        return if (d.year == currentYear) base else "$base ${d.year}"
    }

    /** `1 January`, `1 gennaio`. */
    fun dayMonth(d: LocalDate, lang: Lang): String = "${d.day} ${monthName(d.month.ordinal + 1, lang)}"

    /** `12 Dec`, `12 dic`. */
    fun dayShort(d: LocalDate, lang: Lang): String =
        "${d.day} ${(if (lang == Lang.EN) shortEn else shortIt)[d.month.ordinal]}"

    /** A statement row's day (mockups `statement-*`): `1 Dec`, and in Italian the first of a month `1° dic` (owner, 2026-12-02). */
    fun rowDay(d: LocalDate, lang: Lang): String =
        if (lang == Lang.IT && d.day == 1) "1°" + dayShort(d, lang).removePrefix("1") else dayShort(d, lang)

    /**
     * A statement's days (SPEC R16 Statement import): `1–14 December`; across months
     * `28 November–14 December`; across years each end with its year; one day alone `14 December`.
     * Italian writes the first of a month `1°`. The forms past one month are the builder's (owner's
     * standing defaults, 2026-12-03).
     */
    fun range(from: LocalDate, to: LocalDate, lang: Lang): String {
        fun day(d: LocalDate) = if (lang == Lang.IT && d.day == 1) "1°" else "${d.day}"
        fun month(d: LocalDate) = monthName(d.month.ordinal + 1, lang)
        return when {
            from == to -> "${day(to)} ${month(to)}"
            from.year != to.year -> "${day(from)} ${month(from)} ${from.year}–${day(to)} ${month(to)} ${to.year}"
            from.month != to.month -> "${day(from)} ${month(from)}–${day(to)} ${month(to)}"
            else -> "${day(from)}–${day(to)} ${month(to)}"
        }
    }

    /** A month key `2026-12` as `December 2026`, `dicembre 2026`. */
    fun month(ym: String, lang: Lang): String {
        val (y, m) = ym.split('-').map { it.toInt() }
        return "${monthName(m, lang)} $y"
    }
}
