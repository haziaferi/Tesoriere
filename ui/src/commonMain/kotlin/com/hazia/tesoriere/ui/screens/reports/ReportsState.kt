package com.hazia.tesoriere.ui.screens.reports

import com.hazia.tesoriere.engine.IncomeExpensePoint
import com.hazia.tesoriere.engine.Reports
import com.hazia.tesoriere.engine.SliceKind
import com.hazia.tesoriere.engine.firstOfNextMonth
import com.hazia.tesoriere.engine.minusDays
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.engine.plusMonthsClamped
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import kotlinx.datetime.LocalDate

/** One bar of Spending (SPEC R99): a category, by its id and name, or Uncategorised (both null). */
data class SpendLine(val categoryId: String?, val name: String?, val amount: Money)

/**
 * Reports for month [ym] (SPEC R16, mockup `reports`, R96–R101): coverage (R98), age of money now
 * and three months before (R97), the month's spending by category, largest first with nothing-spent
 * left out (R99), and income against expenses, newest first, while Income is on (R101, R18).
 */
data class ReportsState(
    val ym: String,
    val coverageDays: Int?,
    val ageOfMoney: Int,
    val ageOfMoneyThreeMonthsAgo: Int?,
    val spending: List<SpendLine>,
    val spendingTotal: Money,
    val incomeExpenses: List<IncomeExpensePoint>,
)

/**
 * The reports of [ym] as of [today] when it is this month, else as of its last day. [trashed] names
 * the Profile's categories in the Trash, whose spending keeps its own bar (SPEC R124).
 */
fun reportsState(d: ProfileData, ym: String, today: LocalDate, trashed: Map<String, String>): ReportsState {
    val first = monthStart(ym) ?: today
    val asOf = if (ym == today.ymKey()) today else first.firstOfNextMonth().minusDays(1)
    val names = d.categories.associate { it.id to it.name }
    val composition = Reports.spendingComposition(d, asOf, trashed.keys)
    val spending = composition.slices.map { s ->
        when (s.kind) {
            SliceKind.UNCATEGORISED -> SpendLine(null, null, s.amount)
            else -> SpendLine(s.categoryId, s.categoryId?.let { names[it] ?: trashed[it] }, s.amount)
        }
    }
    val back = first.plusMonthsClamped(-3, 1)
    val then = Reports.ageOfMoneyTrend(d, asOf, 4).firstOrNull { it.month.ymKey() == back.ymKey() }?.value?.toInt()
    return ReportsState(
        ym = ym,
        coverageDays = Reports.coverageDaysOrNull(d, asOf),
        ageOfMoney = Reports.ageOfMoney(d, asOf),
        ageOfMoneyThreeMonthsAgo = then,
        spending = spending,
        spendingTotal = composition.net,
        incomeExpenses = if (d.settings.incomeEnabled) Reports.incomeVsExpenses(d, asOf).reversed() else emptyList(),
    )
}
