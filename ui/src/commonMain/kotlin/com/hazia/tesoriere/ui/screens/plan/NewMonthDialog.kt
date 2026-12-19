package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.runtime.Composable
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.engine.plusMonthsClamped
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import kotlinx.datetime.LocalDate

/** The month about to be started, by its 1st, and the recurring expenses due that day, by name and amount. */
data class NewMonthState(val first: LocalDate, val due: List<Pair<String, Money>>)

fun newMonthState(d: ProfileData, ym: String): NewMonthState {
    val first = requireNotNull(monthStart(ym)) { "no month: $ym" }
    return NewMonthState(first, d.recurringExpenses.filter { it.finishedAt == null && it.dueDate == first }.map { it.name to it.amount })
}

/** Start month asks first (SPEC R70, mockup `new-month`): a dialog over Plan; Not yet changes nothing. */
@Composable
fun NewMonthDialog(s: NewMonthState, lang: Lang, onStart: () -> Unit, onNotYet: () -> Unit, enabled: Boolean = true, failed: Boolean = false) {
    val w = LocalStrings.current
    val name = { d: LocalDate -> DateText.monthName(d.month.ordinal + 1, lang) }
    val month = name(s.first)
    ConfirmDialog(
        w.startMonthAsk(month),
        w.newMonthBody(name(s.first.plusMonthsClamped(-1, 1)), month, MoneyText.format(0, lang), s.due.map { (n, a) -> "$n, ${MoneyText.format(a, lang)}" }),
        w.startMonth(month), w.notYet, onStart, onNotYet, enabled = enabled, failed = failed,
    )
}
