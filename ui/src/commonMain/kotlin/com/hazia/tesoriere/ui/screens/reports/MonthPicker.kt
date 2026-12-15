package com.hazia.tesoriere.ui.screens.reports

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.Reports
import com.hazia.tesoriere.engine.firstOfMonth
import com.hazia.tesoriere.engine.firstOfNextMonth
import com.hazia.tesoriere.engine.minusDays
import com.hazia.tesoriere.engine.plusMonthsClamped
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import kotlinx.datetime.LocalDate

/** A month the reports can show, with what was spent in it. */
data class MonthChoice(val ym: String, val spent: Money)

/**
 * The months to pick from, this one first, back to the first payment's: each with the spending its
 * report totals (SPEC R99). With no payment, this month alone.
 */
fun monthChoices(d: ProfileData, today: LocalDate, trashed: Set<String>): List<MonthChoice> {
    val now = today.firstOfMonth()
    val first = d.payments.minOfOrNull { it.date }?.firstOfMonth()?.takeIf { it < now } ?: now
    return generateSequence(now) { it.plusMonthsClamped(-1, 1) }.takeWhile { it >= first }.map { m ->
        val asOf = if (m == now) today else m.firstOfNextMonth().minusDays(1)
        MonthChoice(m.ymKey(), Reports.spendingComposition(d, asOf, trashed).net)
    }.toList()
}

/** The reports' month picker (SPEC R16 Pickers on the phone, mockup `pick-month`): a tap picks and closes; on the PC a panel beside Reports. */
@Composable
fun MonthPicker(choices: List<MonthChoice>, current: String, thisMonth: String, phone: Boolean, lang: Lang, onPick: (String) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.monthTitle, s.forTheReports, phone, onClose, width = 340.dp) {
        choices.forEach { c ->
            val name = DateText.month(c.ym, lang)
            PickRow(if (c.ym == thisMonth) s.monthSoFar(name) else name, s.amountSpent(MoneyText.format(c.spent, lang)), c.ym == current) { onPick(c.ym) }
        }
    }
}
