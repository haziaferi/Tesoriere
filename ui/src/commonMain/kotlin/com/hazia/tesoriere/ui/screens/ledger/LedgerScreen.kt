package com.hazia.tesoriere.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import kotlinx.datetime.LocalDate

/**
 * What the Ledger's buttons do: [add] a payment, [open] an entry (on the PC, it fills the detail
 * column), and [split] or [edit] the payment shown there.
 */
data class LedgerActions(
    val add: () -> Unit,
    val open: (String) -> Unit,
    val split: (String) -> Unit,
    val edit: (String) -> Unit,
    val nav: PlaceNav,
)

/**
 * The Ledger (SPEC R16, mockup `ledger`): the month's entries by day, newest first, a receipt paired
 * with its bank row as one line (R38). On the PC, the entry picked shows beside the list with its
 * parts, Split and Edit. Search waits for the second set of mockups (phase 2 plan, Task 5).
 */
@Composable
fun LedgerScreen(d: ProfileData, lines: List<LedgerLine>, selected: String?, today: LocalDate, phone: Boolean, lang: Lang, on: LedgerActions) {
    val s = LocalStrings.current
    val month = DateText.month(today.ymKey(), lang)
    val add: @Composable () -> Unit = { PrimaryAction(s.addPayment, true, onClick = on.add) }
    if (phone) {
        PhoneFrame(s.ledger, month, null, emptyList(), Place.LEDGER, on.nav.onPlace, null, add) {
            Entries(d, lines, null, today, lang, on.open)
        }
    } else {
        PcFrame(s.ledger, month, { add() }, Place.LEDGER, on.nav.onPlace, on.nav.onSettings) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface)) {
                    Entries(d, lines, selected, today, lang, on.open)
                }
                Column(Modifier.width(400.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 16.dp)) {
                    selected?.let { id -> d.payments.firstOrNull { it.id == id } }?.let { p ->
                        val source = if (p.source == PaymentSource.Savings) s.dot(DateText.dayLong(p.date, lang, today.year), s.fromSavingsSource)
                        else DateText.dayLong(p.date, lang, today.year)
                        MoneyPanel(source, MoneyText.format(p.total, lang), null, Modifier.padding(horizontal = 16.dp), title = p.payee)
                        SectionHead(s.parts)
                        p.parts.forEach { part ->
                            FigureRow(categoryName(d, part.categoryId, s), MoneyText.format(part.amount, lang), strong = part.categoryId == null)
                        }
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton(s.split) { on.split(p.id) }
                            SecondaryButton(s.edit) { on.edit(p.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Entries(d: ProfileData, lines: List<LedgerLine>, selected: String?, today: LocalDate, lang: Lang, open: (String) -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val days = lines.groupBy { it.date }
    LazyColumn(Modifier.fillMaxSize()) {
        days.forEach { (day, rows) ->
            item(key = "day-$day") { SectionHead(DateText.dayLong(day, lang, today.year)) }
            items(rows, key = { it.id }) { line ->
                EntryRow(
                    ledgerTitle(line, d, s), ledgerDetail(line.detail, d, s), MoneyText.format(line.amount, lang, signed = true),
                    if (line.id == selected) Modifier.background(p.selected) else Modifier,
                ) { open(line.id) }
            }
        }
    }
}
