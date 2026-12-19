package com.hazia.tesoriere.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.AccountType
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.components.DatePicker
import com.hazia.tesoriere.ui.screens.entry.sourceGoneBody
import com.hazia.tesoriere.ui.screens.plan.CadencePicker
import com.hazia.tesoriere.ui.screens.plan.CategoryEditor
import com.hazia.tesoriere.ui.screens.plan.DueDayPicker
import com.hazia.tesoriere.ui.screens.plan.EDITOR_PANEL
import com.hazia.tesoriere.ui.screens.plan.EditorActions
import com.hazia.tesoriere.ui.screens.plan.GoalEditor
import com.hazia.tesoriere.ui.screens.plan.GoalMonthPicker
import com.hazia.tesoriere.ui.screens.plan.RecurringEditor
import com.hazia.tesoriere.ui.screens.plan.ReplaceCategory
import com.hazia.tesoriere.ui.screens.plan.freeToTrash
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.AppUi
import com.hazia.tesoriere.ui.state.CategoryForm
import com.hazia.tesoriere.ui.state.EditorAsk
import com.hazia.tesoriere.ui.state.EditorStepKind
import com.hazia.tesoriere.ui.state.Form
import com.hazia.tesoriere.ui.state.FormFlow
import com.hazia.tesoriere.ui.state.GoalForm
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.RecurringForm
import com.hazia.tesoriere.ui.state.SavingsForm
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.filed
import com.hazia.tesoriere.ui.state.sourceGone
import com.hazia.tesoriere.ui.state.typedAmount
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import kotlinx.coroutines.Job
import kotlinx.datetime.LocalDate

/** The category, goal and recurring editors and the steps they open. */
internal fun Screen.isEditor() =
    this is Screen.CategoryEditor || this is Screen.GoalEditor || this is Screen.RecurringEditor || this is Screen.EditorStep || this is Screen.ReplaceCategory

/** The form [s] holds, as far as leaving it goes: whether it was changed, and whether its Save is being written; null for a screen with none. */
private fun formOf(model: AppModel, nav: Nav, s: Screen): Pair<Boolean, Boolean>? {
    val e = model.editors
    val entry = model.entry
    return when (s) {
        is Screen.CategoryEditor -> e.category.changed to e.category.saving
        is Screen.GoalEditor -> e.goal.changed to e.goal.saving
        is Screen.RecurringEditor -> e.recurring.changed to e.recurring.saving
        Screen.SetSavings -> e.savings.changed to e.savings.saving
        Screen.AddPayment -> entry.changed to entry.saving
        // over Add payment the split goes back to the form with its parts kept; alone, it is the form
        is Screen.Split -> if (Screen.AddPayment in nav.stack.value) null else entry.changed to entry.saving
        else -> null
    }
}

/**
 * Runs [then], which leaves the screens above the first [keep] of the stack: at once when none of
 * them holds changes, else on Close and lose the changes (mockup `edit-close`). Nothing happens
 * while one of them is being saved.
 */
internal fun leave(model: AppModel, nav: Nav, keep: Int, then: () -> Unit) {
    val forms = nav.stack.value.drop(keep).mapNotNull { formOf(model, nav, it) }
    when {
        forms.any { (_, saving) -> saving } -> Unit
        forms.any { (changed, _) -> changed } -> model.editors.ask = EditorAsk.Unsaved(then)
        else -> then()
    }
}

/** Close on the screen shown: one screen back, asking first when it holds changes. */
internal fun close(model: AppModel, nav: Nav) = leave(model, nav, nav.stack.value.size - 1) { nav.back() }

/**
 * The window closing (SPEC R16): [exit] at once when nothing typed would be lost, else the question
 * Close asks, over whatever is open: a form, a receipt's review or a statement's. Run once the writes have ended; a form whose save was not
 * stored still holds its changes, so it asks too.
 */
fun closeApp(model: AppModel, nav: Nav, exit: () -> Unit) {
    val changed = nav.stack.value.any { formOf(model, nav, it)?.first == true } || model.review.value?.hasChanges == true || model.statement.value?.hasChanges == true
    if (changed) model.editors.ask = EditorAsk.Unsaved(exit) else exit()
}

/** The system's back gesture on a form: it leaves as Close does, and a question shown goes first, leaving all as it was. */
internal fun formBack(model: AppModel, nav: Nav, s: Screen): Boolean {
    val e = model.editors
    if (e.ask != null) {
        if (!e.writing) e.ask = null
        return true
    }
    val (changed, saving) = formOf(model, nav, s) ?: return false
    if (!changed && !saving) return false
    close(model, nav)
    return true
}

/** A form's Save: left once it is stored, through [stored]; a write that fails keeps what was typed and says so (SPEC R141). */
internal fun <T : Form> AppModel.save(flow: FormFlow<T>, stored: () -> Unit, write: (() -> Unit) -> Job) {
    if (flow.saving || flow.done) return
    flow.saving = true
    flow.failed = false
    var landed = false
    write { landed = true; flow.finish(); stored() }.invokeOnCompletion { flow.saving = false; if (!landed) flow.failed = true }
}

/** The ways into the editors, and what they do. */
internal class EditorSteps(private val ui: AppUi, private val d: ProfileData, private val model: AppModel, private val nav: Nav) {
    private val editors get() = model.editors

    /** Opens an editor in place of any open beside the screen shown, asking first when that one holds changes. */
    private fun open(s: Screen, start: () -> Unit) {
        val keep = nav.stack.value.dropLastWhile { it.isEditor() }.size
        leave(model, nav, keep) {
            while (nav.stack.value.size > keep) nav.back()
            editors.writeFailed = false
            start()
            nav.go(s)
        }
    }

    /** Category [id], or a new one. */
    fun category(id: String?) {
        val c = d.categories.firstOrNull { it.id == id }
        if (id == null || c != null) open(Screen.CategoryEditor(id)) { editors.category.open(c?.let { CategoryForm.of(it, ui.lang) } ?: CategoryForm()) }
    }

    /** Goal [id], or a new one. */
    fun goal(id: String?) {
        val g = d.goals.firstOrNull { it.id == id }
        if (id == null || g != null) open(Screen.GoalEditor(id)) { editors.goal.open(g?.let { GoalForm.of(it, ui.today, ui.lang) } ?: GoalForm.new(ui.today)) }
    }

    /** Recurring expense [id], or a new one, due today until a date is picked. */
    fun recurring(id: String?) {
        val e = d.recurringExpenses.firstOrNull { it.id == id }
        if (id == null || e != null) open(Screen.RecurringEditor(id)) { editors.recurring.open(e?.let { RecurringForm.of(it, ui.lang) } ?: RecurringForm(model.newId(), due = ui.today)) }
    }

    /** New category from a picker open over a form: the category made is the one picked. */
    fun categoryFromPicker() {
        editors.writeFailed = false
        editors.category.open(CategoryForm())
        nav.go(Screen.CategoryEditor(null))
    }

    /** Savings' figure, its first or a change of it. */
    fun savings() {
        editors.savings.open(SavingsForm(d.savings.amount?.let { typedAmount(it, ui.lang) } ?: ""))
        nav.go(Screen.SetSavings)
    }

    /** Leaves [s] if it is still shown, with the question about its changes, which are stored. */
    private fun stored(s: Screen) {
        if (editors.ask is EditorAsk.Unsaved) editors.ask = null
        if (nav.current == s) nav.back()
    }

    /** The category made in a picker's New category, picked in the form it was opened from. */
    private fun picked(id: String) {
        val from = nav.stack.value.dropLast(1).lastOrNull()
        stored(Screen.CategoryEditor(null))
        if (from == null || nav.current != from) return
        if (from is Screen.Pick) model.entry.entry = model.entry.entry.filed(from.part, id)
        else if (from is Screen.EditorStep) editors.recurring.form = editors.recurring.form.copy(categoryId = id)
        else return
        nav.back()
    }

    private fun leaveEditors() {
        while (nav.current.isEditor()) if (!nav.back()) break
    }

    /** A write a question or a move to the Trash asked for: [landed] once it is stored; one that fails leaves all as it was and says so. */
    fun write(landed: () -> Unit, op: (() -> Unit) -> Job) {
        if (editors.writing) return
        editors.writing = true
        editors.writeFailed = false
        var ok = false
        op { ok = true; editors.ask = null; landed() }.invokeOnCompletion { editors.writing = false; if (!ok) editors.writeFailed = true }
    }

    /** [act] for a button of the question [ask]: only while it is the one shown, so a second tap does nothing. */
    private fun answer(ask: EditorAsk, act: () -> Unit): () -> Unit = { if (editors.ask === ask) act() }

    fun trashGoal(id: String, returnSaved: Boolean) = write(::leaveEditors) { model.trashGoal(id, returnSaved, it) }
    fun trashRecurring(id: String, reverse: Boolean) = write(::leaveEditors) { model.trashRecurring(id, reverse, it) }
    private fun trashCategory(id: String, replacement: String?) = write(::leaveEditors) { model.trashCategory(id, replacement, it) }

    private fun on(flow: FormFlow<*>, save: () -> Unit, trash: (() -> Unit)?) = EditorActions(
        save, { close(model, nav) }, trash, busy = flow.saving || editors.writing, failed = flow.failed || (editors.writeFailed && editors.ask == null),
    )

    /** The editor or step [screen] shows: a task screen on the phone, a panel on the PC. What it edits gone meanwhile, it goes back. */
    @Composable
    fun Panel(screen: Screen, phone: Boolean) {
        val flow = when (screen) {
            is Screen.CategoryEditor -> editors.category
            is Screen.GoalEditor -> editors.goal
            is Screen.RecurringEditor -> editors.recurring
            else -> null
        }
        // stored while Settings stood over it: left as it shows again
        if (flow?.done == true) LaunchedEffect(screen) { if (nav.current == screen) nav.back() }
        when (screen) {
            is Screen.CategoryEditor -> if (screen.id != null && d.categories.none { it.id == screen.id }) Gone() else Category(screen, phone)
            is Screen.GoalEditor -> if (screen.id != null && d.goals.none { it.id == screen.id }) Gone() else Goal(screen, phone)
            is Screen.RecurringEditor -> if (screen.id != null && d.recurringExpenses.none { it.id == screen.id }) Gone() else Expense(screen, phone)
            is Screen.EditorStep -> Step(screen.what, phone)
            is Screen.ReplaceCategory -> if (d.categories.none { it.id == screen.id }) Gone() else ReplaceCategory(
                d, screen.id, editors.replacement, ui.today, phone, ui.lang, onPick = { editors.replacement = it },
                on = EditorActions({ editors.replacement?.let { trashCategory(screen.id, it) } }, { nav.back() }, busy = editors.writing, failed = editors.writeFailed),
            )
            else -> Unit
        }
    }

    @Composable
    private fun Gone() = LaunchedEffect(Unit) { nav.back() }

    @Composable
    private fun Category(screen: Screen.CategoryEditor, phone: Boolean) {
        val flow = editors.category
        val id = screen.id
        CategoryEditor(flow.form, id?.let { Spent.of(d, it, ui.today.ymKey()) } ?: 0, ui.today, phone, ui.lang, { flow.form = it }, on(flow,
            save = {
                flow.form.draft(d)?.let { draft ->
                    var made: String? = null
                    model.save(flow, { if (id == null) made?.let(::picked) else stored(screen) }) { done -> model.saveCategory(draft) { made = it; done() } }
                }
            },
            trash = id?.let {
                { if (freeToTrash(d, it)) trashCategory(it, null) else { editors.replacement = null; editors.writeFailed = false; nav.go(Screen.ReplaceCategory(it)) } }
            }))
    }

    @Composable
    private fun Goal(screen: Screen.GoalEditor, phone: Boolean) {
        val flow = editors.goal
        GoalEditor(flow.form, ui.today, phone, ui.lang, { flow.form = it }, { nav.go(Screen.EditorStep(EditorStepKind.GOAL_MONTH)) }, on(flow,
            save = { flow.form.draft(d, ui.today)?.let { draft -> model.save(flow, { stored(screen) }) { model.saveGoal(draft, it) } } },
            // an empty goal has no money to place: nothing to ask (SPEC R58)
            trash = d.goals.firstOrNull { it.id == screen.id }?.let { g ->
                { if (g.saved == 0L) trashGoal(g.id, false) else { editors.writeFailed = false; editors.ask = EditorAsk.TrashGoal(g.id) } }
            }))
    }

    @Composable
    private fun Expense(screen: Screen.RecurringEditor, phone: Boolean) {
        val flow = editors.recurring
        RecurringEditor(flow.form, d, ui.today, phone, ui.lang, { flow.form = it }, { nav.go(Screen.EditorStep(it)) }, on(flow,
            save = {
                if (flow.form.canSave(d)) {
                    var left: Recurring.Reconcile? = null
                    model.save(flow, { stored(screen); left?.let { editors.ask = EditorAsk.MonthDifference(it) } }) { done ->
                        model.saveRecurring(flow.form.expense(d.profileId, ui.today), new = screen.id == null) { left = it; done() }
                    }
                }
            },
            trash = d.recurringExpenses.firstOrNull { it.id == screen.id }?.let { e ->
                {
                    if (Recurring.reversalAmount(d, e, ui.today) <= 0 && d.accounts.none { it.id == e.linkedAccountId }) trashRecurring(e.id, false)
                    else { editors.writeFailed = false; editors.ask = EditorAsk.TrashRecurring(e.id) }
                }
            }))
    }

    @Composable
    private fun Step(what: EditorStepKind, phone: Boolean) {
        val s = LocalStrings.current
        val flow = editors.recurring
        val form = flow.form
        val name = form.name.trim()
        val back: () -> Unit = { nav.back() }
        val set = { f: RecurringForm -> flow.form = f; back() }
        when (what) {
            EditorStepKind.GOAL_MONTH -> GoalMonthPicker(editors.goal.form, ui.today, phone, ui.lang, { editors.goal.form = editors.goal.form.copy(end = it); back() }, back)
            EditorStepKind.CADENCE -> CadencePicker(form, phone, { set(form.copy(choice = it)) }, back)
            EditorStepKind.DUE -> DatePicker(
                form.due, ui.today, if (name.isEmpty()) null else Named.of { s.forItem(it(name)) }, phone, ui.lang, { set(form.copy(due = it)) }, back, EDITOR_PANEL,
                // a due date passed is moved forward on Save (SPEC R61), so none is offered
                range = ui.today..LocalDate(ui.today.year + 10, 12, 31), title = s.nextDue,
            )
            EditorStepKind.FIRST_DAY -> DueDayPicker(form, true, phone, { set(form.copy(days = it to form.days.second)) }, back)
            EditorStepKind.SECOND_DAY -> DueDayPicker(form, false, phone, { set(form.copy(days = form.days.first to it)) }, back)
            EditorStepKind.CATEGORY -> CategoryPicker(
                d.categories.map { CategoryChoice(it.id, it.name, Spent.of(d, it.id, ui.today.ymKey()), it.planned) }, form.categoryId,
                if (name.isEmpty()) null else Named.of { s.forItem(it(name)) }, phone, ui.lang,
                onPick = { set(form.copy(categoryId = it)) }, onNew = ::categoryFromPicker, onClose = back, width = EDITOR_PANEL,
            )
        }
    }

    /** The question asked over the screen shown, if there is one (mockups `edit-close`, `trash-goal`, `trash-recurring`, `month-difference`). */
    @Composable
    fun Ask(trashPayment: (String) -> Unit) {
        val s = LocalStrings.current
        val m = { c: Long -> MoneyText.format(c, ui.lang) }
        val month = DateText.monthName(ui.today.month.ordinal + 1, ui.lang)
        val none: () -> Unit = { editors.ask = null; editors.writeFailed = false }
        when (val ask = editors.ask) {
            null -> Unit
            is EditorAsk.Unsaved -> ConfirmDialog(s.closeWithoutSaving, s.notSavedYet, s.keepEditing, s.closeAndLose, none, answer(ask) { none(); ask.leave() })
            is EditorAsk.TrashGoal -> {
                val g = d.goals.firstOrNull { it.id == ask.id } ?: return LaunchedEffect(ask) { none() }
                ConfirmDialog(s.moveToTrashAsk(g.name), s.goalTrashBody(m(g.saved)), s.moveAndReturn(m(g.saved)), s.keepItem(g.name), answer(ask) { trashGoal(g.id, true) }, none,
                    middle = s.moveWithIts(m(g.saved)) to answer(ask) { trashGoal(g.id, false) }, enabled = !editors.writing, failed = editors.writeFailed)
            }
            is EditorAsk.TrashRecurring -> {
                val e = d.recurringExpenses.firstOrNull { it.id == ask.id } ?: return LaunchedEffect(ask) { none() }
                val held = Recurring.reversalAmount(d, e, ui.today)
                // the Loan or card it pays goes with it, and comes back with it
                val linked = d.accounts.firstOrNull { it.id == e.linkedAccountId }?.let { a ->
                    s.linkedTrash(a.name, a.balance.takeIf { it > 0 }?.let(m), a.type == AccountType.LOAN, alone = held <= 0)
                }
                if (held <= 0) {
                    if (linked == null) return LaunchedEffect(ask) { none() }
                    return ConfirmDialog(s.moveToTrashAsk(e.name), linked, s.moveToTrash, s.keepItem(e.name), answer(ask) { trashRecurring(e.id, false) }, none,
                        enabled = !editors.writing, failed = editors.writeFailed)
                }
                val back = m(held)
                // the return counts where the money was filed, whatever the expense's category is now (SPEC R66)
                val filed = Recurring.reversalCategories(d, e, ui.today).map { id -> d.categories.firstOrNull { it.id == id }?.name ?: ui.trashed[id] ?: s.uncategorised }
                ConfirmDialog(
                    s.moveToTrashAsk(e.name),
                    s.recurringTrashBody(back, DateText.dayMonth(e.dueDate, ui.lang), m(-held), s.categoryList(filed, false), month) + (linked?.let { " $it" } ?: ""),
                    s.moveAndReturn(back), s.keepItem(e.name), answer(ask) { trashRecurring(e.id, true) }, none,
                    middle = s.moveLeaveSpent(back) to answer(ask) { trashRecurring(e.id, false) }, enabled = !editors.writing, failed = editors.writeFailed,
                )
            }
            is EditorAsk.TrashPayment -> {
                val gone = sourceGone(d, ask.id, null) ?: return LaunchedEffect(ask) { none() }
                ConfirmDialog(if (gone.goal) s.goalGone else s.accountGone, sourceGoneBody(gone, s, ui.lang), s.moveToTrash, s.keepThePayment, answer(ask) { none(); trashPayment(ask.id) }, none)
            }
            is EditorAsk.MonthDifference -> {
                val c = ask.change
                val e = d.recurringExpenses.firstOrNull { it.id == c.expenseId } ?: return LaunchedEffect(ask) { none() }
                val more = c.delta > 0
                val amount = m(if (more) c.delta else -c.delta)
                ConfirmDialog(
                    s.changeMonthToo(month), s.monthDifference(month, e.name, amount, more, c.dates.map { DateText.dayMonth(it, ui.lang) }),
                    if (more) s.takeFromSavings(amount) else s.returnToSavings(amount), s.leaveAsItIs(month),
                    answer(ask) { write({}) { model.applyDifference(c, it) } }, none, enabled = !editors.writing, failed = editors.writeFailed,
                )
            }
        }
    }
}
