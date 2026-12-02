@file:OptIn(ExperimentalTime::class)

package com.hazia.tesoriere.ui.screens.ledger

import com.hazia.tesoriere.engine.Ledger
import com.hazia.tesoriere.engine.TransactionKey
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.StoredLabels
import com.hazia.tesoriere.model.Transaction
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.datetime.LocalDate
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** What a ledger line is (SPEC R16 Ledger): a payment, one from a receipt, a receipt paired with its bank row, income, money put into a goal, or another row. */
enum class LineKind { PAYMENT, RECEIPT, PAIR, INCOME, GOAL_MOVE, OTHER }

/**
 * The line under a ledger entry, as codes the screen words: the categories of a payment's parts in
 * their order (null for Uncategorised) and whether one is a pair's difference (SPEC R39); an income
 * the user logged by hand on a salary; the goal money went into; the category of another row.
 */
data class LedgerDetail(
    val categoryIds: List<String?> = emptyList(),
    val difference: Boolean = false,
    val salaryByHand: Boolean = false,
    val goalId: String? = null,
    /** A payment from a receipt (SPEC R31), and one paired with its bank row (SPEC R37). */
    val receipt: Boolean = false,
    val bank: Boolean = false,
)

/**
 * One entry of the ledger (SPEC R16 Ledger, R38): a payment is one line however it came, a receipt
 * paired with its bank row included. [title] is text the user typed or a bank wrote (a payee), or
 * empty; [amount] is what it did to the money, money out negative.
 */
data class LedgerLine(
    val id: String,
    val date: LocalDate,
    val title: String,
    val detail: LedgerDetail,
    val amount: Money,
    val kind: LineKind,
)

/** The payments and ledger rows of month [ym] (`YYYY-MM`), newest first; on a day, payments before rows, each in the order logged, latest first. */
fun ledgerLines(d: ProfileData, ym: String): List<LedgerLine> {
    data class Keyed(val line: LedgerLine, val at: Instant, val payment: Boolean)
    val payments = d.payments.filter { it.date.ymKey() == ym }.map { Keyed(paymentLine(it), it.loggedAt, true) }
    val goals = d.goals.associate { it.id to it.name }
    val rows = d.transactions.filter { it.date.ymKey() == ym }.map { Keyed(rowLine(it, goals), it.loggedAt, false) }
    return (payments + rows)
        .sortedWith(compareByDescending<Keyed> { it.line.date }.thenByDescending { it.payment }.thenByDescending { it.at })
        .map { it.line }
}

private fun paymentLine(p: Payment): LedgerLine {
    val kind = when {
        p.receiptId != null && p.bankKeys != null -> LineKind.PAIR
        p.receiptId != null -> LineKind.RECEIPT
        else -> LineKind.PAYMENT
    }
    val cats = p.parts.filter { !it.difference }.map { it.categoryId }.distinct()
    val detail = LedgerDetail(cats, difference = p.parts.any { it.difference }, receipt = p.receiptId != null, bank = p.bankKeys != null)
    return LedgerLine(p.id, p.date, p.payee ?: "", detail, -p.total, kind)
}

private fun rowLine(t: Transaction, goals: Map<String, String>): LedgerLine {
    val key = TransactionKey.parse(t.key)
    val effect = Ledger.savingsEffect(t)
    return when {
        t.isIncome -> LedgerLine(
            t.id, t.date, typed(t.payee), LedgerDetail(salaryByHand = t.hoursWorked == null && t.payee != StoredLabels.AUTO_DEPOSIT && t.payee != StoredLabels.PAYDAY),
            effect, LineKind.INCOME,
        )
        key is TransactionKey.GoalKey && t.amount > 0 -> {
            // the goal's name as it is now, or as the row kept it when the goal has gone
            val name = goals[key.id] ?: t.targetLabel
            LedgerLine(t.id, t.date, name, LedgerDetail(goalId = key.id), effect, LineKind.GOAL_MOVE)
        }
        else -> LedgerLine(t.id, t.date, typed(t.payee).ifEmpty { typed(t.targetLabel) }, LedgerDetail(listOfNotNull(t.categoryId)), effect, LineKind.OTHER)
    }
}

/**
 * [text] when the user or a bank wrote it; empty when it is one of the engine's own labels, whose
 * words in each language wait for the second set of mockups (phase 2 plan, Task 5, SPEC R07).
 */
private fun typed(text: String?): String {
    if (text == null) return ""
    if (text in ENGINE_LABELS) return ""
    if (StoredLabels.TEMPLATES.any { tpl -> Regex(Regex.escape(tpl).replace("{0}", "\\E.+\\Q")).matches(text) }) return ""
    return text
}

private val ENGINE_LABELS = setOf(
    StoredLabels.CORRECTION, StoredLabels.STARTING_BALANCE, StoredLabels.AUTO_DEPOSIT, StoredLabels.PAYDAY, StoredLabels.SAVINGS,
    StoredLabels.GOAL_DELETED_RETURNED, StoredLabels.RECURRING_SWEEP, StoredLabels.DELETION_REVERSAL, StoredLabels.EDIT_RECONCILIATION,
    StoredLabels.ACCOUNT_CLOSED, StoredLabels.OPENING_BALANCE, StoredLabels.PAID_OFF, StoredLabels.INCREASED, StoredLabels.LOAN,
    StoredLabels.LOAN_PAYMENT, StoredLabels.SAVINGS_GOAL, StoredLabels.LOAN_FINISHED, StoredLabels.DELETED_GOAL_PAYMENT,
    StoredLabels.DELETED_ACCOUNT_PAYMENT, StoredLabels.RESTORED, StoredLabels.STATEMENT_ENTRY,
)

/** A category's name as the user typed it; one no longer in the Profile counts as Uncategorised (SPEC R124). */
fun categoryName(d: ProfileData, id: String?, s: Strings): String =
    id?.let { c -> d.categories.firstOrNull { it.id == c }?.name } ?: s.uncategorised

/** The entry's first line: the payee, or for money put into a goal, `To goal: Holiday` (SPEC R16 Ledger). */
fun ledgerTitle(line: LedgerLine, s: Strings): String = when (line.kind) {
    LineKind.GOAL_MOVE -> s.toGoal(line.title)
    else -> line.title
}

/** The entry's second line, as the mockups word it (SPEC R16 Ledger). */
fun ledgerDetail(detail: LedgerDetail, d: ProfileData, s: Strings): String {
    val cats = { s.categoryList(detail.categoryIds.map { categoryName(d, it, s) }, detail.difference) }
    return when {
        detail.goalId != null -> s.movedFromSavings
        detail.salaryByHand -> s.incomeSalaryByHand
        detail.receipt && detail.bank -> s.dot(cats(), s.receiptAndBank)
        detail.receipt -> s.dot(cats(), s.receiptWord)
        else -> cats()
    }
}
