package com.hazia.tesoriere.ui.screens.receipt

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.GoalChoice
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SaveFailedLine
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.SourcePicker
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleAbove
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.entry.sourceName
import com.hazia.tesoriere.ui.state.Asking
import com.hazia.tesoriere.ui.state.BankPairView
import com.hazia.tesoriere.ui.state.GroupNote
import com.hazia.tesoriere.ui.state.PairOffer
import com.hazia.tesoriere.ui.state.ReceiptReviewModel
import com.hazia.tesoriere.ui.state.ReceiptStepKind
import com.hazia.tesoriere.ui.state.ReviewView
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/**
 * What the review's buttons do: Close and Later (SPEC R16, R33), Record (SPEC R115), the source
 * field, a line tapped to move it, an unlinked category's two answers and a note's Change (SPEC
 * R114), and the bank row offered: Not this, Pair and its difference's field (SPEC R118, R39).
 */
data class ReceiptActions(
    val close: () -> Unit,
    val later: () -> Unit,
    val record: () -> Unit,
    val source: () -> Unit,
    val moveLine: (Int) -> Unit,
    val add: (String) -> Unit,
    val link: (String) -> Unit,
    val change: (String) -> Unit,
    val notThis: (String) -> Unit,
    val pair: (String) -> Unit,
    val fileDifference: () -> Unit,
    val nav: PlaceNav,
)

/**
 * The receipt review and its steps, from [screen] (SPEC R16 Receipt review): on the phone a step is
 * a task screen of its own; on the PC it is a panel beside the receipt's lines, in the place of the
 * source's column. R33's question and the Goal-short question (SPEC R54) are dialogs over the
 * review. [go] opens a step, [back] closes one; the review itself leaves through its model, whose
 * [ReceiptReviewModel.done] the app watches. With no receipt left, nothing is shown.
 */
@Composable
fun ReceiptReviewScreens(
    review: ReceiptReviewModel,
    app: AppState?,
    d: ProfileData,
    screen: Screen,
    today: LocalDate,
    phone: Boolean,
    lang: Lang,
    go: (Screen) -> Unit,
    back: () -> Unit,
    nav: PlaceNav,
) {
    // worked out once per Profile shown and review state, not on every recomposition
    val view by remember(review, app, d) { derivedStateOf { review.view(app, d) } }
    val v = view ?: return
    val step = screen as? Screen.ReceiptStep
    val on = ReceiptActions(
        close = { review.close() },
        later = { review.later() },
        record = review::record,
        source = { go(Screen.ReceiptStep(ReceiptStepKind.SOURCE)) },
        moveLine = { go(Screen.ReceiptStep(ReceiptStepKind.MOVE_LINE, line = it)) },
        add = { go(Screen.ReceiptStep(ReceiptStepKind.ADD, chatelaineId = it)) },
        link = { go(Screen.ReceiptStep(ReceiptStepKind.LINK, chatelaineId = it)) },
        change = review::change,
        notThis = review::notThis,
        pair = review::askPair,
        fileDifference = { go(Screen.ReceiptStep(ReceiptStepKind.DIFFERENCE)) },
        // a place or Settings picked from the rail leaves as Close does, asking first (SPEC R33)
        nav = PlaceNav(onPlace = { p -> review.close(Screen.AtPlace(p)) }, onSettings = { review.close(Screen.Settings) }),
    )
    val panel: (@Composable () -> Unit)? = step?.let { s -> { ReceiptStep(s, v, review, d, today, phone, lang, back) } }
    if (step != null && phone) return panel!!()
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize()) {
        ReceiptReviewScreen(v, d, today, phone, lang, on, v.changing, panel, panelAction = step?.what == ReceiptStepKind.ADD,
            answering = step?.chatelaineId?.takeIf { step.what == ReceiptStepKind.LINK || step.what == ReceiptStepKind.ADD })
        review.asking?.let { a ->
            val c = v.changes
            val body = s.closeReceiptBody(c.linesMoved, c.source?.let { sourceName(d, it, s) }, c.links, c.added)
            if (a == Asking.CLOSE) ConfirmDialog(s.closeThisReceipt, body, s.stayInReview, s.closeAndLose, onStay = review::stay, onLeave = review::discardAndClose)
            else ConfirmDialog(s.leaveForLater, body, s.stayInReview, s.laterAndLose, onStay = review::stay, onLeave = review::laterAndDiscard)
        }
        review.goalAsk?.let { g ->
            val rest = MoneyText.format(g.short.fromSavings, lang)
            ConfirmDialog(s.goalHolds(g.short.goal, MoneyText.format(g.short.holds, lang)), s.goalShortBody(rest), s.takeFromSavings(rest), s.changeThePayment,
                onStay = review::takeFromSavings, onLeave = review::stay)
        }
    }
}

/**
 * One receipt (SPEC R16 Receipt review; mockups `receipt-review`, `receipt-notes`,
 * `receipt-pair-available`): on the phone the card, the bank row offered and the lines grouped by
 * category, the source in the strip and Record naming the total in the action's spot, with the note
 * that keeps it off above it; Close top left, Later top right. On the PC, Close, Later and Record at
 * the top right, the card and the lines on the left, and on the right the bank row, the source and
 * Records as, or [panel], a step, in their place. [answering] is the unlinked category a panel
 * answers, whose two answers step aside; [panelAction] when the panel carries the one action.
 */
@Composable
fun ReceiptReviewScreen(
    v: ReviewView,
    d: ProfileData,
    today: LocalDate,
    phone: Boolean,
    lang: Lang,
    on: ReceiptActions,
    changing: Set<String> = v.changing,
    panel: (@Composable () -> Unit)? = null,
    panelAction: Boolean = false,
    answering: String? = null,
) {
    val s = LocalStrings.current
    val total = MoneyText.format(v.file.totalPaid, lang)
    val note = if (v.blocking.isNotEmpty()) s.needsCategory(v.blocking) else null
    val record: @Composable () -> Unit = { PrimaryAction(s.record(total), v.canRecord, Modifier.testTag("record"), on.record) }
    val source = @Composable { SourceField(sourceName(d, v.review.source, s), !v.writing, on.source) }
    // opened from the statement's Pair by hand: one receipt, to pair with its bank row, and no Later (mockup `pair-waiting-review`)
    val bank = v.bankPair
    val title = if (bank != null) s.receipt else s.receiptOf(v.position, v.count)
    val toPair = bank?.let { b -> Named.of { n -> s.toPairWith(n(b.text), DateText.dayShort(b.day, lang)) } }
    if (phone) {
        PhoneFrame(
            title, toPair ?: s.fromChatelaineMoreWaiting(v.count - v.position),
            HeaderAction(s.close, "close", !v.writing, on.close),
            if (bank != null) emptyList() else listOf(HeaderAction(s.later, "later", !v.writing, on.later)), null, {},
            { Box(Modifier.weight(1f)) { source() } },
            {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (v.failed) SaveFailedLine() else if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.testTag("record-note"))
                    record()
                }
            },
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Card(v, today, lang)
                v.pair?.let { PairBox(it, v, lang, on) }
                bank?.let { BankDifference(it, v, lang, on) }
                Lines(v, lang, on, changing, answering)
            }
        }
        return
    }
    PcFrame(title, toPair ?: s.fromChatelaine, {
        QuietButton(s.close, !v.writing, Modifier.testTag("close"), on.close)
        if (bank == null) QuietButton(s.later, !v.writing, Modifier.testTag("later"), on.later)
        if (!panelAction) record()
    }, Place.THIS_MONTH, on.nav.onPlace, on.nav.onSettings) {
        PcCols {
            Column(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface).verticalScroll(rememberScrollState())) {
                Card(v, today, lang)
                Lines(v, lang, on, changing, answering)
            }
            if (panel != null) panel()
            else Column(Modifier.width(360.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    v.pair?.let { PairBox(it, v, lang, on) }
                    bank?.let { BankDifference(it, v, lang, on) }
                    source()
                    Records(v, lang)
                }
                if (v.failed) SaveFailedLine(Modifier.padding(bottom = 8.dp)) else if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(bottom = 8.dp).testTag("record-note"))
            }
        }
    }
}

/** The receipt's card (the mockups' `receipt`): its day, which is all the file holds, the store, the total and its lines' count. */
@Composable
private fun Card(v: ReviewView, today: LocalDate, lang: Lang) {
    val s = LocalStrings.current
    val f = v.file
    MoneyPanel(
        DateText.dayLong(f.date, lang, today.year), MoneyText.format(f.totalPaid, lang),
        s.linesFrom(f.lines.size, f.lines.distinctBy { it.categoryId }.size), Modifier.padding(16.dp), title = f.store,
    )
}

/** The lines grouped by category with a subtotal each, R114's notes under their group, then each unlinked category's ask with its lines. */
@Composable
private fun Lines(v: ReviewView, lang: Lang, on: ReceiptActions, changing: Set<String>, answering: String?) {
    val s = LocalStrings.current
    v.groups.forEach { g ->
        GroupHead(g.name ?: s.uncategorised, MoneyText.format(g.total, lang))
        g.notes.forEach { NoteBox(it, s, on, it.chatelaineId in changing, !v.writing) }
        g.lines.forEach { LineRow(v, it, lang, on) }
    }
    v.looseNotes.forEach { NoteBox(it, s, on, it.chatelaineId in changing, !v.writing) }
    v.asks.forEach { a ->
        val head = if (a.allMoved) a.name else s.dot(a.name, MoneyText.format(a.total, lang))
        val text = if (a.allMoved) s.unlinkedMovedNote(a.lineCount) else s.unlinkedNote(a.lines.size)
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).edged(LocalPalette.current.ink)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Txt(head, TesoriereType.strong)
                Txt(text, TesoriereType.small, LocalPalette.current.secondary)
                if (a.chatelaineId != answering) Answers(a.chatelaineId, on, !v.writing)
            }
        }
        a.lines.forEach { LineRow(v, it, lang, on) }
    }
}

/** An unlinked category's two answers (SPEC R32, R114): add it as a category, or link it to one. */
@Composable
private fun Answers(chatelaineId: String, on: ReceiptActions, enabled: Boolean) {
    val s = LocalStrings.current
    FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(s.addAsCategory, enabled, Modifier.testTag("add-$chatelaineId")) { on.add(chatelaineId) }
        SecondaryButton(s.linkToCategory, enabled, Modifier.testTag("link-$chatelaineId")) { on.link(chatelaineId) }
    }
}

/** A box on the surface with a 3 dp line down its left side (the mockups' `ask`, `note-l`, `sugg`). */
@Composable
private fun Modifier.edged(c: Color, dashed: Boolean = false): Modifier = fillMaxWidth().background(LocalPalette.current.surface).drawBehind {
    val w = 3.dp.toPx()
    if (!dashed) drawRect(c, size = size.copy(width = w))
    else drawLine(c, Offset(w / 2, 0f), Offset(w / 2, size.height), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
}

/** R114's note under a group; Change gives the Chatelaine category's answer again, its two answers shown in its place. */
@Composable
private fun NoteBox(n: GroupNote, s: Strings, on: ReceiptActions, changing: Boolean, enabled: Boolean) {
    val text = when (n) {
        is GroupNote.NamesDiffer -> s.namesDiffer(n.chatelaine, n.category)
        is GroupNote.Rename -> s.renameInChatelaine(n.chatelaine, n.category)
        is GroupNote.Added -> s.addedAsCategory(n.name)
    }
    Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).edged(LocalPalette.current.edge)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Txt(text, TesoriereType.small)
            if (n !is GroupNote.NamesDiffer) {
                if (changing) Answers(n.chatelaineId, on, enabled)
                else Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
                    QuietButton(s.change, enabled, Modifier.testTag("change-${n.chatelaineId}")) { on.change(n.chatelaineId) }
                }
            }
        }
    }
}

/** A group's head (the mockups' `group`): the category and its subtotal, a rule above. */
@Composable
private fun GroupHead(name: String, total: String) {
    Box(Modifier.fillMaxWidth().ruleAbove().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Line2({ Txt(name, TesoriereType.strong) }, { Txt(total, TesoriereType.strong, align = TextAlign.End) })
    }
}

/** A line of the receipt: `2 × Milk, 1 l` and its price; a tap moves it (SPEC R31). */
@Composable
private fun LineRow(v: ReviewView, i: Int, lang: Lang, on: ReceiptActions) {
    val s = LocalStrings.current
    val l = v.file.lines[i]
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("line-$i")
            .clickable(source, LocalIndication.current, enabled = !v.writing, role = Role.Button) { on.moveLine(i) }.padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Line2({ Txt(s.lineLabel(l.name, l.pack, l.quantity)) }, { Txt("${MoneyText.format(l.pricePaid, lang)} ›", align = TextAlign.End) })
    }
}

/** The source as a field (the mockups' `field` with `From` over the source's name); it opens the source picker (SPEC R35). */
@Composable
private fun SourceField(name: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dims.control).testTag("source")
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .clip(TesoriereShapes.field).background(p.surface)
            .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) }
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(s.from, TesoriereType.small, p.secondary)
            Txt(name)
        }
        Txt("▾", color = p.secondary)
    }
}

/**
 * The payment recorded from a bank row that meets the receipt (SPEC R114, R118; mockups
 * `receipt-pair-available`, `receipt-pair-difference`): equal totals read as the statement's
 * suggestion does; a difference names the row and asks for the difference's category first (SPEC R39).
 */
@Composable
private fun PairBox(o: PairOffer, v: ReviewView, lang: Lang, on: ReceiptActions) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val day = DateText.dayShort(o.day, lang)
    val acts = @Composable {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            QuietButton(s.notThis, !v.writing, Modifier.testTag("not-this")) { on.notThis(o.paymentId) }
            SecondaryButton(s.pair, o.canPair, Modifier.testTag("pair")) { on.pair(o.paymentId) }
        }
    }
    val box = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("pair-box")
    if (o.difference == 0L) {
        Box(box.edged(p.bar)) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)) {
                Txt(s.bankRowToPair, TesoriereType.small, p.secondary)
                Line2({ Txt(s.nameAndDay(o.bankText, day), TesoriereType.strong) }, { Txt(MoneyText.format(-o.amount, lang), align = TextAlign.End) })
                Txt(s.fromTheBank(o.categories.map { c -> c?.let(v.names::get) ?: s.uncategorised }), TesoriereType.small, p.secondary)
                acts()
            }
        }
    } else {
        Box(box.edged(p.edge, dashed = true)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Txt(s.bankRowToPair, TesoriereType.small, p.secondary)
                Txt(s.pairsWithBankRow(o.bankText, day, MoneyText.format(o.amount, lang)))
                Line2(
                    { Txt(s.difference(MoneyText.format(o.difference, lang, signed = true)), TesoriereType.small) },
                    { Field(o.differenceCategoryId?.let(v.names::get) ?: s.fileUnder, Modifier.widthIn(min = 168.dp, max = 220.dp).testTag("difference"), !v.writing, on.fileDifference) },
                    Modifier.padding(top = 8.dp),
                )
                acts()
            }
        }
    }
}

/**
 * The bank row a review opened from Pair by hand pairs with, when its amount differs from the
 * receipt's total (SPEC R39, R40): the row named, the difference and its field, as the difference
 * box of a pair offered reads, with no Pair or Not this: Record pairs it, and stays off until the
 * difference is filed. A pair that can no longer be recorded says so in its place (SPEC R119).
 */
@Composable
private fun BankDifference(b: BankPairView, v: ReviewView, lang: Lang, on: ReceiptActions) {
    if (b.difference == 0L && !b.gone) return
    val s = LocalStrings.current
    val p = LocalPalette.current
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("pair-box").edged(p.edge, dashed = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Txt(s.bankRowToPair, TesoriereType.small, p.secondary)
            Txt(s.pairsWithBankRow(b.text, DateText.dayShort(b.day, lang), MoneyText.format(b.amount, lang)))
            // refused or stale: the mocked line says so, Record stays off and Close stays on
            if (b.gone) Txt(s.pairGone, modifier = Modifier.padding(top = 8.dp).testTag("pair-gone"))
            else if (b.difference != 0L) Line2(
                { Txt(s.difference(MoneyText.format(b.difference, lang, signed = true)), TesoriereType.small) },
                { Field(b.differenceCategoryId?.let(v.names::get) ?: s.fileUnder, Modifier.widthIn(min = 168.dp, max = 220.dp).testTag("difference"), !v.writing, on.fileDifference) },
                Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** The PC's Records as (mockup `receipt-review`): the parts the payment would have, lines in no category by their Chatelaine name. */
@Composable
private fun Records(v: ReviewView, lang: Lang) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxWidth().background(LocalPalette.current.surface)) {
        SectionHead(s.recordsAs, MoneyText.format(v.file.totalPaid, lang))
        v.records.forEach { r -> FigureRow(if (r.noCategory) s.noCategoryYet(r.name ?: "") else r.name ?: s.uncategorised, MoneyText.format(r.amount, lang)) }
    }
}

/**
 * A step of the review (SPEC R16; mockups `move-line`, `move-line-unlinked`, `link-category`,
 * `add-chatelaine-category`, `pick-source`, `file-difference`): a pick changes the review and
 * closes. A step whose subject is gone (a line, a bank row) closes.
 */
@Composable
private fun ReceiptStep(step: Screen.ReceiptStep, v: ReviewView, review: ReceiptReviewModel, d: ProfileData, today: LocalDate, phone: Boolean, lang: Lang, close: () -> Unit) {
    val s = LocalStrings.current
    val r = v.review
    val ym = today.ymKey()
    val choices = { all: Boolean ->
        val cats = if (all) v.names.keys.toList() else d.categories.map { it.id }
        cats.map { id -> CategoryChoice(id, v.names[id] ?: "", Spent.of(d, id, ym), d.categories.firstOrNull { it.id == id }?.planned ?: 0L) }
    }
    val width = 420.dp
    when (step.what) {
        ReceiptStepKind.MOVE_LINE -> {
            val l = r.file.lines.getOrNull(step.line) ?: return Gone(close)
            val now = r.lineCategories[step.line]
            val name = l.categoryName.trim()
            val line = Named.of { n ->
                val where = now?.let { s.nowIn(v.names[it]?.let(n) ?: s.uncategorised) } ?: s.inNoCategoryYet
                s.dot(s.dot(s.lineLabel(n(l.name), l.pack?.let(n), l.quantity), MoneyText.format(l.pricePaid, lang)), where)
            }
            CategoryPicker(choices(true), now, line, phone, lang,
                onPick = { review.moveLine(step.line, it); close() }, onNew = null, onClose = close, width = width, title = s.moveALine,
                note = if (l.categoryId in v.unlinked) s.movesStaysUnlinked(name) else s.movesKeepsLink(name))
        }
        ReceiptStepKind.LINK -> {
            val lines = r.file.lines.filter { it.categoryId == step.chatelaineId }
            val name = lines.firstOrNull()?.categoryName?.trim() ?: return Gone(close)
            CategoryPicker(choices(false), r.newLinks[step.chatelaineId], s.chatelaineCategoryWith(lines.size), phone, lang,
                onPick = { review.link(step.chatelaineId, it); close() }, onNew = null, onClose = close, width = width,
                title = Named.of { s.linkNamed(it(name)) }, note = s.linkNote(name))
        }
        ReceiptStepKind.ADD -> {
            val name = r.file.lines.firstOrNull { it.categoryId == step.chatelaineId }?.categoryName?.trim() ?: return Gone(close)
            AddChatelaineCategory(name, phone, lang, width, onAdd = { review.addAsNew(step.chatelaineId); close() }, onClose = close)
        }
        ReceiptStepKind.SOURCE -> SourcePicker(
            d.savings.amount, d.goals.map { GoalChoice(it.id, it.name, it.saved) }, r.source, r.file.totalPaid, phone, lang,
            onPick = { review.setSource(it); close() }, onClose = close, width = width,
        )
        ReceiptStepKind.DIFFERENCE -> {
            // the pair offered, or the bank row a review from Pair by hand pairs with (SPEC R39, R40)
            val (difference, current) = v.pair?.takeIf { it.difference != 0L }?.let { it.difference to it.differenceCategoryId }
                ?: v.bankPair?.takeIf { it.difference != 0L }?.let { it.difference to it.differenceCategoryId } ?: return Gone(close)
            // the line names the receipt, as the mockup's shape does: `−€0.40 · Esselunga, 9 Dec`
            val line = Named.of { n -> s.dot(MoneyText.format(difference, lang, signed = true), s.nameAndDay(n(r.file.store), DateText.dayShort(r.file.date, lang))) }
            CategoryPicker(choices(false), current, line, phone, lang,
                onPick = { review.fileDifference(it); close() }, onNew = null, onClose = close, width = width, title = s.fileTheDifference)
        }
    }
}

/** A step with nothing left to act on goes back to the review. */
@Composable
private fun Gone(close: () -> Unit) {
    LaunchedEffect(Unit) { close() }
}

/**
 * A Chatelaine category added as a new category (mockup `add-chatelaine-category`): its name and its
 * plan are shown, not edited, since the engine adds it with the Chatelaine name and 0.00 (SPEC R114).
 */
@Composable
private fun AddChatelaineCategory(name: String, phone: Boolean, lang: Lang, width: Dp, onAdd: () -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val add = @Composable { PrimaryAction(s.addNamed(name), true, Modifier.testTag("add"), onAdd) }
    PickerFrame(s.addACategory, s.fromChatelaine, phone, onClose, add, width) {
        Shown(s.name) { Txt(name, TesoriereType.strong) }
        Shown(s.planPerMonth) { Txt(MoneyText.format(0, lang)) }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) { Txt(s.filedHere(name), TesoriereType.small, p.secondary) }
    }
}

/** A value shown, not edited, with its small label above it (the mockups' `row rule-b` holding a `small`). */
@Composable
private fun ColumnScope.Shown(label: String, value: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt(label, TesoriereType.small, LocalPalette.current.secondary)
        value()
    }
}
