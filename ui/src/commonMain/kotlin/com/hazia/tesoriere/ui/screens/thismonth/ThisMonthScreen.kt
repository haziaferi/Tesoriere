package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.receipts.Refusal
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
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
import androidx.compose.ui.draw.clip
import com.hazia.tesoriere.ui.screens.ledger.entryDay
import com.hazia.tesoriere.ui.theme.TesoriereShapes

/**
 * What This month's buttons do: review the receipts, import a statement, add a payment, open
 * Settings or a category; [choose] the receipt folder (Choose, Choose again) and show the files
 * not taken, [refused].
 */
data class ThisMonthActions(
    val review: () -> Unit,
    val import: () -> Unit,
    val add: () -> Unit,
    val settings: () -> Unit,
    val category: (String) -> Unit,
    val nav: PlaceNav,
    val choose: () -> Unit = {},
    val refused: () -> Unit = {},
    /** Savings given its first figure, or changed (SPEC R49, R52). */
    val setSavings: () -> Unit = {},
    /** One of the latest entries, a payment, opened in the Ledger (the PC's column). */
    val entry: (String) -> Unit = {},
    /** A statement is being read: Review and Import are off meanwhile, so no receipt is recorded under its review. */
    val busy: Boolean = false,
)

/**
 * This month (SPEC R16, mockup `this-month`). On the phone, one column: Savings, the receipts and
 * the statement, then spent against plan; Settings in the header. On the PC, Savings, the inbox
 * and the latest entries on the left, spent against plan on the right; a [panel], the files not
 * taken or Savings' first figure, stands beside them (mockups `receipts-refused`, `set-savings`);
 * with [panelAction] it carries the screen's one action.
 */
@Composable
fun ThisMonthScreen(s: ThisMonthState, phone: Boolean, lang: Lang, on: ThisMonthActions, panel: (@Composable () -> Unit)? = null, panelAction: Boolean = false, failed: Boolean = false) {
    val w = LocalStrings.current
    val month = DateText.month(s.month, lang)
    val add: @Composable () -> Unit = { PrimaryAction(w.addPayment, true, onClick = on.add) }
    if (phone) {
        PhoneFrame(w.thisMonth, month, null, listOf(HeaderAction(w.settings, "settings", on.settings)), Place.THIS_MONTH, on.nav.onPlace, null, add) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Savings(s, lang, on)
                Inbox(s, lang, on)
                if (failed) SaveFailedRow()
                SpentAgainstPlan(s, lang, on.category)
            }
        }
    } else {
        PcFrame(w.thisMonth, month, { if (!panelAction) add() }, Place.THIS_MONTH, on.nav.onPlace, on.nav.onSettings) {
            PcCols {
                // with the panel beside them the two columns share what is left (mockup `receipts-refused`)
                Column((if (panel == null) Modifier.width(400.dp) else Modifier.weight(1f)).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Savings(s, lang, on)
                    Inbox(s, lang, on)
                    if (failed) SaveFailedRow()
                    Recent(s.recent, lang, on.entry)
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                    SpentAgainstPlan(s, lang, on.category)
                }
                panel?.invoke()
            }
        }
    }
}

@Composable
private fun Savings(s: ThisMonthState, lang: Lang, on: ThisMonthActions) {
    val w = LocalStrings.current
    val m = { c: Long -> MoneyText.format(c, lang) }
    // unset is not zero (SPEC R49): no figure, and the way to give it one (mockup `this-month-empty`)
    if (s.savings == null) {
        val p = LocalPalette.current
        Column(Modifier.padding(16.dp).fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface).padding(16.dp)) {
            Txt(w.savings, TesoriereType.small, p.secondary)
            Txt(w.notSetYet, TesoriereType.title)
            SecondaryButton(w.setSavings, Modifier.padding(top = 12.dp), on.setSavings)
        }
        return
    }
    MoneyPanel(w.savings, m(s.savings), w.savingsLine(m(s.heldInGoals), s.goalCount, s.coverageDays).ifEmpty { null },
        Modifier.padding(16.dp)) {
        QuietButton(w.changeSavings, Modifier.padding(top = 4.dp).offset(x = (-8).dp).testTag("change-savings"), on.setSavings)
    }
}

@Composable
private fun Inbox(s: ThisMonthState, lang: Lang, on: ThisMonthActions) {
    val w = LocalStrings.current
    when (val r = s.receipts) {
        ReceiptsRow.Hidden -> Unit
        // not counted yet: the section's name alone, no count and no button
        ReceiptsRow.NotScanned -> InboxRow(w.chatelaineReceipts, null, null) {}
        ReceiptsRow.NoFolder -> InboxRow(w.chatelaineReceipts, w.noReceiptFolderChosen, w.choose, onClick = on.choose)
        is ReceiptsRow.Unreachable -> InboxRow(w.receiptFolderNotFound, w.folderGone(r.folder), w.chooseAgain, onClick = on.choose)
        is ReceiptsRow.Counted -> {
            val year = s.month.substringBefore('-').toIntOrNull()
            val last = r.last?.let { d ->
                val day = DateText.dayMonth(d, lang)
                w.fromChatelaineLast(if (d.year == year) day else w.dayAndYear(day, d.year))
            }
            // nothing waiting: nothing to review (mockup `this-month-quiet`)
            InboxRow(w.receiptsWaiting(r.waiting), last, if (r.waiting > 0) w.review else null, enabled = !on.busy, onClick = on.review)
            if (r.refused > 0) InboxRow(w.filesNotTakenCount(r.refused), w.filesStayInFolder, w.show, onClick = on.refused)
        }
    }
    InboxRow(w.bankStatement, s.lastStatementMonth?.let { ym -> monthStart(ym)?.let { w.lastImportedFor(DateText.monthName(it.month.ordinal + 1, lang)) } },
        w.import, enabled = !on.busy, onClick = on.import)
}

@Composable
private fun InboxRow(title: String, line: String?, button: String?, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, TesoriereType.strong)
            if (line != null) Txt(line, TesoriereType.small, LocalPalette.current.secondary)
        }
        if (button != null) SecondaryButton(button, enabled, onClick = onClick)
    }
}

/**
 * The files of the receipt folder not taken, each with its reason (SPEC R30, mockup
 * `receipts-refused`): on the phone a task screen, on the PC a panel beside This month.
 */
@Composable
fun ReceiptsRefused(refused: List<Pair<String, Refusal>>, phone: Boolean, onClose: () -> Unit) {
    val w = LocalStrings.current
    val p = LocalPalette.current
    PickerFrame(w.filesNotTaken, w.folderFiles(refused.size), phone, onClose, width = 400.dp) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) { Txt(w.filesNotTakenNote, TesoriereType.small, p.secondary) }
        refused.forEach { (name, why) ->
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Txt(name, TesoriereType.strong)
                Txt(refusalText(why, w), TesoriereType.small, p.secondary)
            }
        }
    }
}

/** The month's categories, each opening its detail; with none yet, where to add them. */
@Composable
internal fun SpentAgainstPlan(s: ThisMonthState, lang: Lang, onCategory: (String) -> Unit) {
    val w = LocalStrings.current
    if (s.categories.isEmpty()) {
        SectionHead(w.spentAgainstPlan)
        Txt(w.noCategoriesYet, TesoriereType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        return
    }
    SectionHead(w.spentAgainstPlan, w.amountOf(MoneyText.format(s.spentTotal, lang), MoneyText.format(s.plannedTotal, lang)))
    s.categories.forEach { c -> SpentRow(c.name, c.spent, c.planned, lang) { onCategory(c.id) } }
}

@Composable
private fun Recent(lines: List<LedgerLine>, lang: Lang, onEntry: (String) -> Unit) {
    val w = LocalStrings.current
    SectionHead(w.latestInLedger)
    lines.forEach { l ->
        EntryRow(ledgerTitle(l, w), entryDay(l, l.date, w, lang), MoneyText.format(l.amount, lang, signed = true),
            onClick = if (l.isPayment) ({ onEntry(l.id) }) else null)
    }
}
