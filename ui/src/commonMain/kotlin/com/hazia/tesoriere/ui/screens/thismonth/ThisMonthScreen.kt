package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.SpentRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.ledger.LedgerLine
import com.hazia.tesoriere.ui.screens.ledger.ledgerTitle
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/** What This month's buttons do: review the receipts, import a statement, add a payment, open Settings or a category. */
data class ThisMonthActions(
    val review: () -> Unit,
    val import: () -> Unit,
    val add: () -> Unit,
    val settings: () -> Unit,
    val category: (String) -> Unit,
    val nav: PlaceNav,
)

/**
 * This month (SPEC R16, mockup `this-month`). On the phone, one column: Savings, the receipts and
 * the statement, then spent against plan; Settings in the header. On the PC, Savings, the inbox
 * and the latest entries on the left, spent against plan on the right.
 */
@Composable
fun ThisMonthScreen(s: ThisMonthState, phone: Boolean, lang: Lang, on: ThisMonthActions) {
    val w = LocalStrings.current
    val month = DateText.month(s.month, lang)
    val add: @Composable () -> Unit = { PrimaryAction(w.addPayment, true, onClick = on.add) }
    if (phone) {
        PhoneFrame(w.thisMonth, month, null, listOf(HeaderAction(w.settings, "settings", on.settings)), Place.THIS_MONTH, on.nav.onPlace, null, add) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Savings(s, lang)
                Inbox(s, lang, on)
                Spent(s, lang, on)
            }
        }
    } else {
        PcFrame(w.thisMonth, month, { add() }, Place.THIS_MONTH, on.nav.onPlace, on.nav.onSettings) {
            PcCols {
                Column(Modifier.width(400.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Savings(s, lang)
                    Inbox(s, lang, on)
                    Recent(s.recent, lang)
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                    Spent(s, lang, on)
                }
            }
        }
    }
}

@Composable
private fun Savings(s: ThisMonthState, lang: Lang) {
    val w = LocalStrings.current
    val m = { c: Long -> MoneyText.format(c, lang) }
    // Savings unset (SPEC R49) shows no figure: how it reads waits for the second set of mockups (Task 5)
    MoneyPanel(w.savings, s.savings?.let(m) ?: "", w.savingsLine(m(s.heldInGoals), s.goalCount, s.coverageDays).ifEmpty { null },
        Modifier.padding(16.dp))
}

@Composable
private fun Inbox(s: ThisMonthState, lang: Lang, on: ThisMonthActions) {
    val w = LocalStrings.current
    InboxRow(w.receiptsWaiting(s.receiptsWaiting), s.lastReceiptDate?.let { w.fromChatelaineLast(DateText.dayMonth(it, lang)) }, w.review, on.review)
    InboxRow(w.bankStatement, s.lastStatementMonth?.let { ym -> monthStart(ym)?.let { w.lastImportedFor(DateText.monthName(it.month.ordinal + 1, lang)) } },
        w.import, on.import)
}

@Composable
private fun InboxRow(title: String, line: String?, button: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, TesoriereType.strong)
            if (line != null) Txt(line, TesoriereType.small, LocalPalette.current.secondary)
        }
        SecondaryButton(button, onClick = onClick)
    }
}

@Composable
private fun Spent(s: ThisMonthState, lang: Lang, on: ThisMonthActions) {
    val w = LocalStrings.current
    SectionHead(w.spentAgainstPlan, w.amountOf(MoneyText.format(s.spentTotal, lang), MoneyText.format(s.plannedTotal, lang)))
    s.categories.forEach { c -> SpentRow(c.name, c.spent, c.planned, lang) { on.category(c.id) } }
}

@Composable
private fun Recent(lines: List<LedgerLine>, lang: Lang) {
    val w = LocalStrings.current
    SectionHead(w.latestInLedger)
    lines.forEach { l ->
        val day = DateText.dayShort(l.date, lang)
        val line = when {
            l.detail.receipt && l.detail.bank -> w.dot(day, w.receiptAndBank)
            l.detail.receipt -> w.dot(day, w.receiptWord)
            else -> day
        }
        // the entry's own screen on the PC is the Ledger's detail; opening it from here waits for Task 5's entry detail
        EntryRow(ledgerTitle(l, w), line, MoneyText.format(l.amount, lang, signed = true)) {}
    }
}
