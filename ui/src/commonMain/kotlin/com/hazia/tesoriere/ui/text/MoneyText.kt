package com.hazia.tesoriere.ui.text

import com.hazia.tesoriere.model.Money

/**
 * Money as the mockups write it (SPEC R07, R16): English `€4,820.00`, Italian `4.820,00 €`, a
 * minus sign U+2212 before a negative figure, and with [signed] a `+` before a positive one. Whole
 * cents only, no floating point (SPEC R20).
 */
object MoneyText {
    const val MINUS = "−"

    fun format(cents: Money, lang: Lang, signed: Boolean = false): String {
        val negative = cents < 0
        // magnitude digits from the unsigned value, so Long.MIN_VALUE does not overflow
        val digits = cents.toULong().let { if (negative) (0UL - it) else it }.toString().padStart(3, '0')
        val whole = digits.dropLast(2)
        val frac = digits.takeLast(2)
        val (group, decimal) = if (lang == Lang.EN) ',' to '.' else '.' to ','
        val grouped = whole.reversed().chunked(3).joinToString(group.toString()).reversed()
        val sign = when {
            negative -> MINUS
            signed && cents > 0 -> "+"
            else -> ""
        }
        return if (lang == Lang.EN) "$sign€$grouped$decimal$frac" else "$sign$grouped$decimal$frac €"
    }
}
