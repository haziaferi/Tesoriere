package com.hazia.tesoriere.ui.screens.entry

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
import com.hazia.tesoriere.ui.state.EntryDraft
import com.hazia.tesoriere.ui.state.amount
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.datetime.LocalDate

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
