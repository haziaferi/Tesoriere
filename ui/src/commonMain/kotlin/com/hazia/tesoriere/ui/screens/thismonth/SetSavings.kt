package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.screens.entry.Labelled
import com.hazia.tesoriere.ui.screens.entry.SaveFailedRow
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * Savings given its first figure (SPEC R49, R52, mockup `set-savings`): a task screen on the phone,
 * a panel beside This month on the PC. It may be below zero; the action names the amount typed and
 * is off while there is none.
 */
@Composable
fun SetSavings(text: String, onText: (String) -> Unit, phone: Boolean, lang: Lang, onSet: (Money) -> Unit, onClose: () -> Unit, saving: Boolean = false, failed: Boolean = false) {
    val s = LocalStrings.current
    val amount = StatementImport.amount(text)
    PickerFrame(s.savings, s.notSetYet, phone, onClose, width = 400.dp, action = {
        PrimaryAction(if (amount == null) s.setSavings else s.setSavingsTo(MoneyText.format(amount, lang)), amount != null && !saving, Modifier.testTag("set-savings")) {
            amount?.let(onSet)
        }
    }) {
        if (failed) SaveFailedRow()
        Labelled(s.savings) { AmountEntry(text, lang, onText, Modifier.fillMaxWidth().testTag("amount"), large = true) }
        Txt(s.setSavingsNote, TesoriereType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}
