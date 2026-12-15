package com.hazia.tesoriere.ui.screens.plan

import com.hazia.tesoriere.engine.Clock
import com.hazia.tesoriere.engine.Goals
import com.hazia.tesoriere.engine.NewMonth
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.firstOfMonth
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.engine.plusMonthsClamped
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.Category
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RecurringExpense
import com.hazia.tesoriere.ui.state.CadenceChoice
import com.hazia.tesoriere.ui.state.storedDays
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.datetime.LocalDate

/** A goal as Plan shows it (SPEC R55): saved against its target, and with a target, the monthly amount and the month it ends. */
data class GoalLine(val id: String, val name: String, val saved: Money, val target: Money?, val monthly: Money?, val endMonth: LocalDate?)

/** A recurring expense as Plan shows it (SPEC R61, R62): its next due date and cadence, for one apportioned its monthly share, and for one due twice a month its two [days]. */
data class RecurringLine(
    val id: String, val name: String, val amount: Money, val choice: CadenceChoice, val nextDue: LocalDate, val monthlyShare: Money?, val days: Pair<Int, Int>? = null,
)

/**
 * Plan (SPEC R16, mockup `plan`): the categories with their plans, the goals, the recurring
 * expenses, and [nextMonth], the month to start when one has begun since the last processed
 * (SPEC R70), else null.
 */
data class PlanState(val categories: List<Category>, val goals: List<GoalLine>, val recurring: List<RecurringLine>, val nextMonth: String?)

fun planState(d: ProfileData, today: LocalDate): PlanState {
    val goals = d.goals.map { g ->
        // a goal that has reached its target asks for nothing more a month (SPEC R56)
        val derived = Goals.derive(g, today).takeUnless { Goals.commitmentEnded(g) }
        val end = derived?.months?.let { m -> g.targetDate?.firstOfMonth() ?: today.firstOfMonth().plusMonthsClamped(m, 1) }
        GoalLine(g.id, g.name, g.saved, g.target, derived?.monthly, end)
    }
    val recurring = d.recurringExpenses.filter { it.finishedAt == null }.map { e ->
        RecurringLine(e.id, e.name, e.amount, CadenceChoice.of(e), e.dueDate, shareOf(e, today), if (e.cadence == Cadence.SEMIMONTHLY) storedDays(e) else null)
    }
    val last = monthStart(d.settings.lastMonthProcessed)
    val next = today.ymKey().takeIf { last == null || last < today.firstOfMonth() }
    return PlanState(d.categories, goals, recurring, next)
}

/** What a bimonthly or yearly expense sets aside each month (SPEC R62); null for the others. */
private fun shareOf(e: RecurringExpense, today: LocalDate): Money? =
    if (with(Recurring) { e.cadence.apportioned }) e.apportionedShare ?: Recurring.apportionedShareFor(e, Recurring.previousOccurrence(e) ?: today) else null

/** What an expense takes every month, when that is one figure; null for one counted in weeks or days. */
fun monthlyFigure(e: RecurringExpense, today: LocalDate): Money? = shareOf(e, today) ?: when (CadenceChoice.of(e)) {
    CadenceChoice.MONTH -> e.amount
    CadenceChoice.TWO_DAYS -> e.amount * 2
    else -> null
}

/** The new month started (SPEC R70): every month since the last processed, up to today's, as an open runs them. */
fun startMonth(d: ProfileData, clock: Clock, ids: () -> String): ProfileData = NewMonth.runCatchUp(d, clock, ids).first

/** `€100.00 a month, until August`; the year follows when the end is a year or more away. Null for a goal with no target (a running tally). */
fun goalLine(g: GoalLine, today: LocalDate, s: Strings, lang: Lang): String? {
    val monthly = g.monthly ?: return null
    val end = g.endMonth ?: return null
    val away = (end.year - today.year) * 12 + (end.month.ordinal - today.month.ordinal)
    val name = DateText.monthName(end.month.ordinal + 1, lang)
    return s.monthlyUntil(MoneyText.format(monthly, lang), if (away >= 12) "$name ${end.year}" else name)
}

/** `due 1 January · monthly`, `due 3 March · yearly, €38.50 a month`; one counted in weeks names the day of the week (mockup `plan-cadences`). */
fun recurringLine(r: RecurringLine, today: LocalDate, s: Strings, lang: Lang): String {
    val weekly = r.choice == CadenceChoice.WEEK || r.choice == CadenceChoice.TWO_WEEKS
    val day = if (weekly) DateText.dayLong(r.nextDue, lang, r.nextDue.year) else dueDay(r.nextDue, today, s, lang)
    return s.dueLine(r.choice, day, r.monthlyShare?.let { MoneyText.format(it, lang) }, r.days)
}
