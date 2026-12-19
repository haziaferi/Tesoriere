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
 * parts once it is split. Payment only: income waits for phase 2b's Income screens.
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

/** The amount retyped: the one category holding all of it follows, also after a look at the split editor before any amount; a split keeps its parts. */
fun EntryDraft.withAmount(text: String): EntryDraft {
    val whole = parts.singleOrNull()?.takeIf { !it.difference && it.categoryId != null && it.amount == (amount() ?: 0L) }
    return if (whole == null) copy(amountText = text) else copy(amountText = text, categoryId = whole.categoryId, parts = emptyList())
}

/** [id] filed as the category of split part [part], one past the last taking what is left to file when something is, or of the whole payment when it is null. */
fun EntryDraft.filed(part: Int?, id: String): EntryDraft = when {
    part == null -> copy(categoryId = id)
    part in parts.indices -> copy(parts = parts.mapIndexed { n, p -> if (n == part) p.copy(categoryId = id) else p })
    else -> copy(parts = parts + Part(id, maxOf(0L, (amount() ?: 0) - parts.sumOf { it.amount })))
}

/** What it would record, as far as telling whether it was changed: one category is the same as one part holding it all. */
private fun EntryDraft.key(): Any =
    listOf(amount() ?: amountText, payee.trim(), date, source, parts.ifEmpty { listOfNotNull(categoryId?.let { Part(it, amount() ?: 0) }) })

/**
 * The payment open in Add payment or the split editor and the pickers they open, kept while those
 * screens are on the stack: [editing] names a recorded payment being split or changed, null for a new one.
 * The app's model holds it beside the way back, so a recreated Activity finds it as it was; until
 * [started], no payment is open and no entry screen shows.
 */
class EntryFlow {
    var entry: EntryDraft by mutableStateOf(newEntry(LocalDate(1970, 1, 1)))
    private var opened: EntryDraft by mutableStateOf(entry)
    var editing: String? by mutableStateOf(null)
    var started: Boolean by mutableStateOf(false)
        private set

    /** A Save is being written: a second one waits for it, and the form is left only once it is stored. */
    var saving: Boolean by mutableStateOf(false)

    /** The last Save was not stored: the form says so until the next Save (mockup `add-payment-save-failed`). */
    var saveFailed: Boolean by mutableStateOf(false)

    /** The payment is stored: the form is finished, and a second tap on Save finds nothing to do until one is opened again. */
    var done: Boolean by mutableStateOf(false)
        private set

    /** Whether the payment holds something not saved yet. */
    val changed: Boolean get() = started && !done && entry.key() != opened.key()

    fun finish() { done = true }

    fun start(today: LocalDate) = open(newEntry(today), null)

    /** Payment [p] open in the form, to change it (SPEC R24, mockup `edit-payment`), its amount typed in [lang]. */
    fun edit(p: Payment, lang: Lang) = open(entryOf(p, lang), p.id)

    /** Payment [p] open in the split editor, its amount typed in [lang]. */
    fun split(p: Payment, lang: Lang) = open(entryOf(p, lang).splitStart(), p.id)

    private fun open(e: EntryDraft, id: String?) {
        entry = e
        opened = e
        editing = id
        started = true
        done = false
        saving = false
        saveFailed = false
    }
}
