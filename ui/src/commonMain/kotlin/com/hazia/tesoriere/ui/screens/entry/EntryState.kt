package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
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
 * A recorded payment as the editor holds it, to split or change it (SPEC R24): one part is its one
 * category, which follows the amount, and more are its split.
 */
fun entryOf(p: Payment) = EntryDraft(
    typedAmount(p.total), p.payee ?: "", p.date, p.parts.firstOrNull()?.categoryId, p.source,
    if (p.parts.size > 1 || p.parts.any { it.difference }) p.parts else emptyList(),
)

/** Cents as a figure to type over, `120.00`, which [StatementImport.amount] reads back the same. */
fun typedAmount(c: Money): String {
    val abs = if (c < 0) -c else c
    return "${if (c < 0) "-" else ""}${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/** The amount typed, in cents, read as a statement's amount is (SPEC R20); null for what is no amount. */
fun EntryDraft.amount(): Money? = StatementImport.amount(amountText)

/**
 * The parts the payment is saved with: the split's, an emptied part left out, or the whole amount
 * in the one category picked; none while no category is picked (SPEC R23).
 */
private fun EntryDraft.filedParts(total: Money): List<Part> =
    if (parts.isNotEmpty()) parts.filter { it.amount != 0L } else listOfNotNull(categoryId?.let { Part(it, total) })

/** The payment the engine records, or null while no amount is typed. */
fun EntryDraft.toPaymentDraft(): PaymentDraft? {
    val total = amount()?.takeIf { it != 0L } ?: return null
    return PaymentDraft(date, total, source, payee.trim().ifEmpty { null }, filedParts(total))
}

/** Whether Save is on: the engine would record it (SPEC R23), [editing] naming the payment being changed. */
fun EntryDraft.canSave(d: ProfileData, editing: String?): Boolean =
    toPaymentDraft()?.let { Payments.canSave(d, it, editing) } ?: false

/** What is left to file: the total less the parts (SPEC R16 Split editor, R23). */
fun splitRemainder(total: Money, parts: List<Part>): Money = total - parts.sumOf { it.amount }

/** The parts the split editor opens with: the one category's whole amount, or the parts already made. */
fun EntryDraft.splitStart(): EntryDraft =
    if (parts.isNotEmpty()) this else copy(parts = listOfNotNull(categoryId?.let { Part(it, amount() ?: 0) }))

/** Save naming the amount: `Save payment, €23.40` (SPEC R16). */
fun saveLabel(s: Strings, entry: EntryDraft, lang: Lang): String = s.savePayment(MoneyText.format(entry.amount() ?: 0, lang))

/** A category's spent this month with the payment counted, against its plan. */
data class CategorySpent(val id: String, val name: String, val spent: Money, val plan: Money)

/**
 * The category the payment goes to (its first part's when split), spent in the payment's month with
 * this payment in it (SPEC R16 Logging a payment, R25); the payment being edited counts once. Null
 * while no category is picked.
 */
fun spentWithThisPayment(d: ProfileData, entry: EntryDraft, editing: String?): CategorySpent? {
    val id = entry.parts.firstOrNull()?.categoryId ?: entry.categoryId ?: return null
    val c = d.categories.firstOrNull { it.id == id } ?: return null
    val ym = entry.date.ymKey()
    fun inCat(parts: List<Part>) = parts.filter { it.categoryId == id }.sumOf { it.amount }
    val old = editing?.let { e -> d.payments.firstOrNull { it.id == e } }?.takeIf { it.date.ymKey() == ym }?.let { inCat(it.parts) } ?: 0
    val now = entry.amount()?.let { inCat(entry.filedParts(it)) } ?: 0
    return CategorySpent(id, c.name, Spent.of(d, id, ym) - old + now, c.planned)
}

/** A Goal short of the payment (SPEC R54): its name, what it holds and gives, and the rest Savings pays. */
data class GoalShort(val goal: String, val holds: Money, val fromSavings: Money)

/** The question Save asks first when the source Goal holds less than the payment (SPEC R54), or null. */
fun goalShort(d: ProfileData, draft: PaymentDraft, editing: String?): GoalShort? {
    if (Payments.draftNotice(d, draft, editing) != PaymentNotice.GOAL_SHORT) return null
    val id = (draft.source as PaymentSource.Goal).id
    val rest = Payments.fromSavings(d, draft, editing)
    return GoalShort(d.goals.first { it.id == id }.name, draft.total - rest, rest)
}

/** A payee paid before: as typed then, the category of its latest payment, and that payment's day. */
data class PayeeUse(val payee: String, val categoryId: String?, val last: LocalDate)

/** The payees of the Profile's own payments holding [typed], latest first (SPEC R16 Payee). */
fun payeesUsed(d: ProfileData, typed: String): List<PayeeUse> =
    d.payments.filter { !it.payee.isNullOrBlank() && it.payee!!.contains(typed.trim(), ignoreCase = true) }
        .groupBy { it.payee!! }
        .map { (name, ps) -> ps.maxWith(compareBy<Payment> { it.date }.thenBy { it.loggedAt }).let { PayeeUse(name, it.parts.firstOrNull()?.categoryId, it.date) } }
        .sortedByDescending { it.last }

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

    fun start(today: LocalDate) {
        entry = newEntry(today)
        editing = null
        started = true
    }

    /** Payment [p] open in the split editor. */
    fun split(p: Payment) {
        entry = entryOf(p).splitStart()
        editing = p.id
        started = true
    }
}
