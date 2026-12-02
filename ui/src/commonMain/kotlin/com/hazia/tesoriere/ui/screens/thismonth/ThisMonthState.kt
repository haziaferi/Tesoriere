package com.hazia.tesoriere.ui.screens.thismonth

import com.hazia.tesoriere.engine.Categories
import com.hazia.tesoriere.engine.Reports
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.screens.ledger.LedgerLine
import com.hazia.tesoriere.ui.screens.ledger.ledgerLines
import kotlinx.datetime.LocalDate

/** A category's month as the screens show it: its name as the user typed it, spent against plan (SPEC R25, R59). */
data class CategoryLine(val id: String, val name: String, val spent: Money, val planned: Money)

/**
 * This month (SPEC R16, mockup `this-month`): Savings with what is held in goals and how long it
 * lasts (R98), the receipts waiting and the last bank statement, the month's spent against plan,
 * and on the PC the latest entries.
 */
data class ThisMonthState(
    val month: String,
    val savings: Money?,
    val heldInGoals: Money,
    val goalCount: Int,
    val coverageDays: Int?,
    val receiptsWaiting: Int,
    val lastReceiptDate: LocalDate?,
    /** The month of the last bank row recorded (SPEC R26), null while none is. */
    val lastStatementMonth: String?,
    val spentTotal: Money,
    val plannedTotal: Money,
    val categories: List<CategoryLine>,
    val recent: List<LedgerLine>,
)

/** This month's state for [today]; [waiting] and [lastReceipt] come from the receipt folder (SPEC R29). */
fun thisMonthState(d: ProfileData, waiting: Int, lastReceipt: LocalDate?, today: LocalDate): ThisMonthState {
    val ym = today.ymKey()
    val names = d.categories.associate { it.id to it.name }
    val cats = Categories.month(d, ym).map { CategoryLine(it.categoryId, names.getValue(it.categoryId), it.spent, it.planned) }
    val holding = d.goals.filter { it.saved > 0 }
    return ThisMonthState(
        month = ym,
        savings = d.savings.amount,
        heldInGoals = holding.sumOf { it.saved },
        goalCount = holding.size,
        coverageDays = Reports.coverageDaysOrNull(d, today),
        receiptsWaiting = waiting,
        lastReceiptDate = lastReceipt,
        lastStatementMonth = d.payments.filter { it.bankKeys != null }.maxOfOrNull { it.date }?.ymKey(),
        spentTotal = cats.sumOf { it.spent },
        plannedTotal = cats.sumOf { it.planned },
        categories = cats,
        recent = ledgerLines(d, ym).take(4),
    )
}
