package com.hazia.tesoriere.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import kotlinx.datetime.LocalDate

/**
 * What the Ledger's buttons do: [add] a payment, [open] one (on the PC, it fills the detail
 * column), [search] every month, and what can be done with the payment shown, [payment].
 */
data class LedgerActions(
    val add: () -> Unit,
    val open: (String) -> Unit,
    val search: () -> Unit,
    val payment: PaymentActions,
    val nav: PlaceNav,
)

/**
 * The Ledger (SPEC R16, mockup `ledger`): the month's entries by day, newest first, a receipt paired
 * with its bank row as one line (R38). On the PC, the entry picked shows beside the list with its
 * parts and what can be done with it.
 */
@Composable
fun LedgerScreen(d: ProfileData, lines: List<LedgerLine>, selected: String?, today: LocalDate, phone: Boolean, lang: Lang, on: LedgerActions) {
    val s = LocalStrings.current
    val month = DateText.month(today.ymKey(), lang)
    val add: @Composable () -> Unit = { PrimaryAction(s.addPayment, true, onClick = on.add) }
    if (phone) {
        PhoneFrame(s.ledger, month, null, listOf(HeaderAction(s.search, "search", on.search)), Place.LEDGER, on.nav.onPlace, null, add) {
            Entries(d, lines, null, today, lang, on.open)
        }
    } else {
        PcFrame(s.ledger, month, { QuietButton(s.search, Modifier.testTag("search"), on.search); add() }, Place.LEDGER, on.nav.onPlace, on.nav.onSettings) {
            PcCols {
                Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface)) {
                    Entries(d, lines, selected, today, lang, on.open)
                }
                Column(Modifier.width(400.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    d.payments.firstOrNull { it.id == selected }?.let { PaymentBody(d, it, today, lang, on.payment) }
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
                    ledgerTitle(line, s), ledgerDetail(line.detail, d, s), MoneyText.format(line.amount, lang, signed = true),
                    if (line.id == selected) Modifier.semantics { this.selected = true }.background(p.selected) else Modifier,
                    if (line.isPayment) ({ open(line.id) }) else null,
                )
            }
        }
    }
}
