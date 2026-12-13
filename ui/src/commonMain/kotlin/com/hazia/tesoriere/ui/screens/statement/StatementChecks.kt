package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.statements.SetAsideReason
import com.hazia.tesoriere.ui.components.NoteRow
import com.hazia.tesoriere.ui.components.PayeePicker
import com.hazia.tesoriere.ui.screens.entry.payeesUsed
import com.hazia.tesoriere.ui.screens.ledger.categoryName
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.screens.scifin.TextEntry
import com.hazia.tesoriere.ui.state.RowView
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.DatePicker
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.Tick
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.state.BreakView
import com.hazia.tesoriere.ui.state.Checks
import com.hazia.tesoriere.ui.state.StatementView
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Named
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/**
 * What the statement's checks put above its rows (SPEC R150, R151; mockups `statement-no-balance`,
 * `statement-account`, `statement-between`): the line saying the file gives no balance; the question
 * of which bank account it is, with the accounts named before and New bank account; and the account
 * it is of with Change, over the note from its previous statement and Dismiss.
 */
@Composable
internal fun ChecksHead(c: Checks, lang: Lang, enabled: Boolean, onPick: (String) -> Unit, onNew: () -> Unit, onChange: () -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    if (c.noBalance) {
        Box(Modifier.fillMaxWidth().ruleBelow().padding(16.dp).testTag("no-balance")) { Txt(s.noBalance, TesoriereType.small) }
    }
    if (c.askAccount) {
        Column(Modifier.fillMaxWidth().ruleBelow().padding(16.dp).testTag("account-ask")) {
            Txt(s.whichAccount, TesoriereType.strong)
            Txt(s.whichAccountExplain, TesoriereType.small, p.secondary)
            for (a in c.accounts) {
                PickRow(a.name, s.lastStatement(DateText.dayShort(a.day, lang), MoneyText.format(a.closing, lang)), false) { if (enabled) onPick(a.name) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                SecondaryButton(s.newBankAccount, enabled, Modifier.testTag("account-new"), onNew)
            }
        }
    }
    // the account the statement is of, with Change, whenever it has one and the question is not asked (gap scan 23)
    val account = c.account?.takeIf { !c.askAccount } ?: return
    Row(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(s.bankAccount + " " + account, TesoriereType.small, modifier = Modifier.weight(1f))
        QuietButton(s.change, enabled, Modifier.testTag("account-change"), onChange)
    }
    val since = c.sinceLast ?: return
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).edged(p.edge).testTag("between-note")) {
        Txt(
            s.betweenNote(since.account, DateText.dayShort(since.day, lang), MoneyText.format(since.kept, lang), MoneyText.format(since.start, lang),
                MoneyText.format(abs(since.difference), lang).takeIf { since.difference < 0 },
                MoneyText.format(since.difference, lang).takeIf { since.difference > 0 }),
            TesoriereType.small, modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { QuietButton(s.dismiss, enabled, Modifier.testTag("dismiss"), onDismiss) }
    }
}

/**
 * What a break shows under its row (SPEC R150, R152, R154; mockups `statement-balance-break`,
 * `statement-file-incomplete`): while open, the box saying where the balances break, with Add the
 * missing row and Set aside as file incomplete; once set aside, the note of it with Change.
 */
@Composable
internal fun BreakBox(b: BreakView, lang: Lang, enabled: Boolean, onAdd: () -> Unit, onAside: () -> Unit, onUndo: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val missing = MoneyText.format(abs(b.missing), lang)
    if (b.aside != null) {
        Column(Modifier.padding(start = 48.dp, end = 16.dp, bottom = 12.dp).edged(p.edge).testTag("break-aside")) {
            Txt(s.missingAside(missing, b.aside), TesoriereType.small, modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { QuietButton(s.change, enabled, Modifier.testTag("break-undo"), onUndo) }
        }
        return
    }
    if (!b.open) return
    Column(Modifier.padding(start = 48.dp, end = 16.dp, bottom = 12.dp).edged(p.edge, dashed = true).testTag("break")) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Txt(s.balancesBreakHere, TesoriereType.strong)
            Txt(s.breakLine(MoneyText.format(b.fileBalance, lang), MoneyText.format(b.rowsBalance, lang), missing.takeIf { b.missing < 0 }, missing.takeIf { b.missing > 0 }),
                TesoriereType.small)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(s.addMissingRow, enabled, Modifier.testTag("break-add"), onAdd)
                QuietButton(s.setAsideIncomplete, enabled, Modifier.testTag("break-aside-open"), onAside)
            }
        }
    }
}

/**
 * A row added by hand (SPEC R152; mockup `statement-missing-added`): ticked, its day and that it was added by hand,
 * with Remove where a bank row has Pair by hand, which takes it out and brings the break back; an outflow's category
 * stays a live field (owner, 2026-12-13).
 */
@Composable
internal fun AddedRowItem(r: RowView, v: StatementView, lang: Lang, onCategory: () -> Unit, onRemove: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val enabled = !v.writing
    Column(Modifier.fillMaxWidth().ruleBelow().testTag("added-row")) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tick(true, Modifier, enabled = false) {}
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Line2({ Txt(r.row.description, TesoriereType.strong) }, { Txt(MoneyText.format(r.row.amount, lang, signed = true)) })
                Line2(
                    { Txt(s.dot(s.dot(DateText.rowDay(r.row.date, lang), s.statusAddedByHand), s.toRecordLower), TesoriereType.small, p.secondary) },
                    { QuietButton(s.remove, enabled, Modifier.testTag("added-remove"), onRemove) },
                )
                if (r.row.amount < 0) {
                    Field(r.categoryId?.let { v.names[it] } ?: s.fileUnder, Modifier.padding(top = 8.dp).testTag("added-category"), enabled, onCategory)
                }
            }
        }
    }
}

/**
 * Add the missing row (SPEC R152; mockups `missing-row`, `statement-missing-payee`, `statement-missing-row-in`):
 * the money the file misses, fixed; the day, long, the break's own to start with, picked from the row before's day
 * to the break's (gap scan 19); the payee, picked as Add payment's is; the category; and Add this row, off until a
 * payee and a category are given. Money in goes to Savings as an `INCOMING` row does, which offers no field: no
 * category is asked for it, and the line says where it goes (owner, 2026-12-13).
 */
@Composable
internal fun MissingRow(
    m: StatementModel, d: ProfileData, b: BreakView, choices: List<CategoryChoice>, today: LocalDate, phone: Boolean, lang: Lang, width: Dp, close: () -> Unit,
) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var day by remember(b.key) { mutableStateOf(b.at.date) }
    var payee by remember(b.key) { mutableStateOf("") }
    var category by remember(b.key) { mutableStateOf<String?>(null) }
    var sub by remember(b.key) { mutableStateOf<String?>(null) }
    val line = Named.of { n -> s.whereBreaks(n(b.at.description), DateText.dayShort(b.at.date, lang)) }
    val inflow = b.missing > 0
    when (sub) {
        "day" -> return DatePicker(day, today, line, phone, lang, onPick = { day = it; sub = null }, onClose = { sub = null }, width = width, range = b.from..b.at.date)
        "category" -> return CategoryPicker(choices, category, line, phone, lang, onPick = { category = it; sub = null }, onNew = null, onClose = { sub = null }, width = width)
        // Add payment's payee picker: the text typed, then the payees used before (owner, 2026-12-13)
        "payee" -> return PayeePicker(
            payee,
            { typed ->
                payeesUsed(d, typed).map { u ->
                    val last = s.lastOn(DateText.dayMonth(u.last, lang))
                    u.payee to (if (u.categoryId != null) s.dot(categoryName(d, u.categoryId, s), last) else last)
                }
            },
            phone, onUse = { payee = it; sub = null }, onClose = { sub = null }, width = width,
        )
    }
    val ok = payee.isNotBlank() && (inflow || category != null)
    PickerFrame(s.addMissingRow, line, phone, close, {
        PrimaryAction(s.addThisRow, ok, Modifier.testTag("missing-save")) { m.addMissing(b.at, day, b.missing, payee, category.takeIf { !inflow }); close() }
    }, width) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column { Txt(s.amount, TesoriereType.small, p.secondary); Txt(MoneyText.format(b.missing, lang, signed = true), TesoriereType.title) }
            Column { Txt(s.day, TesoriereType.small, p.secondary); Field(DateText.dayLong(day, lang, today.year), Modifier.testTag("missing-day")) { sub = "day" } }
            Column { Txt(s.payee, TesoriereType.small, p.secondary); Field(payee, Modifier.testTag("missing-payee")) { sub = "payee" } }
            if (!inflow) Column {
                Txt(s.fileUnderTitle, TesoriereType.small, p.secondary)
                Field(category?.let { id -> choices.firstOrNull { it.id == id }?.name } ?: s.fileUnder, Modifier.testTag("missing-category")) { sub = "category" }
            }
            else Txt(s.statusMoneyIn, TesoriereType.small, p.secondary)
            Txt(s.addedNote, TesoriereType.small, p.secondary)
        }
    }
}

/** The difference set aside as File incomplete (SPEC R150, R154; mockup `file-incomplete`): what that does, the note it needs, and Set aside. */
@Composable
internal fun FileIncomplete(m: StatementModel, b: BreakView, phone: Boolean, lang: Lang, width: Dp, close: () -> Unit) {
    val s = LocalStrings.current
    var note by remember(b.key) { mutableStateOf(b.aside ?: "") }
    val amount = MoneyText.format(abs(b.missing), lang)
    val line = Named.of { n -> s.missingAt(amount, n(b.at.description), DateText.dayShort(b.at.date, lang)) }
    PickerFrame(s.fileIncomplete, line, phone, close, {
        PrimaryAction(s.setAsideAmount(amount), note.isNotBlank(), Modifier.testTag("incomplete-save")) { m.setAsideBreak(b.at, note); close() }
    }, width) {
        NoteRow(s.incompleteExplain(amount))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Txt(s.note, TesoriereType.small, LocalPalette.current.secondary)
            TextEntry(note, { note = it }, password = false, tag = "note")
        }
    }
}

/** A new bank account's name (SPEC R151; mockup `statement-account-new`): the name, what it is for, and Use this name. */
@Composable
internal fun NewAccount(m: StatementModel, phone: Boolean, width: Dp, close: () -> Unit) {
    val s = LocalStrings.current
    var name by remember { mutableStateOf("") }
    PickerFrame(s.newBankAccount, m.name, phone, close, {
        PrimaryAction(s.useThisName, name.isNotBlank(), Modifier.testTag("account-save")) { m.nameAccount(name); close() }
    }, width) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Txt(s.name, TesoriereType.small, LocalPalette.current.secondary)
            TextEntry(name, { name = it }, password = false, tag = "account-name")
        }
        NoteRow(s.newAccountExplain)
    }
}

/**
 * Why a row is left out (SPEC R154; mockups `statement-set-aside-reason`, `statement-set-aside-note`):
 * what setting a row aside does, then the four reasons, each with its line; a tap on one of the
 * first three sets the row aside and closes. Other stays, alone, with the note it needs and the
 * action that sets the row aside, off until a note is typed.
 */
@Composable
internal fun Reasons(m: StatementModel, r: RowView, phone: Boolean, lang: Lang, width: Dp, close: () -> Unit) {
    val s = LocalStrings.current
    val other = r.reason?.reason == SetAsideReason.OTHER
    var note by remember(r.key) { mutableStateOf(r.reason?.note ?: "") }
    val action: (@Composable () -> Unit)? = if (!other) null else {
        {
            PrimaryAction(s.setAsideAmount(MoneyText.format(abs(r.row.amount), lang)), note.isNotBlank(), Modifier.testTag("aside-save")) {
                m.setAside(r.key, SetAsideReason.OTHER, note.trim())
                close()
            }
        }
    }
    PickerFrame(s.whyLeftOut, rowLine(s, r, lang), phone, close, action, width) {
        if (other) {
            PickRow(s.reasonOther, s.reasonOtherSub, true) {}
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Txt(s.note, TesoriereType.small, LocalPalette.current.secondary)
                TextEntry(note, { note = it }, password = false, tag = "note")
            }
            return@PickerFrame
        }
        NoteRow(s.setAsideExplain)
        for ((reason, label, sub) in listOf(
            Triple(SetAsideReason.BETWEEN_OWN_ACCOUNTS, s.reasonOwnAccounts, s.reasonOwnAccountsSub),
            Triple(SetAsideReason.NOT_MINE, s.reasonNotMine, s.reasonNotMineSub),
            Triple(SetAsideReason.ALREADY_COUNTED, s.reasonCounted, s.reasonCountedSub),
        )) {
            PickRow(label, sub, r.reason?.reason == reason) { m.setAside(r.key, reason, null); close() }
        }
        PickRow(s.reasonOther, s.reasonOtherSub, false) { m.setAside(r.key, SetAsideReason.OTHER, null) }
    }
}
