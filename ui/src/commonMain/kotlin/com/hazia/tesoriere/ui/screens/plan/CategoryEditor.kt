package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.CategoryEditing
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.NoteRow
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.TextEntry
import com.hazia.tesoriere.ui.components.ruleAbove
import com.hazia.tesoriere.ui.state.CategoryForm
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.text.Strings
import kotlinx.datetime.LocalDate

/** The width of Plan's editors and their pickers on the PC. */
val EDITOR_PANEL: Dp = 400.dp

/** What every editor's frame does: [save] it, [close] it, and [trash] what it changes, null for a new one; off while [busy], [failed] when the last write was not stored. */
data class EditorActions(
    val save: () -> Unit, val close: () -> Unit, val trash: (() -> Unit)? = null, val busy: Boolean = false, val failed: Boolean = false,
)

/** `Save Groceries`; `Save` alone while nothing is named. */
@Composable
internal fun SaveNamed(name: String, enabled: Boolean, on: EditorActions) {
    val s = LocalStrings.current
    PrimaryAction(if (name.isBlank()) s.save else s.saveNamed(name.trim()), enabled && !on.busy, Modifier.testTag("save"), on.save)
}

/** Move to the Trash at the foot of an editor. */
@Composable
internal fun TrashRow(on: EditorActions) {
    val trash = on.trash ?: return
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).ruleAbove().padding(horizontal = 8.dp, vertical = 8.dp)) {
        QuietButton(LocalStrings.current.moveToTrash, !on.busy, Modifier.testTag("trash"), trash)
    }
}

/** Two fields side by side, as the PC's editors place a pair of figures. */
@Composable
internal fun SideBySide(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) { first() }
        Box(Modifier.weight(1f)) { second() }
    }
}

/**
 * A category's name and monthly plan (SPEC R59, mockups `edit-category`, `new-category`): a task
 * screen on the phone, a panel on the PC. [spent] is what [month] has spent in it.
 */
@Composable
fun CategoryEditor(form: CategoryForm, spent: Money, month: LocalDate, phone: Boolean, lang: Lang, onForm: (CategoryForm) -> Unit, on: EditorActions) {
    val s = LocalStrings.current
    val line = if (form.id == null) null else s.spentIn(DateText.monthName(month.month.ordinal + 1, lang), MoneyText.format(spent, lang))
    PickerFrame(if (form.id == null) s.newCategory else s.category, line, phone, on.close, { SaveNamed(form.name, form.canSave, on) }, EDITOR_PANEL, on.failed) {
        Labelled(s.name) { TextEntry(form.name, { onForm(form.copy(name = it)) }, password = false, tag = "name") }
        Labelled(s.planPerMonth) { AmountEntry(form.planText, lang, { onForm(form.copy(planText = it)) }, Modifier.fillMaxWidth().testTag("plan"), plain = true) }
        TrashRow(on)
    }
}

/**
 * The recurring expense a category alone holds, with what it asks a month, when one is all that
 * files under [id] and its month is a plain figure; null when there is more, or an Account does.
 */
fun soleExpense(d: ProfileData, id: String, today: LocalDate): Pair<String, Money>? {
    if (d.accounts.any { it.payoffCategoryId == id || it.feesCategoryId == id || it.loanCategoryId == id }) return null
    val e = d.recurringExpenses.filter { it.categoryId == id }.singleOrNull()?.takeIf { it.finishedAt == null } ?: return null
    return monthlyFigure(e, today)?.let { e.name to it }
}

/**
 * The category that takes the place of [id] before it goes to the Trash (SPEC R123, mockups
 * `trash-category`, `trash-category-many`): a tap picks, the button moves. With no other category
 * it says one is needed first (mockup `trash-category-only`).
 */
@Composable
fun ReplaceCategory(d: ProfileData, id: String, picked: String?, today: LocalDate, phone: Boolean, lang: Lang, onPick: (String) -> Unit, on: EditorActions) {
    val s = LocalStrings.current
    val name = d.categories.firstOrNull { it.id == id }?.name ?: return
    val sole = soleExpense(d, id, today)
    val others = d.categories.filter { it.id != id }
    PickerFrame(
        s.anotherCategory, Named.of { n -> s.beforeTrash(n(name), sole?.let { n(it.first) }) }, phone, on.close,
        { PrimaryAction(s.moveNamedToTrash(name), others.any { it.id == picked } && !on.busy, Modifier.testTag("trash"), on.save) }, EDITOR_PANEL, on.failed,
    ) {
        NoteRow(if (others.isEmpty()) s.onlyCategory(name) else s.categoryTrashNote(name, sole?.first, sole?.let { MoneyText.format(it.second, lang) }))
        others.forEach { c ->
            PickRow(c.name, spentLine(s, Spent.of(d, c.id, today.ymKey()), c.planned, today, lang), c.id == picked) { onPick(c.id) }
        }
    }
}

private fun spentLine(s: Strings, spent: Money, plan: Money, today: LocalDate, lang: Lang) =
    s.spentOfIn(MoneyText.format(spent, lang), MoneyText.format(plan, lang), DateText.monthName(today.month.ordinal + 1, lang))

/** Whether [id] can go to the Trash at once, nothing else filing under it (SPEC R123). */
fun freeToTrash(d: ProfileData, id: String): Boolean = !CategoryEditing.inUse(d, id)
