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
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * Savings given its first figure (SPEC R49, mockup `set-savings`) or changed from [now] (R52, mockup
 * `change-savings`), the note naming the correction it logs: a task screen on the phone, a panel
 * beside This month on the PC. It may be below zero; the action names the amount typed and is off
 * while there is none.
 */
@Composable
fun SetSavings(text: String, onText: (String) -> Unit, phone: Boolean, lang: Lang, onSet: (Money) -> Unit, onClose: () -> Unit, saving: Boolean = false, failed: Boolean = false, now: Money? = null) {
    val s = LocalStrings.current
    val amount = StatementImport.amount(text)
    val correction = if (now == null || amount == null) 0 else amount - now
    PickerFrame(s.savings, if (now == null) s.notSetYet else s.savingsNow(MoneyText.format(now, lang)), phone, onClose, width = 400.dp, action = {
        PrimaryAction(if (amount == null) s.setSavings else s.setSavingsTo(MoneyText.format(amount, lang)), amount != null && !saving, Modifier.testTag("set-savings")) {
            amount?.let(onSet)
        }
    }) {
        if (failed) SaveFailedRow()
        Labelled(s.savings) { AmountEntry(text, lang, onText, Modifier.fillMaxWidth().testTag("amount"), large = true) }
        Txt(if (correction == 0L) s.setSavingsNote else s.savingsCorrection(MoneyText.format(correction, lang, signed = true)), TesoriereType.small, LocalPalette.current.secondary, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}
