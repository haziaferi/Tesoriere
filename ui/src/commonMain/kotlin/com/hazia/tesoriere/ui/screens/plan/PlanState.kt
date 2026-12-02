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
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.datetime.LocalDate

/** A goal as Plan shows it (SPEC R55): saved against its target, and with a target, the monthly amount and the month it ends. */
data class GoalLine(val id: String, val name: String, val saved: Money, val target: Money?, val monthly: Money?, val endMonth: LocalDate?)

/** A recurring expense as Plan shows it (SPEC R61, R62): its next due date and cadence, and for one apportioned, its monthly share. */
data class RecurringLine(val id: String, val name: String, val amount: Money, val cadence: Cadence, val nextDue: LocalDate, val monthlyShare: Money?)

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
        val apportioned = with(Recurring) { e.cadence.apportioned }
        val share = if (apportioned) e.apportionedShare ?: Recurring.apportionedShareFor(e, Recurring.previousOccurrence(e) ?: today) else null
        RecurringLine(e.id, e.name, e.amount, e.cadence, e.dueDate, share)
    }
    val last = monthStart(d.settings.lastMonthProcessed)
    val next = today.ymKey().takeIf { last == null || last < today.firstOfMonth() }
    return PlanState(d.categories, goals, recurring, next)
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

/**
 * `due 1 January · monthly`, `due 3 March · yearly, €38.50 a month`. The other cadences' words
 * are not in the mockups: they wait for the second set (Task 5), and show no line.
 */
fun recurringLine(r: RecurringLine, s: Strings, lang: Lang): String? {
    val day = DateText.dayMonth(r.nextDue, lang)
    return when (r.cadence) {
        Cadence.MONTHLY -> s.dueMonthly(day)
        Cadence.YEARLY -> r.monthlyShare?.let { s.dueYearly(day, MoneyText.format(it, lang)) }
        else -> null
    }
}
