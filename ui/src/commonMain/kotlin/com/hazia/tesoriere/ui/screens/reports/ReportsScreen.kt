package com.hazia.tesoriere.ui.screens.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/** What Reports' buttons do: change the month, through the month picker. */
data class ReportsActions(val changeMonth: () -> Unit, val nav: PlaceNav)

/**
 * Reports (SPEC R16, mockup `reports`): coverage and age of money, the month's spending as labelled
 * bars in the one bar colour with no legend (R16 Charts, R10), and income against expenses by
 * month. The phone has no action: its spot stays, empty. On the PC the month picker opens as [panel],
 * and Change month steps aside while it is open.
 */
@Composable
fun ReportsScreen(s: ReportsState, today: LocalDate, phone: Boolean, lang: Lang, on: ReportsActions, panel: (@Composable () -> Unit)? = null) {
    val w = LocalStrings.current
    val month = DateText.month(s.ym, lang)
    if (phone) {
        PhoneFrame(w.reports, month, null, listOf(HeaderAction(w.changeMonth, "change-month", on.changeMonth)), Place.REPORTS, on.nav.onPlace, null, null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Figures(s)
                Spending(s, lang)
                IncomeExpenses(s, today, lang)
            }
        }
    } else {
        PcFrame(w.reports, month, { if (panel == null) QuietButton(w.changeMonth, onClick = on.changeMonth) }, Place.REPORTS, on.nav.onPlace, on.nav.onSettings) {
            PcCols {
                Column(Modifier.weight(1f).background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) { Spending(s, lang) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Figures(s)
                    IncomeExpenses(s, today, lang)
                }
                panel?.invoke()
            }
        }
    }
}

@Composable
private fun Figures(s: ReportsState) {
    val w = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // no answer while Savings is unset or there is too little history (R98)
        Figure(w.coverage, s.coverageDays?.let(w::days) ?: w.notYet, if (s.coverageDays == null) w.coverageNotYet else w.ofSavingsAtRecentSpending, Modifier.weight(1f))
        Figure(w.ageOfMoney, w.days(s.ageOfMoney), w.ageOfMoneyLine(s.ageOfMoneyThreeMonthsAgo), Modifier.weight(1f))
    }
}

@Composable
private fun Figure(label: String, figure: String, line: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.background(p.surface).padding(12.dp)) {
        Txt(label, TesoriereType.small, p.secondary)
        Txt(figure, TesoriereType.title)
        Txt(line, TesoriereType.small, p.secondary)
    }
}

@Composable
private fun Spending(s: ReportsState, lang: Lang) {
    val w = LocalStrings.current
    val p = LocalPalette.current
    val monthName = DateText.monthName(s.ym.substringAfter('-').toInt(), lang)
    SectionHead(w.spendingIn(monthName), MoneyText.format(s.spendingTotal, lang))
    val top = s.spending.maxOfOrNull { it.amount }?.takeIf { it > 0 } ?: 1L
    s.spending.forEachIndexed { i, line ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Line2({ Txt(line.name ?: w.uncategorised) }, { Txt(MoneyText.format(line.amount, lang), align = TextAlign.End) })
            // one bar colour, no track, labelled above: no legend (SPEC R16 Charts)
            val share = (line.amount.coerceAtLeast(0).toFloat() / top).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(16.dp).testTag("spend-bar-$i")) {
                drawRect(p.bar, size = Size(size.width * share, size.height))
            }
        }
    }
}

@Composable
private fun IncomeExpenses(s: ReportsState, today: LocalDate, lang: Lang) {
    if (s.incomeExpenses.isEmpty()) return
    val w = LocalStrings.current
    SectionHead(w.incomeAndExpenses)
    s.incomeExpenses.forEach { pt ->
        val name = DateText.monthName(pt.month.month.ordinal + 1, lang)
        val label = if (pt.month.ymKey() == today.ymKey()) w.monthSoFar(name) else name
        FigureRow(label, MoneyText.format(pt.income, lang, signed = true) + " / " + MoneyText.format(-pt.expenses, lang))
    }
}
