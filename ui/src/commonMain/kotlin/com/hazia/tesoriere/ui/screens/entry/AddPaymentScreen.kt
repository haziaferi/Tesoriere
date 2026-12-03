package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.ButtonRow
import com.hazia.tesoriere.ui.components.CategoryBar
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.components.DatePicker
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.GoalChoice
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.SourcePicker
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.FixedTextSize
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.ledger.categoryName
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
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
) {
    val s = LocalStrings.current
    val spent = spentWithThisPayment(d, entry, editing)
    SaveAsking(d, entry, editing, lang, on.save) { trySave ->
        val save: @Composable () -> Unit = { PrimaryAction(saveLabel(s, entry, lang), entry.canSave(d, editing), Modifier.testTag("save"), trySave) }
        if (phone) {
            PhoneFrame(
                s.newPayment, s.loggedByHandInto(DateText.monthName(entry.date.month.ordinal + 1, lang)),
                HeaderAction(s.close, "close", on.close), emptyList(), null, {},
                // the strip keeps its height at every text size, as the bottom bar does (SPEC R16 Text size)
                { if (spent != null) Box(Modifier.weight(1f)) { FixedTextSize { Txt(s.categoryWithPayment(spent.name, MoneyText.format(spent.spent, lang), MoneyText.format(spent.plan, lang)), TesoriereType.small) } } },
                save,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { EntryFields(d, entry, today, lang, on) }
            }
        } else {
            PcFrame(s.newPayment, null, {
                QuietButton(s.close, Modifier.testTag("close"), on.close)
                if (!panelAction) save()
            }, place, on.nav.onPlace, on.nav.onSettings) {
                PcCols {
                    Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                        EntryFields(d, entry, today, lang, on)
                    }
                    if (panel != null) panel()
                    else Column(Modifier.width(400.dp).background(LocalPalette.current.surface)) { if (spent != null) SpentBeside(spent, lang) }
                }
            }
        }
    }
}

/**
 * [content] with its Save: a payment whose source Goal holds less than it asks first, as a dialog
 * over the screen, and saves on Take from Savings (SPEC R54, mockup `goal-short`).
 */
@Composable
internal fun SaveAsking(d: ProfileData, entry: EntryDraft, editing: String?, lang: Lang, save: (PaymentDraft) -> Unit, content: @Composable (trySave: () -> Unit) -> Unit) {
    val s = LocalStrings.current
    var asking by remember { mutableStateOf<Pair<PaymentDraft, GoalShort>?>(null) }
    Box(Modifier.fillMaxSize()) {
        content {
            val draft = entry.toPaymentDraft()
            if (draft != null) {
                val short = goalShort(d, draft, editing)
                if (short == null) save(draft) else asking = draft to short
            }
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
    Labelled(s.amount) { AmountEntry(entry.amountText, lang, { on.change(entry.copy(amountText = it)) }, Modifier.fillMaxWidth().testTag("amount"), large = true) }
    Labelled(s.payee) { Field(entry.payee, Modifier.testTag("payee")) { on.pick(Picker.PAYEE, null) } }
    Labelled(s.date) { Field(dateValue(s, entry.date, today, lang), Modifier.testTag("date")) { on.pick(Picker.DATE, null) } }
    Labelled(s.category) {
        // once split, the category is the split's: the field opens the split editor
        Field(categoryValue(d, entry, s), Modifier.testTag("category")) { if (entry.parts.isNotEmpty()) on.split() else on.pick(Picker.CATEGORY, null) }
    }
    Labelled(s.from) { Field(sourceName(d, entry.source, s), Modifier.testTag("source")) { on.pick(Picker.SOURCE, null) } }
    ButtonRow(s.splitAcrossCategories, rule = false, onClick = on.split)
}

/** A field with its small label above it (the mockups' `row` holding a `small` and a `field`). */
@Composable
internal fun Labelled(label: String, field: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Txt(label, TesoriereType.small, LocalPalette.current.secondary)
        field()
    }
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
            androidx.compose.foundation.text.BasicText(figure, style = TesoriereType.body.copy(color = p.ink, textAlign = TextAlign.End))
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

/**
 * The payee picker (SPEC R16, mockup `payee`): the payee as it is typed, the payees used before
 * that hold it, each with its category and its last day; a tap picks one and closes, and Use takes
 * what is typed.
 */
@Composable
fun PayeePicker(d: ProfileData, typed: String, phone: Boolean, lang: Lang, onUse: (String) -> Unit, onClose: () -> Unit, width: Dp = 420.dp) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var text by remember { mutableStateOf(typed) }
    val action: (@Composable () -> Unit)? = if (text.isBlank()) null else ({ PrimaryAction(s.useTyped(text.trim()), true, Modifier.testTag("use")) { onUse(text.trim()) } })
    PickerFrame(s.payee, s.whoWasPaid, phone, onClose, action, width) {
        Labelled(s.payee) {
            BasicTextField(
                text, { text = it },
                Modifier.fillMaxWidth().heightIn(min = Dims.control).testTag("payee-text").clip(TesoriereShapes.field).background(p.surface)
                    .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) },
                textStyle = TesoriereType.body.copy(color = p.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                cursorBrush = SolidColor(p.ink),
                decorationBox = { inner -> Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) { inner() } },
            )
        }
        val used = payeesUsed(d, text)
        if (used.isNotEmpty()) SectionHead(s.usedBefore)
        used.forEach { u ->
            val last = s.lastOn(DateText.dayMonth(u.last, lang))
            PickRow(u.payee, if (u.categoryId != null) s.dot(categoryName(d, u.categoryId, s), last) else last, false) { onUse(u.payee) }
        }
    }
}

/**
 * The picker [pick] names, for the payment [flow] holds (SPEC R16 Pickers): a pick changes the
 * payment and closes. [width] is the PC panel's.
 */
@Composable
fun EntryPicker(pick: Screen.Pick, d: ProfileData, flow: EntryFlow, today: LocalDate, phone: Boolean, lang: Lang, close: () -> Unit, newCategory: () -> Unit, width: Dp) {
    val s = LocalStrings.current
    val e = flow.entry
    when (pick.what) {
        Picker.CATEGORY -> {
            val i = pick.part
            val part = i?.let { e.parts.getOrNull(it) }
            val ym = e.date.ymKey()
            val line = if (part != null && e.payee.isNotBlank()) s.partOf(e.payee, MoneyText.format(part.amount, lang)) else null
            CategoryPicker(
                d.categories.map { CategoryChoice(it.id, it.name, Spent.of(d, it.id, ym), it.planned) },
                if (i != null) part?.categoryId else e.categoryId, line, phone, lang,
                onPick = { id ->
                    flow.entry = when {
                        i == null -> e.copy(categoryId = id)
                        part != null -> e.copy(parts = e.parts.mapIndexed { n, p -> if (n == i) p.copy(categoryId = id) else p })
                        // a new part takes what is left to file, when something is
                        else -> e.copy(parts = e.parts + Part(id, maxOf(0L, splitRemainder(e.amount() ?: 0, e.parts))))
                    }
                    close()
                },
                onNew = newCategory, onClose = close, width = width,
            )
        }
        Picker.SOURCE -> SourcePicker(
            d.savings.amount ?: 0, d.goals.map { GoalChoice(it.id, it.name, it.saved) }, e.source, e.amount(), phone, lang,
            onPick = { flow.entry = e.copy(source = it); close() }, onClose = close, width = width,
        )
        Picker.DATE -> {
            val now = s.nowOn(DateText.dayLong(e.date, lang, today.year))
            DatePicker(e.date, today, if (e.payee.isNotBlank()) s.dot(e.payee, now) else now, phone, lang,
                onPick = { flow.entry = e.copy(date = it); close() }, onClose = close, width = width)
        }
        Picker.PAYEE -> PayeePicker(d, e.payee, phone, lang, onUse = { flow.entry = e.copy(payee = it); close() }, onClose = close, width = width)
    }
}

/**
 * Add payment, the split editor and their pickers, from the top of [stack] (SPEC R16): on the
 * phone a picker is a task screen of its own; on the PC it opens as a panel beside the screen it
 * came from, which stays in view. [place] is the place they were opened over.
 */
@Composable
fun EntryScreens(
    d: ProfileData,
    stack: List<Screen>,
    flow: EntryFlow,
    today: LocalDate,
    place: Place,
    phone: Boolean,
    lang: Lang,
    on: EntryActions,
    back: () -> Unit,
) {
    val top = stack.last()
    val pick = top as? Screen.Pick
    val under = if (pick != null) stack.getOrNull(stack.size - 2) else top
    val width = if (under is Screen.Split) 380.dp else 420.dp
    // New category opens the category editor, which comes with phase 2's Task 17b
    val picker: @Composable (Boolean) -> Unit = { ph -> pick?.let { EntryPicker(it, d, flow, today, ph, lang, back, newCategory = {}, width) } }
    if (pick != null && phone) return picker(true)
    val panel: (@Composable () -> Unit)? = if (pick != null) ({ picker(false) }) else null
    val panelAction = pick?.what == Picker.PAYEE
    when (under) {
        Screen.AddPayment -> AddPaymentScreen(d, flow.entry, flow.editing, today, place, phone, lang, on, panel, panelAction)
        is Screen.Split -> SplitEditorScreen(d, flow.entry, flow.editing, today, place, phone, lang, on, panel, panelAction)
        else -> Unit
    }
}
