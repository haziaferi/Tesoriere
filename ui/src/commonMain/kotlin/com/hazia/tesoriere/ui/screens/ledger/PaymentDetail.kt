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
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.screens.FigureRow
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
 * ([trash]). [failed] is the payment whose move to the Trash could not be written.
 */
data class PaymentActions(val split: (String) -> Unit, val trash: (String) -> Unit, val edit: (String) -> Unit = {}, val failed: String? = null)

/** A payment's detail on the phone (mockup `entry-detail`); on the PC [PaymentBody] stands beside the list it was picked in. */
@Composable
fun PaymentDetail(d: ProfileData, p: Payment, today: LocalDate, lang: Lang, on: PaymentActions, onClose: () -> Unit) {
    val s = LocalStrings.current
    val day = DateText.dayMonth(p.date, lang).let { if (p.date.year == today.year) it else s.dayAndYear(it, p.date.year) }
    val payee = p.payee
    PickerFrame(s.payment, if (payee.isNullOrBlank()) day else Named.of { s.dot(it(payee), day) }, true, onClose, failed = on.failed == p.id) {
        PaymentBody(d, p, today, lang, on, facts = true)
    }
}

/** The payment itself: the amount, its parts, on the phone its [facts] (day, source, bank row), then what can be done with it. */
@Composable
fun PaymentBody(d: ProfileData, p: Payment, today: LocalDate, lang: Lang, on: PaymentActions, facts: Boolean = false) {
    val s = LocalStrings.current
    val day = DateText.dayLong(p.date, lang, today.year)
    MoneyPanel(if (p.source == PaymentSource.Savings) s.dot(day, s.fromSavingsSource) else day, MoneyText.format(p.total, lang), null,
        Modifier.padding(horizontal = 16.dp), title = p.payee)
    SectionHead(s.parts)
    p.parts.forEach { part -> FigureRow(categoryName(d, part.categoryId, s), MoneyText.format(part.amount, lang), strong = part.categoryId == null) }
    if (facts) {
        val byHand = p.bankKeys == null && p.receiptId == null
        if (byHand) Fact(s.date, day)
        sourceName(d, p.source, s).takeIf { it.isNotEmpty() }?.let { Fact(s.from, it) }
        val row = when {
            byHand -> s.noneEnteredByHand
            p.bankKeys == null -> s.notMatchedYet
            else -> bankRowOf(p)?.let { (date, text) ->
                s.bankRowLine(text, DateText.dayShort(date, lang).let { if (date.year == today.year) it else s.dayAndYear(it, date.year) })
            }
        }
        row?.let { Fact(s.bankRow, it) }
    }
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(s.split) { on.split(p.id) }
        SecondaryButton(s.edit, Modifier.testTag("edit")) { on.edit(p.id) }
    }
    // on the phone the strip says it
    if (!facts && on.failed == p.id) SaveFailedRow()
    QuietButton(s.moveToTrash, Modifier.padding(horizontal = 8.dp).testTag("trash")) { on.trash(p.id) }
}

/** The day and the text of the bank row [p] came from or was paired with, read from its key `syn:date|amount|description` (SPEC R26). */
internal fun bankRowOf(p: Payment): Pair<LocalDate, String>? {
    val parts = p.bankKeys?.synKey?.removePrefix("syn:")?.split('|', limit = 3)?.takeIf { it.size == 3 } ?: return null
    val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
    return parts[2].trim().takeIf { it.isNotEmpty() }?.let { date to it }
}

@Composable
private fun Fact(label: String, value: String) = Column(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
    Txt(label, TesoriereType.small, LocalPalette.current.secondary)
    Txt(value)
}
