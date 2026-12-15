package com.hazia.tesoriere.ui.screens.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.entry.SaveFailedRow
import com.hazia.tesoriere.ui.screens.entry.sourceName
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/**
 * What a payment's detail does with it: [split] it, [edit] its fields, move it to the Trash
 * ([trash]). Edit shows only once it has a screen to open. [failed] is the payment whose move to
 * the Trash could not be written.
 */
data class PaymentActions(val split: (String) -> Unit, val trash: (String) -> Unit, val edit: ((String) -> Unit)? = null, val failed: String? = null)

/** A payment's detail on the phone (mockup `entry-detail`); on the PC [PaymentBody] stands beside the list it was picked in. */
@Composable
fun PaymentDetail(d: ProfileData, p: Payment, today: LocalDate, lang: Lang, on: PaymentActions, onClose: () -> Unit) {
    val s = LocalStrings.current
    val day = DateText.dayMonth(p.date, lang).let { if (p.date.year == today.year) it else s.dayAndYear(it, p.date.year) }
    val payee = p.payee
    PickerFrame(s.payment, if (payee.isNullOrBlank()) day else Named.of { s.dot(it(payee), day) }, true, onClose) {
        PaymentBody(d, p, today, lang, on, facts = true)
    }
}

/** The payment itself: the amount, its parts, on the phone its [facts] (day, source, bank row), then what can be done with it. */
@Composable
fun PaymentBody(d: ProfileData, p: Payment, today: LocalDate, lang: Lang, on: PaymentActions, facts: Boolean = false) {
    val s = LocalStrings.current
    val day = DateText.dayLong(p.date, lang, today.year)
    if (on.failed == p.id) SaveFailedRow()
    MoneyPanel(if (p.source == PaymentSource.Savings) s.dot(day, s.fromSavingsSource) else day, MoneyText.format(p.total, lang), null,
        Modifier.padding(horizontal = 16.dp), title = p.payee)
    SectionHead(s.parts)
    p.parts.forEach { part -> FigureRow(categoryName(d, part.categoryId, s), MoneyText.format(part.amount, lang), strong = part.categoryId == null) }
    if (facts) {
        Fact(s.date, day)
        sourceName(d, p.source, s).takeIf { it.isNotEmpty() }?.let { Fact(s.from, it) }
        // how a receipt's or a statement's payment reads here has no mockup yet: the row shows for one entered by hand
        if (p.bankKeys == null && p.receiptId == null) Fact(s.bankRow, s.noneEnteredByHand)
    }
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(s.split) { on.split(p.id) }
        on.edit?.let { edit -> SecondaryButton(s.edit) { edit(p.id) } }
    }
    QuietButton(s.moveToTrash, Modifier.padding(horizontal = 8.dp).testTag("trash")) { on.trash(p.id) }
}

@Composable
private fun Fact(label: String, value: String) = Column(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
    Txt(label, TesoriereType.small, LocalPalette.current.secondary)
    Txt(value)
}
