package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.ButtonRow
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.LetKeyboardGo
import com.hazia.tesoriere.ui.components.LocalFieldLabel
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SaveFailedLine
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.ledger.categoryName
import com.hazia.tesoriere.ui.state.EntryDraft
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.amount
import com.hazia.tesoriere.ui.state.typedAmount
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/**
 * The split editor (SPEC R16 Split editor, R23, R24, mockup `split-editor`): the payment, its parts
 * as rows of category and amount, what is left to file, and Add a part. Save names the payment's
 * amount and stays off while anything is left to file, with the note saying why;
 * a Goal short of the amount asks first (SPEC R54). On the PC the payment's date, payee and source
 * stand beside the parts, and [panel] is a picker open beside them.
 */
@Composable
fun SplitEditorScreen(
    d: ProfileData,
    entry: EntryDraft,
    editing: String?,
    today: LocalDate,
    place: Place,
    phone: Boolean,
    lang: Lang,
    on: EntryActions,
    panel: (@Composable () -> Unit)? = null,
    panelAction: Boolean = false,
    failed: Boolean = false,
) {
    val s = LocalStrings.current
    val total = entry.amount() ?: 0
    val left = splitRemainder(total, entry.parts)
    // the note asks for what is in no category; parts above the total are not that, and Save stays off all the same (SPEC R23)
    val note = if (left > 0L) s.splitNote(MoneyText.format(left, lang)) else null
    SaveAsking(d, entry, editing, lang, on.save) { trySave ->
        if (phone) LetKeyboardGo(failed)
        val save: @Composable () -> Unit = {
            PrimaryAction(s.savePayment(MoneyText.format(total, lang)), entry.canSave(d, editing), Modifier.testTag("save"), trySave)
        }
        if (phone) {
            val line = DateText.dayMonth(entry.date, lang).let { day -> if (entry.payee.isNotBlank()) Named.of { s.dot(it(entry.payee), day) } else day }
            PhoneFrame(
                s.splitThePayment, line, HeaderAction(s.close, "close", on.close), emptyList(), null, {},
                // the strip's text follows the text size, the strip growing upwards with it (SPEC R16 Text size)
                {
                    if (failed) SaveFailedLine(Modifier.weight(1f))
                    else Txt(s.splitStrip(MoneyText.format(total - left, lang), MoneyText.format(left, lang)), TesoriereType.small, modifier = Modifier.weight(1f))
                },
                {
                    Column(Modifier.fillMaxWidth()) {
                        if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(bottom = 4.dp).testTag("split-note"))
                        save()
                    }
                },
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    PaymentCard(d, entry, today, lang)
                    Parts(d, entry, total, left, lang, on)
                }
            }
        } else {
            PcFrame(s.splitThePayment, null, {
                QuietButton(s.close, Modifier.testTag("close"), on.close)
                if (!panelAction) save()
            }, place, on.nav.onPlace, on.nav.onSettings) {
                PcCols {
                    Column(Modifier.width(if (panel != null) 300.dp else 360.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        PaymentCard(d, entry, today, lang)
                        PaymentFields(d, entry, today, editing, lang, on)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                        if (failed) SaveFailedRow()
                        Parts(d, entry, total, left, lang, on)
                        if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).testTag("split-note"))
                    }
                    if (panel != null) panel()
                }
            }
        }
    }
}

/** The payment on the money surface: its day and source, the payee, the amount. */
@Composable
private fun PaymentCard(d: ProfileData, entry: EntryDraft, today: LocalDate, lang: Lang) {
    val s = LocalStrings.current
    val day = DateText.dayLong(entry.date, lang, today.year)
    val label = if (entry.source == PaymentSource.Savings) s.dot(day, s.fromSavingsSource) else day
    MoneyPanel(label, MoneyText.format(entry.amount() ?: 0, lang), null, title = entry.payee.ifBlank { null })
}

/** The parts, what is left to file, and Add a part. */
@Composable
private fun Parts(d: ProfileData, entry: EntryDraft, total: Long, left: Long, lang: Lang, on: EntryActions) {
    val s = LocalStrings.current
    SectionHead(s.parts, s.inAll(MoneyText.format(total, lang)))
    entry.parts.forEachIndexed { i, part ->
        Row(
            Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalFieldLabel provides s.category) {
                Field(categoryName(d, part.categoryId, s), Modifier.weight(1f).testTag("part-category-$i")) { on.pick(Picker.CATEGORY, i) }
            }
            PartAmount(part, lang, Modifier.width(128.dp).testTag("part-amount-$i")) { cents ->
                on.change(entry.copy(parts = entry.parts.mapIndexed { n, p -> if (n == i) p.copy(amount = cents) else p }))
            }
        }
    }
    if (left != 0L) FigureRow(s.leftToFile, MoneyText.format(left, lang), strong = true)
    ButtonRow(s.addAPart, rule = false) { on.pick(Picker.CATEGORY, entry.parts.size) }
}

/** A part's amount, typed; what is no amount counts as none (SPEC R20). */
@Composable
private fun PartAmount(part: Part, lang: Lang, modifier: Modifier, onCents: (Long) -> Unit) {
    var text by remember { mutableStateOf(typedAmount(part.amount, lang)) }
    // the amount changed elsewhere, as a new part taking what is left: show it
    LaunchedEffect(part.amount) { if ((StatementImport.amount(text) ?: 0L) != part.amount) text = typedAmount(part.amount, lang) }
    CompositionLocalProvider(LocalFieldLabel provides LocalStrings.current.amount) {
        AmountEntry(text, lang, { text = it; onCents(StatementImport.amount(it) ?: 0L) }, modifier)
    }
}

/** The PC's fields of the payment beside its parts (the mockups' `pay_fields`): date, payee, source, and the bank row. */
@Composable
private fun PaymentFields(d: ProfileData, entry: EntryDraft, today: LocalDate, editing: String?, lang: Lang, on: EntryActions) {
    val s = LocalStrings.current
    val rule = Modifier.ruleBelow()
    Column(rule) { Labelled(s.date) { Field(dateValue(s, entry.date, today, lang), Modifier.testTag("date")) { on.pick(Picker.DATE, null) } } }
    Column(rule) { Labelled(s.payee) { Field(entry.payee, Modifier.testTag("payee")) { on.pick(Picker.PAYEE, null) } } }
    Column(rule) { Labelled(s.from) { Field(sourceName(d, entry.source, s), Modifier.testTag("source")) { on.pick(Picker.SOURCE, null) } } }
    // a payment from a bank row shows no line here: no mockup says how its row reads
    if (editing == null || d.payments.firstOrNull { it.id == editing }?.bankKeys == null) {
        Column(rule) { Labelled(s.bankRow) { Txt(s.noneEnteredByHand) } }
    }
}
