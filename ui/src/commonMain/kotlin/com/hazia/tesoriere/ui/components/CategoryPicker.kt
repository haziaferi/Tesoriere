package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText

/** A category to pick, with its spent this month against its plan. */
data class CategoryChoice(val id: String, val name: String, val spent: Money, val plan: Money)

/**
 * The category picker (SPEC R16, mockup `pick-category`): New category at the top, then each
 * category with `€212.40 of €300.00 this month`, the current one selected; a tap picks and closes.
 * New category opens the category editor, which comes with phase 2's Task 17b. The receipt review's
 * pickers (mockups `move-line`, `link-category`, `file-difference`) give their own [title] and a
 * [note] over the list, and no New category ([onNew] null): a review keeps nothing until it is recorded.
 */
@Composable
fun CategoryPicker(
    choices: List<CategoryChoice>,
    current: String?,
    line: CharSequence?,
    phone: Boolean,
    lang: Lang,
    onPick: (String) -> Unit,
    onNew: (() -> Unit)?,
    onClose: () -> Unit,
    width: Dp = 420.dp,
    title: CharSequence? = null,
    note: String? = null,
    /** More choices after the categories, as the Goals a statement row can be moved into (SPEC R107; mockup `pick-target`). */
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val s = LocalStrings.current
    PickerFrame(title ?: s.category, line, phone, onClose, width = width) {
        if (note != null) NoteRow(note)
        if (onNew != null) ButtonRow(s.newCategory, onClick = onNew)
        choices.forEach { c ->
            PickRow(c.name, s.spentThisMonth(MoneyText.format(c.spent, lang), MoneyText.format(c.plan, lang)), c.id == current) { onPick(c.id) }
        }
        extra?.invoke(this)
    }
}
