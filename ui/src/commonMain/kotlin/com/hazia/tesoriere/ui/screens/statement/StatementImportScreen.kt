package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.statements.SetAsideReason
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.ConfirmDialog
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.PromptDialog
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SaveFailedLine
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Tick
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.state.BankPairTarget
import com.hazia.tesoriere.ui.state.PairBox
import com.hazia.tesoriere.ui.state.RowLook
import com.hazia.tesoriere.ui.state.RowView
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.state.StatementStep
import com.hazia.tesoriere.ui.state.StatementStepKind
import com.hazia.tesoriere.ui.state.StatementView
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
 * What the import's buttons do (SPEC R16 Statement import): Close and Record, a row's tick, its
 * File under field and Pair by hand, and a pair's Not this, Pair and its two fields (the
 * difference, a category in place of one deleted).
 */
data class StatementActions(
    val close: () -> Unit,
    val record: () -> Unit,
    val tick: (String, Boolean) -> Unit,
    val category: (String) -> Unit,
    val pairByHand: (String) -> Unit,
    val notThis: (String) -> Unit,
    val pair: (String) -> Unit,
    val difference: (String) -> Unit,
    val replace: (String) -> Unit,
    val nav: PlaceNav,
    /** A row left unticked: its reason's field opens the reasons (SPEC R154). */
    val reason: (String) -> Unit = {},
    /** The statement checks' actions (SPEC R150, R151, R152): a step opened for a row, and the account's question and note. */
    val step: (StatementStepKind, String) -> Unit = { _, _ -> },
    val nameAccount: (String) -> Unit = {},
    val changeAccount: () -> Unit = {},
    val dismissNote: () -> Unit = {},
    /** Remove on a File incomplete, by its break's row key: takes back only it (SPEC R154). */
    val undoAside: (String) -> Unit = {},
    /** Remove on a row added by hand, by its own key (SPEC R152). */
    val removeAdded: (String) -> Unit = {},
)

/**
 * The statement import and its steps, from [screen] (SPEC R16 Statement import): a file that gave
 * no bank row is one page saying so, with Pick another file, on the PC a dialog over [behind], This
 * month; otherwise the rows, and a step on the phone as a task screen, on the PC a panel beside
 * them. The Goal-short question (SPEC R54) is a dialog over the import. [go] opens a step, [back]
 * closes one; the import itself leaves through its model, whose [StatementModel.done] the app
 * watches. [trashed] names the categories in the Trash, for a pair whose category was deleted.
 * [openWaiting] opens a waiting receipt's review from Pair by hand (SPEC R40), which offers [waiting].
 */
@Composable
fun StatementScreens(
    m: StatementModel,
    d: ProfileData,
    trashed: Map<String, String>,
    screen: Screen,
    today: LocalDate,
    phone: Boolean,
    lang: Lang,
    go: (Screen) -> Unit,
    back: () -> Unit,
    nav: PlaceNav,
    behind: @Composable () -> Unit,
    pickAnother: () -> Unit,
    openWaiting: (ReceiptFile, BankPairTarget) -> Unit,
    /** The receipts waiting in the folder, as collected by the app. */
    waiting: List<ReceiptFile> = emptyList(),
) {
    if (m.step == StatementStep.NO_ROWS) return NoRows(m.name, phone, { m.close() }, pickAnother, behind)
    // worked out once per Profile shown and import state, not on every recomposition
    // the review follows the Profile shown: built again when it changes, and once a write is over
    LaunchedEffect(m, d, m.writing) { m.refresh(d) }
    val view by remember(m, d) { derivedStateOf { m.view(d) } }
    val v = view ?: return
    val step = screen as? Screen.StatementStep
    val on = StatementActions(
        close = { m.close() },
        record = m::confirm,
        tick = m::tick,
        category = { go(Screen.StatementStep(StatementStepKind.CATEGORY, it)) },
        pairByHand = { m.openHand(it); go(Screen.StatementStep(StatementStepKind.PAIR_BY_HAND, it)) },
        notThis = m::notThis,
        pair = m::askPair,
        difference = { go(Screen.StatementStep(StatementStepKind.DIFFERENCE, it)) },
        replace = { go(Screen.StatementStep(StatementStepKind.REPLACE, it)) },
        nav = nav,
        reason = { go(Screen.StatementStep(StatementStepKind.REASON, it)) },
        step = { kind, key -> go(Screen.StatementStep(kind, key)) },
        nameAccount = m::nameAccount,
        changeAccount = m::changeAccount,
        dismissNote = m::dismissNote,
        // Remove on a File incomplete takes back only it; the rows added there stay (mockup `statement-rest-aside`)
        undoAside = { key -> v.checks.breaks.firstOrNull { it.key == key }?.let { m.undoAside(it.id) } },
        removeAdded = m::removeAdded,
    )
    val panel: (@Composable () -> Unit)? = step?.let { s ->
        { StatementStepPanel(s, v, m, d, today, phone, lang, back, openWaiting, waiting) }
    }
    if (step != null && phone) return panel!!()
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize()) {
        // Pair by hand carries its own action, which stands in for Record on the PC (mockup `pair-by-hand`)
        val panelAction = step?.what == StatementStepKind.PAIR_BY_HAND && m.handChoices(step.key, waiting).isNotEmpty()
        StatementImportScreen(v, phone, lang, on, panel, panelAction, trashed)
        m.goalAsk?.let { g ->
            val rest = MoneyText.format(g.short.fromSavings, lang)
            ConfirmDialog(s.goalHolds(g.short.goal, MoneyText.format(g.short.holds, lang)), s.goalShortBody(rest), s.takeFromSavings(rest), s.changeThePayment,
                onStay = m::takeFromSavings, onLeave = m::stay)
        }
        // Close with typed work warns first, with R33's dialog (SPEC R16; mockup `statement-close-typed`)
        if (m.asking) ConfirmDialog(s.closeThisStatement,
            s.closeStatementBody(m.addedByHand, m.notesTyped, m.accountTyped, MoneyText.format(m.incompleteTyped, lang).takeIf { m.incompleteTyped != 0L }),
            s.stayInReview, s.closeAndLose, onStay = m::stay, onLeave = m::discardAndClose)
    }
}

/**
 * The import's rows (SPEC R16 Statement import; mockups `statement-import`, `statement-filing`,
 * `statement-paired`, `statement-pair-refused`, `statement-nothing`): on the phone Close top left,
 * the rows, the counts in the strip and Record, naming the rows, the money out and the money in,
 * in the action's spot, with the note that keeps it off above it. On the PC Close and Record at the
 * top right, the rows on the left, and This statement's figures on the right, or [panel], a step,
 * in their place; [panelAction] when the panel carries the one action.
 */
@Composable
fun StatementImportScreen(
    v: StatementView,
    phone: Boolean,
    lang: Lang,
    on: StatementActions,
    panel: (@Composable () -> Unit)? = null,
    panelAction: Boolean = false,
    trashed: Map<String, String> = emptyMap(),
) {
    val s = LocalStrings.current
    val line = Named.of { n -> s.statementLine(n(v.name), DateText.range(v.from, v.to, lang), v.rows.size) }
    val firstBreak = v.checks.breaks.firstOrNull { it.open }
    val note = when {
        v.needCategory > 0 -> s.rowsNeedCategory(v.needCategory)
        v.leftUnticked > 0 -> s.rowsNeedReason(v.leftUnticked)
        // a difference inside the file keeps Record off until it is accounted for (SPEC R150)
        // naming what is still missing, once rows are added (mockup `statement-part`)
        firstBreak != null -> s.breakNote(firstBreak.at.description, MoneyText.format(kotlin.math.abs(firstBreak.left), lang))
        else -> null
    }
    val label = if (v.count == 0 && v.moneySetAside == 0L) s.nothingToRecord
    else s.recordRows(v.count, MoneyText.format(v.moneyOut, lang).takeIf { v.moneyOut != 0L }, MoneyText.format(v.moneyIn, lang).takeIf { v.moneyIn != 0L },
        MoneyText.format(v.moneySetAside, lang).takeIf { v.moneySetAside != 0L })
    val record: @Composable () -> Unit = { PrimaryAction(label, v.canRecord, Modifier.testTag("record"), on.record) }
    val rows: @Composable (Modifier) -> Unit = { mod ->
        LazyColumn(mod) {
            item(key = "checks") {
                ChecksHead(v.checks, lang, !v.writing, on.nameAccount, { on.step(StatementStepKind.ACCOUNT, "") }, on.changeAccount, on.dismissNote)
            }
            items(v.rows, key = { it.key }) { r ->
                // a row can carry two breaks, its own and the closing line's, each with its box (SPEC R150)
                val brs = v.checks.breaks.filter { it.rowKey == r.key }
                Column {
                    // the rows added by hand stand just above the row where the balances break, the newest on top (SPEC R152)
                    for (b in brs) b.added.forEach { a ->
                        AddedRowItem(a, v, lang, { on.step(StatementStepKind.ADDED_CATEGORY, a.key) }, { on.removeAdded(a.key) })
                    }
                    BankRowItem(r, v, lang, on, trashed)
                    for (b in brs) {
                        BreakBox(b, lang, !v.writing, { on.step(StatementStepKind.MISSING, b.key) }, { on.step(StatementStepKind.INCOMPLETE, b.key) }, { on.undoAside(b.key) })
                    }
                }
            }
        }
    }
    if (phone) {
        val strip = s.statementStrip(v.count, v.pairsWaiting, v.recordedAlready, v.leftUnticked, v.setAside,
            MoneyText.format(v.checks.asideMoney, lang).takeIf { v.checks.asideMoney != 0L }, v.setAsideBefore)
        PhoneFrame(
            s.bankStatement, line, HeaderAction(s.close, "close", !v.writing, on.close), emptyList(), null, {},
            { Txt(strip, TesoriereType.small, modifier = Modifier.weight(1f).testTag("strip-text")) },
            {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (v.failed) SaveFailedLine() else if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.testTag("record-note"))
                    record()
                }
            },
        ) { rows(Modifier.fillMaxSize()) }
        return
    }
    PcFrame(s.bankStatement, line, {
        QuietButton(s.close, !v.writing, Modifier.testTag("close"), on.close)
        if (!panelAction) record()
    }, Place.THIS_MONTH, on.nav.onPlace, on.nav.onSettings) {
        PcCols {
            rows(Modifier.weight(1f).fillMaxHeight().background(LocalPalette.current.surface))
            if (panel != null) panel()
            else Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                Summary(v, lang, note)
            }
        }
    }
}

/** This statement's figures on the PC (mockup `statement-import`): each count and sum, those at zero left out, and the note that keeps Record off. */
@Composable
private fun Summary(v: StatementView, lang: Lang, note: String?) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxWidth().background(LocalPalette.current.surface).testTag("summary")) {
        SectionHead(s.thisStatement)
        if (v.count > 0) FigureRow(s.toRecordTicked, "${v.count}")
        if (v.moneyOut != 0L) FigureRow(s.moneyOut, MoneyText.format(v.moneyOut, lang))
        if (v.movedIntoGoals != 0L) FigureRow(s.movedIntoGoals, MoneyText.format(v.movedIntoGoals, lang))
        if (v.moneyIn != 0L) FigureRow(s.moneyInToSavings, MoneyText.format(v.moneyIn, lang))
        if (v.checks.difference != 0L) FigureRow(s.differenceInFile, MoneyText.format(v.checks.difference, lang))
        if (v.moneySetAside != 0L) FigureRow(s.moneySetAside, MoneyText.format(v.moneySetAside, lang))
        if (v.checks.added > 0) FigureRow(s.addedByHand, "${v.checks.added}")
        // what is left at a break a row was added at, signed (mockups `statement-part`, `statement-over`)
        v.checks.leftToAdd?.let { FigureRow(s.leftToAdd, MoneyText.format(it, lang, signed = true)) }
        if (v.setAsideBefore > 0) FigureRow(s.setAsideBefore, "${v.setAsideBefore}")
        if (v.pairsWaiting > 0) FigureRow(s.pairsWaiting, "${v.pairsWaiting}")
        if (v.paired > 0) FigureRow(s.paired, "${v.paired}")
        if (v.recordedAlready > 0) FigureRow(s.recordedAlready, "${v.recordedAlready}")
        if (v.failed) SaveFailedLine(Modifier.padding(16.dp)) else if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(16.dp).testTag("record-note"))
    }
}

private fun status(s: Strings, look: RowLook): String = when (look) {
    RowLook.PAIR_SUGGESTED -> s.statusPairSuggested
    RowLook.PAIR_DIFFERENCE -> s.statusFileDifference
    RowLook.PAIRED -> s.statusPaired
    RowLook.TO_RECORD -> s.statusToRecord
    RowLook.MONEY_IN -> s.statusMoneyIn
    RowLook.RECORDED_ALREADY -> s.statusRecordedAlready
    RowLook.RECURRING -> s.statusRecurring
    RowLook.LEFT_UNTICKED -> s.statusLeftUnticked
    RowLook.SET_ASIDE -> s.statusSetAside
    RowLook.SET_ASIDE_BEFORE -> s.statusSetAsideBefore
    RowLook.ADDED -> s.dot(s.statusAddedByHand, s.toRecordLower)
}

/** A reason's name (SPEC R154; mockups `statement-set-aside-reason`): File incomplete is never a row's. */
internal fun reasonName(s: Strings, r: SetAsideReason): String = when (r) {
    SetAsideReason.BETWEEN_OWN_ACCOUNTS -> s.reasonOwnAccounts
    SetAsideReason.NOT_MINE -> s.reasonNotMine
    SetAsideReason.ALREADY_COUNTED -> s.reasonCounted
    SetAsideReason.OTHER, SetAsideReason.FILE_INCOMPLETE -> s.reasonOther
}

/** A bank row's own line: `FARMACIA CENTRALE · 9 Dec · −€12.00` (mockups `statement-pick-category`, `pair-by-hand`). */
internal fun rowLine(s: Strings, r: RowView, lang: Lang): Named = Named.of { n ->
    s.dot(s.dot(n(r.row.description), DateText.dayShort(r.row.date, lang)), MoneyText.format(r.row.amount, lang, signed = true))
}

/**
 * One bank row (the mockups' `bank`): its tick, or none on a pair; its text and amount; its day and
 * status, with Pair by hand on a row to record; the File under field of an outflow to record; and
 * under it the pair's box, or the line that says the pair can no longer be recorded.
 */
@Composable
private fun BankRowItem(r: RowView, v: StatementView, lang: Lang, on: StatementActions, trashed: Map<String, String>) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val enabled = !v.writing
    Column(Modifier.fillMaxWidth().ruleBelow().testTag("row")) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.tick != null) Tick(r.ticked, Modifier.testTag("tick"), duplicate = r.duplicate, enabled = enabled) { on.tick(r.key, it) }
            else Spacer(Modifier.size(Dims.control))
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Line2({ Txt(r.row.description, TesoriereType.strong) }, { Txt(MoneyText.format(r.row.amount, lang, signed = true), align = TextAlign.End) })
                Line2(
                    { Txt(s.dot(DateText.dayShort(r.row.date, lang), status(s, r.look)), TesoriereType.small, p.secondary) },
                    { if (r.pairByHand) QuietButton(s.pairByHand, enabled, Modifier.testTag("pair-by-hand")) { on.pairByHand(r.key) } },
                )
                if (r.field) {
                    // a row moved into a Goal names it in place of a category (SPEC R107; mockup `statement-goal`)
                    val filed = r.intoGoalId?.let { v.goals[it] }?.let(s::intoGoal) ?: r.categoryId?.let(v.names::get) ?: s.fileUnder
                    Field(filed, Modifier.padding(top = 8.dp).testTag("file-under"), enabled) { on.category(r.key) }
                }
                if (r.reasonField) {
                    // Other names its note as typed (mockup `statement-set-aside-other`)
                    val reason = r.reason?.let { a -> a.note?.takeIf { a.reason == SetAsideReason.OTHER && it.isNotBlank() }?.let(s::otherNote) ?: reasonName(s, a.reason) }
                    Field(reason ?: s.whyLeftOut, Modifier.padding(top = 8.dp).testTag("reason"), enabled) { on.reason(r.key) }
                }
            }
        }
        r.box?.let { PairBoxItem(r.key, it, v, lang, on, trashed) }
        if (r.gone) {
            Box(Modifier.padding(start = 48.dp, end = 16.dp, bottom = 12.dp).edged(p.edge).testTag("pair-gone")) {
                Txt(s.pairGone, modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp))
            }
        }
    }
}

/** A box on the surface with a 3 dp line down its left side (the mockups' `sugg`, `diff`). */
@Composable
internal fun Modifier.edged(c: Color, dashed: Boolean = false): Modifier = fillMaxWidth().background(LocalPalette.current.surface).drawBehind {
    val w = 3.dp.toPx()
    if (!dashed) drawRect(c, size = size.copy(width = w))
    else drawLine(c, Offset(w / 2, 0f), Offset(w / 2, size.height), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
}

/**
 * A pair under its row (SPEC R37, R39, R118, R119; mockups `statement-import`,
 * `statement-pair-refused`): equal totals as the suggested receipt, its categories and that pairing
 * records it now; a difference names the receipt and asks its category first; a category deleted
 * since asks one in its place. Not this and Pair, Pair off until nothing is left to file.
 */
@Composable
private fun PairBoxItem(key: String, b: PairBox, v: StatementView, lang: Lang, on: StatementActions, trashed: Map<String, String>) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val enabled = !v.writing
    val day = DateText.dayShort(b.day, lang)
    val name = { id: String? -> id?.let { v.names[it] ?: trashed[it] } ?: s.uncategorised }
    val missing = @Composable {
        if (b.missing.isNotEmpty()) {
            Txt(s.categoryDeletedSince(b.missing.map(name), MoneyText.format(b.missingAmount, lang)), modifier = Modifier.padding(top = 8.dp))
            Field(b.replacementCategoryId?.let(v.names::get) ?: s.fileUnder, Modifier.padding(top = 8.dp).testTag("replace"), enabled) { on.replace(key) }
        }
    }
    val acts = @Composable {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            QuietButton(s.notThis, enabled, Modifier.testTag("not-this")) { on.notThis(key) }
            SecondaryButton(s.pair, b.canPair, Modifier.testTag("pair")) { on.pair(key) }
        }
    }
    val box = Modifier.padding(start = 48.dp, end = 16.dp, bottom = 12.dp).testTag("pair-box")
    if (b.difference == 0L) {
        Box(box.edged(p.bar)) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)) {
                // a payment logged by hand is named as one (SPEC R153; mockup `statement-pair-logged`)
                Txt(if (b.logged) s.suggestedLoggedPayment else s.suggestedReceipt, TesoriereType.small, p.secondary)
                Line2({ Txt(s.nameAndDay(b.store, day), TesoriereType.strong) }, { Txt(MoneyText.format(-b.total, lang, signed = true), align = TextAlign.End) })
                val cats = b.categories.map(name)
                // money in added by hand is filed under no category: its line has nothing to name (SPEC R152)
                if (!(b.logged && cats.isEmpty())) Txt(if (b.logged) s.loggedSuggestionLine(cats) else s.suggestionLine(cats), TesoriereType.small, p.secondary)
                missing()
                acts()
            }
        }
    } else {
        Box(box.edged(p.edge, dashed = true)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Txt(s.pairsWithReceipt(b.store, day, MoneyText.format(b.total, lang)))
                Line2(
                    { Txt(s.difference(MoneyText.format(b.difference, lang, signed = true)), TesoriereType.small) },
                    { Field(b.differenceCategoryId?.let(v.names::get) ?: s.fileUnder, Modifier.widthIn(min = 168.dp, max = 220.dp).testTag("difference"), enabled) { on.difference(key) } },
                    Modifier.padding(top = 8.dp),
                )
                missing()
                acts()
            }
        }
    }
}

/**
 * A step of the import (mockups `statement-pick-category`, `file-difference`, `pair-by-hand`,
 * `pair-by-hand-empty`): a pick changes the import and closes. The import's pickers offer no New
 * category (v1). A step whose row or pair is gone closes.
 */
@Composable
private fun StatementStepPanel(
    step: Screen.StatementStep, v: StatementView, m: StatementModel, d: ProfileData, today: LocalDate, phone: Boolean, lang: Lang,
    close: () -> Unit, openWaiting: (ReceiptFile, BankPairTarget) -> Unit, waiting: List<ReceiptFile>,
) {
    val s = LocalStrings.current
    val ym = today.ymKey()
    val choices = d.categories.map { CategoryChoice(it.id, it.name, Spent.of(d, it.id, ym), it.planned) }
    val width = 440.dp
    // the statement checks' steps (SPEC R150, R151, R152)
    when (step.what) {
        StatementStepKind.ACCOUNT -> return NewAccount(m, phone, width, close)
        StatementStepKind.MISSING, StatementStepKind.INCOMPLETE -> {
            val b = v.checks.breaks.firstOrNull { it.key == step.key }?.takeIf { it.open || it.aside != null } ?: return Gone(close)
            return if (step.what == StatementStepKind.MISSING) { if (b.open) MissingRow(m, d, b, choices, today, phone, lang, width, close) else Gone(close) }
            else FileIncomplete(m, b, phone, lang, width, close)
        }
        // the category of each row added by hand stays a live field (mockup `statement-missing-added`),
        // the step named by the row's own key
        StatementStepKind.ADDED_CATEGORY -> {
            val a = v.checks.breaks.flatMap { it.added }.firstOrNull { it.key == step.key }?.takeIf { it.row.amount < 0 } ?: return Gone(close)
            return CategoryPicker(choices, a.categoryId, rowLine(s, a, lang), phone, lang,
                onPick = { m.fileAdded(a.key, it); close() }, onNew = null, onClose = close, width = width)
        }
        else -> {}
    }
    val r = v.rows.firstOrNull { it.key == step.key } ?: return Gone(close)
    when (step.what) {
        StatementStepKind.CATEGORY -> {
            // an outflow can instead be moved into a Goal, to spend later (SPEC R107, R54; mockup `pick-target`)
            val goals = if (r.row.amount < 0) d.goals else emptyList()
            CategoryPicker(choices, r.categoryId.takeIf { r.intoGoalId == null }, rowLine(s, r, lang), phone, lang,
                onPick = { m.file(r.key, it); close() }, onNew = null, onClose = close, width = width,
                title = if (goals.isEmpty()) null else s.fileUnderTitle,
                extra = if (goals.isEmpty()) null else {
                    {
                        SectionHead(s.moveIntoGoalSection)
                        for (g in goals) {
                            val held = s.goalHeld(MoneyText.format(g.saved, lang))
                            val on = g.id == r.intoGoalId
                            com.hazia.tesoriere.ui.components.PickRow(g.name, if (on) s.dot(held, s.countsInNoSpending) else held, on) { m.moveIntoGoal(r.key, g.id); close() }
                        }
                    }
                })
        }
        StatementStepKind.DIFFERENCE -> {
            val b = r.box?.takeIf { it.difference != 0L } ?: return Gone(close)
            val line = Named.of { n -> s.dot(MoneyText.format(b.difference, lang, signed = true), s.nameAndDay(n(b.store), DateText.dayShort(b.day, lang))) }
            CategoryPicker(choices, b.differenceCategoryId, line, phone, lang,
                onPick = { m.fileDifference(r.key, it); close() }, onNew = null, onClose = close, width = width, title = s.fileTheDifference)
        }
        StatementStepKind.REPLACE -> {
            val b = r.box?.takeIf { it.missing.isNotEmpty() } ?: return Gone(close)
            CategoryPicker(choices, b.replacementCategoryId, rowLine(s, r, lang), phone, lang,
                onPick = { m.replace(r.key, it); close() }, onNew = null, onClose = close, width = width)
        }
        StatementStepKind.REASON -> {
            if (!r.reasonField) return Gone(close)
            Reasons(m, r, phone, lang, width, close)
        }
        StatementStepKind.PAIR_BY_HAND -> {
            if (!r.pairByHand) return Gone(close)
            PairByHand(m, r, waiting, phone, lang, width, v.names, onClose = close) { id ->
                val file = m.pairByHand(r.key, id, waiting)
                val target = file?.let { m.target(r.key) }
                close()
                if (file != null && target != null) openWaiting(file, target)
            }
        }
    }
}

/** A step with nothing left to act on goes back to the import. */
@Composable
private fun Gone(close: () -> Unit) {
    LaunchedEffect(Unit) { close() }
}

/**
 * A file that gave no bank row, or too large to read (mockup `statement-no-rows`): one page saying
 * nothing was recorded, with Pick another file; on the PC a dialog over This month.
 */
@Composable
private fun NoRows(name: String, phone: Boolean, onClose: () -> Unit, pickAnother: () -> Unit, behind: @Composable () -> Unit) {
    val s = LocalStrings.current
    val body = @Composable {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (phone) 16.dp else 0.dp, vertical = 12.dp)) {
            Txt(s.noBankRowsFound, TesoriereType.title)
            Txt(s.statementFormats, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (phone) {
        PhoneFrame(s.bankStatement, Named.of { it(name) }, HeaderAction(s.close, "close", onClose), emptyList(), null, {}, null,
            { SecondaryButton(s.pickAnotherFile, Modifier.fillMaxWidth().testTag("pick-another"), pickAnother) }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { body() }
        }
        return
    }
    PromptDialog(s.bankStatement, name, { PrimaryAction(s.pickAnotherFile, true, Modifier.testTag("pick-another"), pickAnother) }, onClose, behind) { body() }
}
