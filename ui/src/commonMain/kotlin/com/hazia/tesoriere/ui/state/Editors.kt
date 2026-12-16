package com.hazia.tesoriere.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.CategoryEditing
import com.hazia.tesoriere.engine.GoalDraft
import com.hazia.tesoriere.engine.Goals
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.firstOfMonth
import com.hazia.tesoriere.engine.firstWithDay
import com.hazia.tesoriere.engine.plusMonthsClamped
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.Category
import com.hazia.tesoriere.model.Goal
import com.hazia.tesoriere.model.GoalMode
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RecurringExpense
import com.hazia.tesoriere.model.ceilDiv
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.datetime.LocalDate

/** What a form holds. [key] is what it would store: two forms with the same key differ only in how a figure was typed. */
interface Form {
    val key: Any
}

/** A form open in an editor: what it opened with, what it holds now, and how its last Save went. */
class FormFlow<T : Form>(empty: T) {
    private var start: T by mutableStateOf(empty)
    var form: T by mutableStateOf(empty)
    var started: Boolean by mutableStateOf(false)
        private set

    /** A Save is being written: the form is left only once it is stored. */
    var saving: Boolean by mutableStateOf(false)

    /** The last Save was not stored: the form says so until the next one. */
    var failed: Boolean by mutableStateOf(false)

    /** Its Save is stored: the form is finished, and a second tap on Save finds nothing to do until it is opened again. */
    var done: Boolean by mutableStateOf(false)
        private set

    val changed: Boolean get() = started && !done && form.key != start.key

    fun open(with: T) {
        start = with
        form = with
        started = true
        done = false
        saving = false
        failed = false
    }

    fun finish() { done = true }
}

/** An amount typed, as a key: its cents, or the text when it is no amount, blank being [blank]. */
private fun amountKey(text: String, blank: Any = ""): Any = if (text.isBlank()) blank else StatementImport.amount(text) ?: text

/** A category being made or changed (SPEC R59, mockups `edit-category`, `new-category`); a blank plan is zero. */
data class CategoryForm(val id: String? = null, val name: String = "", val planText: String = "") : Form {
    val plan: Money? get() = if (planText.isBlank()) 0 else StatementImport.amount(planText)?.takeIf { it >= 0 }
    val canSave: Boolean get() = name.isNotBlank() && plan != null
    override val key: Any get() = listOf(id, name.trim(), amountKey(planText, 0L))

    /** What is stored, the icon of the category changed kept; null while Save is off. */
    fun draft(d: ProfileData): CategoryEditing.Draft? =
        plan?.takeIf { canSave }?.let { CategoryEditing.Draft(id, name.trim(), d.categories.firstOrNull { c -> c.id == id }?.icon, it) }

    companion object {
        fun of(c: Category, lang: Lang) = CategoryForm(c.id, c.name, typedAmount(c.planned, lang))
    }
}

/**
 * A goal being made or changed (SPEC R55, mockups `edit-goal`, `edit-goal-amount`, `new-goal`). By a
 * date, [end] is the month it ends; by a monthly amount, [monthlyText]. A blank or zero target is none.
 */
data class GoalForm(
    val id: String? = null,
    val name: String = "",
    val targetText: String = "",
    val savedText: String = "",
    val mode: GoalMode = GoalMode.DATE,
    val end: LocalDate,
    val monthlyText: String = "",
    /** The date stored, kept to the day while [end] stays its month (SPEC R56). */
    val storedDate: LocalDate? = null,
) : Form {
    val target: Money? get() = if (targetText.isBlank()) 0 else StatementImport.amount(targetText)?.takeIf { it >= 0 }
    val saved: Money? get() = if (savedText.isBlank()) 0 else StatementImport.amount(savedText)?.takeIf { it >= 0 }
    val hasTarget: Boolean get() = (target ?: 0) > 0
    val remaining: Money get() = maxOf(0L, (target ?: 0) - (saved ?: 0))

    private val typedMonthly: Money? get() = StatementImport.amount(monthlyText)?.takeIf { it > 0 }

    private fun months(to: LocalDate, today: LocalDate): Int = maxOf(1, Goals.calendarMonthsUntil(today, to))

    /** What it would ask a month were it to end in month [to]. */
    fun monthlyUntil(to: LocalDate, today: LocalDate): Money = remaining.ceilDiv(months(to, today).toLong())

    /** What it asks a month and the month it ends, or null when it asks nothing (no target, or reached). */
    fun plan(today: LocalDate): Pair<Money, LocalDate>? {
        if (!hasTarget || remaining == 0L) return null
        if (mode == GoalMode.DATE) return monthlyUntil(end, today) to end
        val m = typedMonthly ?: return null
        return m to today.firstOfMonth().plusMonthsClamped(remaining.ceilDiv(m).toInt(), 1)
    }

    /** Planned by [to] instead, with the figure worked out until now carried over. */
    fun planBy(to: GoalMode, today: LocalDate, lang: Lang): GoalForm {
        if (to == mode) return this
        val p = plan(today)
        return when {
            to == GoalMode.AMOUNT -> copy(mode = to, monthlyText = p?.let { typedAmount(it.first, lang) } ?: monthlyText)
            // the month it had is kept while it still gives the same amount
            p == null || monthlyUntil(end, today) == p.first -> copy(mode = to)
            else -> copy(mode = to, end = p.second)
        }
    }

    val canSave: Boolean
        get() = name.isNotBlank() && target != null && saved != null && (!hasTarget || mode == GoalMode.DATE || remaining == 0L || typedMonthly != null)

    override val key: Any
        get() = listOf(id, name.trim(), amountKey(targetText, 0L), amountKey(savedText, 0L)) +
            if (!hasTarget) emptyList() else listOf(mode, if (mode == GoalMode.DATE) end else amountKey(monthlyText, 0L))

    /** The engine's draft; null while Save is off. */
    fun draft(d: ProfileData, today: LocalDate): GoalDraft? {
        if (!canSave) return null
        val months = months(end, today)
        val kept = storedDate?.takeIf { it.firstOfMonth() == end }
        return GoalDraft(
            id, name.trim(), d.goals.firstOrNull { it.id == id }?.icon, noTarget = !hasTarget, saved = saved ?: 0, target = target,
            mode = mode, months = months, monthly = typedMonthly, storedDate = kept, storedMonths = months.takeIf { kept != null },
        )
    }

    companion object {
        /** A new goal, six months away until a month is picked. */
        fun new(today: LocalDate) = GoalForm(end = today.firstOfMonth().plusMonthsClamped(6, 1))

        fun of(g: Goal, today: LocalDate, lang: Lang): GoalForm {
            val months = Goals.derive(g, today).months ?: 6
            return GoalForm(
                g.id, g.name, g.target?.let { typedAmount(it, lang) } ?: "", typedAmount(g.saved, lang), g.mode ?: GoalMode.DATE,
                g.targetDate?.firstOfMonth() ?: today.firstOfMonth().plusMonthsClamped(months, 1), g.monthly?.let { typedAmount(it, lang) } ?: "", g.targetDate,
            )
        }
    }
}

/** The months a goal can end in: from next month, ten years of them. */
fun goalMonths(today: LocalDate): List<LocalDate> = (1..120).map { today.firstOfMonth().plusMonthsClamped(it, 1) }

/**
 * A recurring expense being made or changed (SPEC R60, R64, R65; mockups `edit-recurring`,
 * `edit-recurring-twice`, `new-recurring`). [due] is the next due date; for one due twice a month
 * [days] stand in its place. [stored] is the expense changed.
 */
data class RecurringForm(
    val id: String,
    val name: String = "",
    val amountText: String = "",
    val choice: CadenceChoice = CadenceChoice.MONTH,
    val due: LocalDate,
    val days: Pair<Int, Int> = 1 to 15,
    val categoryId: String? = null,
    val stored: RecurringExpense? = null,
) : Form {
    val amount: Money? get() = StatementImport.amount(amountText)?.takeIf { it > 0 }

    override val key: Any
        get() = listOf(name.trim(), amountKey(amountText), choice, if (choice == CadenceChoice.TWO_DAYS) listOf(days.first, days.second).sorted() else due, categoryId)

    fun canSave(d: ProfileData): Boolean =
        name.isNotBlank() && amount != null && d.categories.any { it.id == categoryId } && (choice != CadenceChoice.TWO_DAYS || days.first != days.second)

    private val scheduleKept: Boolean
        get() = stored != null && choice == CadenceChoice.of(stored) &&
            if (choice == CadenceChoice.TWO_DAYS) listOf(days.first, days.second).sorted() == storedDays(stored).toList() else due == stored.dueDate

    /** The expense as it would be stored, its schedule untouched while nothing of it was changed (SPEC R65). */
    fun expense(profileId: String, today: LocalDate): RecurringExpense {
        val e = stored ?: RecurringExpense(id = id, profileId = profileId, name = "", amount = 0, cadence = choice.cadence, categoryId = "", firstDueDate = due, dueDate = due)
        val named = e.copy(name = name.trim(), amount = amount ?: 0, categoryId = categoryId ?: "")
        if (scheduleKept) return named
        val set = named.copy(cadence = choice.cadence, dateMode = choice.dateMode, dueDate2 = null)
        if (choice != CadenceChoice.TWO_DAYS) return set.copy(firstDueDate = due, dueDate = due)
        // one not begun yet stays in its first month or later
        val from = maxOf(today, stored?.firstDueDate?.takeIf { it > today }?.firstOfMonth() ?: today)
        val (a, b) = listOf(firstWithDay(from, days.first), firstWithDay(from, days.second)).sorted()
        // one already due twice a month keeps its first day where it can, as an edit of one day alone does (SPEC R65)
        return if (stored?.cadence == Cadence.SEMIMONTHLY) Recurring.withSemimonthlyFields(set, a, b) else set.copy(firstDueDate = a, dueDate = a, dueDate2 = b)
    }

    /** [expense] with its schedule worked out as the engine will on Save, for the note under the form. */
    fun preview(d: ProfileData, today: LocalDate): RecurringExpense {
        val e = expense(d.profileId, today)
        val planned = when {
            scheduleKept -> e
            stored != null -> Recurring.replanned(stored, e, today)
            else -> Recurring.derivePlan(e, today)
        }
        return planned.copy(
            apportionedShare = when {
                stored == null -> Recurring.apportionedShareFor(planned, today)
                scheduleKept && stored.amount == e.amount -> stored.apportionedShare
                else -> Recurring.shareAfterEdit(d, stored, planned, today)
            },
        )
    }

    companion object {
        fun of(e: RecurringExpense, lang: Lang) = RecurringForm(
            e.id, e.name, typedAmount(e.amount, lang), CadenceChoice.of(e), e.dueDate,
            if (e.cadence == Cadence.SEMIMONTHLY) storedDays(e) else 1 to 15, e.categoryId, e,
        )
    }
}

/** The two days of an expense due twice a month, in calendar order. */
fun storedDays(e: RecurringExpense): Pair<Int, Int> {
    val (a, b) = listOf(e.firstDueDate.day, (e.dueDate2 ?: e.firstDueDate).day).sorted()
    return a to b
}

/** Savings' figure as typed (SPEC R49, R52; mockups `set-savings`, `change-savings`). */
data class SavingsForm(val text: String = "") : Form {
    val amount: Money? get() = StatementImport.amount(text)
    override val key: Any get() = amountKey(text)
}

/** A question one of the editors asks over the screen it stands on. */
sealed interface EditorAsk {
    /** The form has changes not saved yet: [leave] drops them (mockup `edit-close`). */
    data class Unsaved(val leave: () -> Unit) : EditorAsk

    /** Goal [id] holds money: return it, or leave it with the goal (SPEC R58, mockup `trash-goal`). */
    data class TrashGoal(val id: String) : EditorAsk

    /** Expense [id] has money set aside for a date not passed yet, or takes a Loan or card along (SPEC R66, mockups `trash-recurring*`). */
    data class TrashRecurring(val id: String) : EditorAsk

    /** Payment [id] goes to the Trash after its Goal or Account was deleted (SPEC R54, mockup `trash-payment-goal-gone`). */
    data class TrashPayment(val id: String) : EditorAsk

    /** The month was counted before the edit: take or return the difference, or leave it (SPEC R65, mockup `month-difference`). */
    data class MonthDifference(val change: Recurring.Reconcile) : EditorAsk
}

/** The editors' forms and the question one asks, held beside the way back so a recreated Activity finds them as they were. */
class Editors {
    val category = FormFlow(CategoryForm())
    val goal = FormFlow(GoalForm(end = LocalDate(1970, 1, 1)))
    val recurring = FormFlow(RecurringForm("", due = LocalDate(1970, 1, 1)))
    val savings = FormFlow(SavingsForm())

    /** The category picked to take the place of the one going to the Trash (SPEC R123). */
    var replacement: String? by mutableStateOf(null)

    var ask: EditorAsk? by mutableStateOf(null)

    /** What a question or a move to the Trash asked for is being written: its buttons wait. */
    var writing: Boolean by mutableStateOf(false)

    /** The last write of a question or a move to the Trash was not stored. */
    var writeFailed: Boolean by mutableStateOf(false)
}
