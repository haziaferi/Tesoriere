package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.ButtonRow
import com.hazia.tesoriere.ui.components.CategoryBar
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.LetKeyboardGo
import com.hazia.tesoriere.ui.components.Line2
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
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.ledger.categoryName
import com.hazia.tesoriere.ui.state.EntryDraft
import com.hazia.tesoriere.ui.state.GoalShort
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.SourceGone
import com.hazia.tesoriere.ui.state.amount
import com.hazia.tesoriere.ui.state.goalShort
import com.hazia.tesoriere.ui.state.sourceGone
import com.hazia.tesoriere.ui.state.withAmount
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/**
 * What Add payment and the split editor do: [change] the payment open, [pick] one of its fields
 * (a split's part when the part is given), open the [split] editor, [save] it, or [close].
 */
data class EntryActions(
    val change: (EntryDraft) -> Unit,
    val pick: (Picker, Int?) -> Unit,
    val split: () -> Unit,
    val save: (PaymentDraft) -> Unit,
    val close: () -> Unit,
    val nav: PlaceNav,
)

/**
 * Logging a payment (SPEC R16, mockup `add-payment`): the amount large, then payee, date, category
 * and source, the way into the split editor, and Save naming the amount; on the phone the strip
 * reads the category's spent with this payment, on the PC it sits beside the form. A Goal short of
 * the amount asks first (SPEC R54, mockup `goal-short`). On the PC [panel] is a picker open beside
 * the form, in the category's place; [panelAction] when it carries the screen's one action.
 */
@Composable
fun AddPaymentScreen(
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
    val spent = spentWithThisPayment(d, entry, editing)
    // a payment changed names the one recorded, whatever is typed over it (mockup `edit-payment`)
    val old = editing?.let { id -> d.payments.firstOrNull { it.id == id } }
    val title = if (editing == null) s.newPayment else s.editThePayment
    val which: CharSequence? = old?.let { p ->
        val day = DateText.dayMonth(p.date, lang).let { if (p.date.year == today.year) it else s.dayAndYear(it, p.date.year) }
        p.payee?.takeIf { it.isNotBlank() }?.let { payee -> Named.of { s.dot(it(payee), day) } } ?: day
    }
    SaveAsking(d, entry, editing, lang, on.save) { trySave ->
        if (phone) LetKeyboardGo(failed)
        val save: @Composable () -> Unit = { PrimaryAction(saveLabel(s, entry, lang), entry.canSave(d, editing), Modifier.testTag("save"), trySave) }
        if (phone) {
            PhoneFrame(
                title, which ?: s.loggedByHandInto(DateText.monthName(entry.date.month.ordinal + 1, lang)),
                HeaderAction(s.close, "close", on.close), emptyList(), null, {},
                // the strip's text follows the text size, the strip growing upwards with it (SPEC R16 Text size)
                { if (failed) SaveFailedLine(Modifier.weight(1f)) else if (spent != null) Txt(s.categoryWithPayment(spent.name, MoneyText.format(spent.spent, lang), MoneyText.format(spent.plan, lang)), TesoriereType.small, modifier = Modifier.weight(1f)) },
                save,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { EntryFields(d, entry, today, lang, on) }
            }
        } else {
            PcFrame(title, which, {
                QuietButton(s.close, Modifier.testTag("close"), on.close)
                if (!panelAction) save()
            }, place, on.nav.onPlace, on.nav.onSettings) {
                PcCols {
                    Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                        if (failed) SaveFailedRow()
                        EntryFields(d, entry, today, lang, on)
                    }
                    if (panel != null) panel()
                    else Column(Modifier.width(400.dp).background(LocalPalette.current.surface)) { if (spent != null) SpentBeside(spent, lang) }
                }
            }
        }
    }
}

/** What changing or removing a payment whose Goal or Account was deleted moves instead (SPEC R54). */
internal fun sourceGoneBody(gone: SourceGone, s: Strings, lang: Lang): String =
    if (gone.goal) s.savingsInstead(MoneyText.format(kotlin.math.abs(gone.toSavings), lang), gone.toSavings > 0) else s.accountGoneBody

/**
 * [content] with its Save: a payment whose source Goal holds less than it asks first, as a dialog
 * over the screen, and saves on Take from Savings (SPEC R54, mockup `goal-short`); so does a change
 * to one whose Goal or Account was deleted since (mockup `edit-payment-goal-gone`).
 */
@Composable
internal fun SaveAsking(d: ProfileData, entry: EntryDraft, editing: String?, lang: Lang, save: (PaymentDraft) -> Unit, content: @Composable (trySave: () -> Unit) -> Unit) {
    val s = LocalStrings.current
    var asking by remember { mutableStateOf<Pair<PaymentDraft, GoalShort>?>(null) }
    var gone by remember { mutableStateOf<Pair<PaymentDraft, SourceGone>?>(null) }
    Box(Modifier.fillMaxSize()) {
        content {
            val draft = entry.toPaymentDraft()
            if (draft != null) {
                val short = goalShort(d, draft, editing)
                val lost = editing?.let { sourceGone(d, it, draft) }
                if (lost != null) gone = draft to lost else if (short == null) save(draft) else asking = draft to short
            }
        }
        gone?.let { (draft, lost) ->
            ConfirmDialog(if (lost.goal) s.goalGone else s.accountGone, sourceGoneBody(lost, s, lang), saveLabel(s, entry, lang), s.changeThePayment,
                onStay = {
                    gone = null
                    // moved to a Goal that is short of it: that is asked too
                    val short = goalShort(d, draft, editing)
                    if (short == null) save(draft) else asking = draft to short
                }, onLeave = { gone = null })
        }
        asking?.let { (draft, short) ->
            val rest = MoneyText.format(short.fromSavings, lang)
            ConfirmDialog(
                s.goalHolds(short.goal, MoneyText.format(short.holds, lang)), s.goalShortBody(rest), s.takeFromSavings(rest), s.changeThePayment,
                onStay = { asking = null; save(draft) }, onLeave = { asking = null },
            )
        }
    }
}

/** The form's fields (the mockups' `entry_fields`). */
@Composable
private fun EntryFields(d: ProfileData, entry: EntryDraft, today: LocalDate, lang: Lang, on: EntryActions) {
    val s = LocalStrings.current
    Labelled(s.amount) { AmountEntry(entry.amountText, lang, { on.change(entry.withAmount(it)) }, Modifier.fillMaxWidth().testTag("amount"), large = true) }
    Labelled(s.payee) { Field(entry.payee, Modifier.testTag("payee")) { on.pick(Picker.PAYEE, null) } }
    Labelled(s.date) { Field(dateValue(s, entry.date, today, lang), Modifier.testTag("date")) { on.pick(Picker.DATE, null) } }
    Labelled(s.category) {
        // once split, the category is the split's: the field opens the split editor
        Field(categoryValue(d, entry, s), Modifier.testTag("category")) { if (entry.parts.isNotEmpty()) on.split() else on.pick(Picker.CATEGORY, null) }
    }
    saveOff(d, entry, s, lang)?.let { Txt(it, TesoriereType.small, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).testTag("save-off")) }
    Labelled(s.from) { Field(sourceName(d, entry.source, s), Modifier.testTag("source")) { on.pick(Picker.SOURCE, null) } }
    ButtonRow(s.splitAcrossCategories, rule = false, onClick = on.split)
}

/**
 * Why Save is off when no empty field shows it: the split's parts no longer come to the amount
 * (mockup `edit-payment-split`), or something in it has no category, as after one went to the Trash (mockup `edit-payment-category-gone`).
 */
internal fun saveOff(d: ProfileData, entry: EntryDraft, s: Strings, lang: Lang): String? {
    val total = entry.amount()?.takeIf { it != 0L } ?: return null
    val filed = entry.parts.sumOf { it.amount }
    if (entry.parts.isNotEmpty() && filed != total) return s.partsNotTheAmount(MoneyText.format(filed, lang), MoneyText.format(total, lang))
    val used = if (entry.parts.isEmpty()) listOfNotNull(entry.categoryId) else entry.parts.filter { it.amount != 0L }.map { it.categoryId }
    return if (used.all { id -> d.categories.any { it.id == id } }) null else s.pickACategoryToSave
}

/** The PC's column beside the form: the category this month, spent with this payment against its plan, and the bar. */
@Composable
private fun SpentBeside(spent: CategorySpent, lang: Lang) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    SectionHead(s.categoryThisMonth(spent.name))
    Line2(
        { Txt(s.spentWithThisPayment) },
        {
            val figure = buildAnnotatedString {
                withStyle(TesoriereType.strong.toSpanStyle()) { append(MoneyText.format(spent.spent, lang)) }
                append(" ")
                withStyle(TesoriereType.small.toSpanStyle().copy(color = p.secondary)) { append(s.of(MoneyText.format(spent.plan, lang))) }
            }
            BasicText(figure, style = TesoriereType.body.copy(color = p.ink, textAlign = TextAlign.End))
        },
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
    CategoryBar(spent.spent, spent.plan, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
}

/** `Today, Wednesday 2 December` on today, else the day. */
internal fun dateValue(s: Strings, date: LocalDate, today: LocalDate, lang: Lang): String {
    val day = DateText.dayLong(date, lang, today.year)
    return if (date == today) s.today(day) else day
}

/** The category picked, or the split's categories in their order; empty while none is picked. */
private fun categoryValue(d: ProfileData, entry: EntryDraft, s: Strings): String = when {
    entry.parts.isNotEmpty() -> s.categoryList(entry.parts.map { it.categoryId }.distinct().map { categoryName(d, it, s) }, false)
    entry.categoryId != null -> categoryName(d, entry.categoryId, s)
    else -> ""
}

/** Savings, or the Goal's name; a Goal deleted since keeps no name here, and reads as empty. */
internal fun sourceName(d: ProfileData, source: PaymentSource, s: Strings): String = when (source) {
    PaymentSource.Savings -> s.savings
    is PaymentSource.Goal -> d.goals.firstOrNull { it.id == source.id }?.name ?: ""
    is PaymentSource.Account -> d.accounts.firstOrNull { it.id == source.id }?.name ?: ""
}
