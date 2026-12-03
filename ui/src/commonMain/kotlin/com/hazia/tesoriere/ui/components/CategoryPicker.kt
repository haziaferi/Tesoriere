package com.hazia.tesoriere.ui.components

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
 * New category opens the category editor, which comes with phase 2's Task 17b.
 */
@Composable
fun CategoryPicker(
    choices: List<CategoryChoice>,
    current: String?,
    line: String?,
    phone: Boolean,
    lang: Lang,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    onClose: () -> Unit,
    width: Dp = 420.dp,
) {
    val s = LocalStrings.current
    PickerFrame(s.category, line, phone, onClose, width = width) {
        ButtonRow(s.newCategory, onClick = onNew)
        choices.forEach { c ->
            PickRow(c.name, s.spentThisMonth(MoneyText.format(c.spent, lang), MoneyText.format(c.plan, lang)), c.id == current) { onPick(c.id) }
        }
    }
}
