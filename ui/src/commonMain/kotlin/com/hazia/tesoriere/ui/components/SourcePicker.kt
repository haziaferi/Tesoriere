package com.hazia.tesoriere.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText

/** A Goal to pay from, with what it holds. */
data class GoalChoice(val id: String, val name: String, val saved: Money)

/**
 * Where the money comes from (SPEC R16, R22, mockup `pick-source`): Savings with what it holds, if set,
 * then the Goals with what each has saved; a tap picks and closes. Accounts wait for phase 2b.
 * [amount] names the payment's amount in the line, when one is typed.
 */
@Composable
fun SourcePicker(
    savings: Money?,
    goals: List<GoalChoice>,
    current: PaymentSource,
    amount: Money?,
    phone: Boolean,
    lang: Lang,
    onPick: (PaymentSource) -> Unit,
    onClose: () -> Unit,
    width: Dp = 420.dp,
) {
    val s = LocalStrings.current
    PickerFrame(s.from, amount?.let { s.comesFrom(MoneyText.format(it, lang)) }, phone, onClose, width = width) {
        // Savings not yet set shows no figure (SPEC R49)
        PickRow(s.savings, savings?.let { MoneyText.format(it, lang) }, current == PaymentSource.Savings) { onPick(PaymentSource.Savings) }
        if (goals.isNotEmpty()) SectionHead(s.goals)
        goals.forEach { g ->
            val source = PaymentSource.Goal(g.id)
            PickRow(g.name, s.goalSaved(MoneyText.format(g.saved, lang)), current == source) { onPick(source) }
        }
    }
}
