package com.hazia.tesoriere.ui.screens.thismonth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.Ledger
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.SpentFigure
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.ledger.LedgerLine
import com.hazia.tesoriere.ui.screens.ledger.entryDay
import com.hazia.tesoriere.ui.screens.ledger.ledgerLines
import com.hazia.tesoriere.ui.screens.ledger.ledgerTitle
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.theme.LocalPalette
import kotlinx.datetime.LocalDate

/**
 * What counts in category [id]'s spent for [ym] (SPEC R25, as Spent.of sums it), as the ledger's
 * lines, each with the category's own share as its amount: of a split payment, its parts there.
 */
fun categoryLines(d: ProfileData, id: String, ym: String): List<LedgerLine> {
    val shares = d.payments.filter { p -> p.parts.any { it.categoryId == id } }
        .associate { p -> p.id to p.parts.filter { it.categoryId == id }.sumOf { it.amount } } +
        d.transactions.mapNotNull { t -> Ledger.spent(t)?.takeIf { it.categoryId == id }?.let { t.id to it.amount } }
    return ledgerLines(d, ym).mapNotNull { l -> shares[l.id]?.let { l.copy(amount = -it) } }
}

/**
 * A category's month (mockup `category-detail`): spent against plan with its bar, then what was
 * spent in it. On the phone a task screen; on the PC beside the month's categories, [all], any of
 * which opens in its place. [onEdit] opens its editor, on the PC a [panel] where its month was.
 */
@Composable
fun CategoryDetail(
    c: CategoryLine, lines: List<LedgerLine>, all: ThisMonthState, today: LocalDate, phone: Boolean, lang: Lang,
    onEntry: (String) -> Unit, onCategory: (String) -> Unit, onClose: () -> Unit, nav: PlaceNav,
    onEdit: () -> Unit = {}, panel: (@Composable () -> Unit)? = null,
) {
    val w = LocalStrings.current
    val month = DateText.month(all.month, lang)
    val body = @Composable {
        SpentFigure(w.spent, c.spent, c.planned, lang, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        SectionHead(w.inMonth(DateText.monthName(all.month.substringAfter('-').toInt(), lang)))
        lines.forEach { l ->
            EntryRow(ledgerTitle(l, w), entryDay(l, today, w, lang), MoneyText.format(l.amount, lang, signed = true),
                onClick = if (l.isPayment) ({ onEntry(l.id) }) else null)
        }
        SecondaryButton(w.edit, Modifier.padding(16.dp).testTag("edit"), onEdit)
    }
    val title = Named.of { it(c.name) }
    if (phone) {
        PickerFrame(title, month, true, onClose) { body() }
        return
    }
    PcFrame(title, month, { QuietButton(w.close, Modifier.testTag("close"), onClose) }, Place.THIS_MONTH, nav.onPlace, nav.onSettings) {
        val surface = LocalPalette.current.surface
        PcCols {
            Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) { SpentAgainstPlan(all, lang, onCategory) }
            if (panel != null) panel()
            else Column(Modifier.width(440.dp).fillMaxHeight().testTag("detail").background(surface).verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth()) { body() }
            }
        }
    }
}
