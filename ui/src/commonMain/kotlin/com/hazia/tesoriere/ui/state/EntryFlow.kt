package com.hazia.tesoriere.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.datetime.LocalDate

/**
 * A payment being logged by hand or split (SPEC R16 Logging a payment, Split editor): the amount
 * as typed, the payee as typed, the day, the one category when it is not split, the source, and the
 * parts once it is split. Payment only: income waits for phase 2b's Income screens (owner, 2026-12-03).
 */
data class EntryDraft(
    val amountText: String,
    val payee: String,
    val date: LocalDate,
    val categoryId: String?,
    val source: PaymentSource,
    val parts: List<Part>,
)

/** A new payment on [today], from Savings, with nothing typed yet. */
fun newEntry(today: LocalDate) = EntryDraft("", "", today, null, PaymentSource.Savings, emptyList())

/**
 * A recorded payment as the editor holds it, to split or change it (SPEC R24), its amount typed in
 * [lang]: one part is its one category, which follows the amount, and more are its split.
 */
fun entryOf(p: Payment, lang: Lang) = EntryDraft(
    typedAmount(p.total, lang), p.payee ?: "", p.date, p.parts.firstOrNull()?.categoryId, p.source,
    if (p.parts.size > 1 || p.parts.any { it.difference }) p.parts else emptyList(),
)

/**
 * Cents as a figure to type over, with no grouping and the decimal mark of [lang]: `120.00`, Italian
 * `120,00` (SPEC R16 Amounts), which [StatementImport.amount] reads back the same.
 */
fun typedAmount(c: Money, lang: Lang): String {
    val abs = if (c < 0) -c else c
    val mark = if (lang == Lang.IT) ',' else '.'
    return "${if (c < 0) "-" else ""}${abs / 100}$mark${(abs % 100).toString().padStart(2, '0')}"
}

/** The amount typed, in cents, read as a statement's amount is (SPEC R20); null for what is no amount. */
fun EntryDraft.amount(): Money? = StatementImport.amount(amountText)

/** The parts the split editor opens with: the one category's whole amount, or the parts already made. */
fun EntryDraft.splitStart(): EntryDraft =
    if (parts.isNotEmpty()) this else copy(parts = listOfNotNull(categoryId?.let { Part(it, amount() ?: 0) }))

/**
 * The payment open in Add payment or the split editor and the pickers they open, kept while those
 * screens are on the stack: [editing] names a recorded payment being split, null for a new one.
 * The app's model holds it beside the way back, so a recreated Activity finds it as it was; until
 * [started], no payment is open and no entry screen shows.
 */
class EntryFlow {
    var entry: EntryDraft by mutableStateOf(newEntry(LocalDate(1970, 1, 1)))
    var editing: String? by mutableStateOf(null)
    var started: Boolean by mutableStateOf(false)
        private set

    /** A Save is being written: a second one waits for it, and the form is left only once it is stored. */
    var saving: Boolean by mutableStateOf(false)

    /** The last Save was not stored: the form says so until the next Save (mockup `add-payment-save-failed`). */
    var saveFailed: Boolean by mutableStateOf(false)

    fun start(today: LocalDate) {
        entry = newEntry(today)
        editing = null
        started = true
        saving = false
        saveFailed = false
    }

    /** Payment [p] open in the split editor, its amount typed in [lang]. */
    fun split(p: Payment, lang: Lang) {
        entry = entryOf(p, lang).splitStart()
        editing = p.id
        started = true
        saving = false
        saveFailed = false
    }
}
