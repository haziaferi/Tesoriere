package com.hazia.tesoriere.ui.screens.scifin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinRead
import com.hazia.tesoriere.engine.SciFinRefusal
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.ui.components.ButtonRow
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.LocalPrimaryWidth
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SecondaryButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.screens.FigureRow
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.state.SciFinAsk
import com.hazia.tesoriere.ui.state.SciFinFlow
import com.hazia.tesoriere.ui.state.SciFinStep
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * What the import's buttons do: Close, Open the backup with the password typed, Pick another file,
 * a field that asks a category, and Import (SPEC R19).
 */
class SciFinActions(
    val close: () -> Unit,
    val open: (String) -> Unit,
    val pickAnother: () -> Unit,
    val pick: (SciFinAsk) -> Unit,
    val confirm: () -> Unit,
    val nav: PlaceNav,
)

/**
 * The Sci-Fin import (SPEC R16 Sci-Fin import, R19, mockups `scifin-*`) at [flow]'s step. On the
 * phone each step is a task screen. On the PC the password and a refusal are a dialog over
 * [behind], the screen it was opened from; the review is a screen of its own, two columns, with
 * a [panel] beside it while a category is picked or made, whose own action, when [panelAction],
 * stands in for Import.
 */
@Composable
fun SciFinImportScreen(
    flow: SciFinFlow,
    phone: Boolean,
    lang: Lang,
    on: SciFinActions,
    behind: @Composable () -> Unit = {},
    panel: (@Composable () -> Unit)? = null,
    panelAction: Boolean = false,
    /** The import's Profiles are being written: Import is off meanwhile (PR D review, M2). */
    writing: Boolean = false,
    /** False on first run, before a Profile exists: the review's rail has nowhere to go (PR D gap fixes, 5a). */
    railPlaces: Boolean = true,
) {
    when (val step = flow.step) {
        null -> behind()
        SciFinStep.NeedsPassword, is SciFinStep.WrongPassword -> Password(flow, step is SciFinStep.WrongPassword, phone, lang, on, behind)
        is SciFinStep.Refused -> Refusal(flow.name, step.problem, phone, on, behind)
        is SciFinStep.Review -> Review(flow, step.read, phone, lang, on, panel, panelAction, writing, railPlaces)
    }
}

/** A step on the phone: the one frame with Close, the body and the step's action at the foot. */
@Composable
private fun Task(title: String, line: String?, onClose: () -> Unit, action: (@Composable () -> Unit)?, body: @Composable ColumnScope.() -> Unit) {
    val s = LocalStrings.current
    PhoneFrame(title, line, HeaderAction(s.close, "close", onClose), emptyList(), null, {}, null, action) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), content = body)
    }
}

/**
 * A short prompt on the PC (SPEC R16 PC layout): a dialog over the screen it came from, sized to its
 * content: title, line, the body, then the action and Close.
 */
@Composable
private fun Dialog(title: String, line: String, action: @Composable () -> Unit, onClose: () -> Unit, behind: @Composable () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize()) {
        behind()
        Box(
            Modifier.fillMaxSize().background(p.scrim).pointerInput(Unit) { detectTapGestures {} }.padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface)
                    .border(1.dp, p.edge, TesoriereShapes.cut).semantics { dialog() }.verticalScroll(rememberScrollState()).padding(24.dp),
            ) {
                Txt(title, TesoriereType.title)
                Txt(line, TesoriereType.small, p.secondary)
                body()
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CompositionLocalProvider(LocalPrimaryWidth provides Modifier.fillMaxWidth()) { action() }
                    QuietButton(s.close, Modifier.testTag("close"), onClose)
                }
            }
        }
    }
}

/** The password (mockup `scifin-password`): the field, and after a wrong one the line that says so. */
@Composable
private fun Password(flow: SciFinFlow, wrong: Boolean, phone: Boolean, lang: Lang, on: SciFinActions, behind: @Composable () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var typed by remember { mutableStateOf("") }
    // off while the password is tried: the key takes a while (SPEC R133)
    val canOpen = typed.isNotEmpty() && !flow.busy
    val tryIt = { if (canOpen) on.open(typed) }
    val open = @Composable { PrimaryAction(s.openTheBackup, canOpen, Modifier.testTag("open")) { tryIt() } }
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (phone) 16.dp else 0.dp, vertical = 12.dp)) {
            Txt(s.passwordOfBackup, TesoriereType.small, p.secondary)
            TextEntry(typed, { typed = it }, password = true, tag = "password", onDone = tryIt)
            if (wrong) Txt(s.wrongPassword, TesoriereType.small, modifier = Modifier.padding(top = 8.dp).testTag("wrong-password"))
        }
    }
    if (phone) {
        Task(s.importSciFin, flow.name, on.close, open, body)
        return
    }
    Dialog(s.importSciFin, flow.name, open, on.close, behind) {
        // what the file says outside its envelope, before any password (mockup `scifin-password` on Windows)
        SectionHead(s.theBackup, modifier = Modifier.padding(top = 4.dp))
        flow.envelopeExportedAt?.let { FigureRow(s.exported, s.dayAndYear(DateText.dayMonth(it, lang), it.year)) }
        FigureRow(s.encrypted, s.yesWithPassword)
        Txt(s.eachArrivesNew, TesoriereType.small, modifier = Modifier.padding(vertical = 12.dp))
        body()
    }
}

/** A refusal's title and line (SPEC R134, mockups `scifin-refused*`). */
private fun refusalWords(s: Strings, r: SciFinRead.Refused): Pair<String, String?> = when (r.reason) {
    SciFinRefusal.NEWER_SCHEMA -> s.newerSciFin to r.schema?.let { s.newerSchemaLine(it, SciFinImport.HIGHEST_SCHEMA) }
    SciFinRefusal.OTHER_APP -> s.otherApp to s.otherAppLine
    SciFinRefusal.NEWER_FORMAT -> s.newerFormat to s.newerFormatLine
    SciFinRefusal.NOT_A_BACKUP -> s.notABackup to s.notABackupLine
    // PASSWORD_NEEDED and WRONG_PASSWORD are the password's step; the rest is damage
    else -> s.damaged to s.damagedLine
}

/** A file refused whole: what it is, that nothing was imported, and Pick another file. */
@Composable
private fun Refusal(name: String, problem: SciFinRead.Refused, phone: Boolean, on: SciFinActions, behind: @Composable () -> Unit) {
    val s = LocalStrings.current
    val (title, line) = refusalWords(s, problem)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (phone) 16.dp else 0.dp, vertical = 12.dp)) {
            Txt(title, TesoriereType.title)
            if (line != null) Txt(line, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (phone) {
        Task(s.importSciFin, name, on.close, { SecondaryButton(s.pickAnotherFile, Modifier.fillMaxWidth().testTag("pick-another"), on.pickAnother) }, body)
        return
    }
    Dialog(s.importSciFin, name, { PrimaryAction(s.pickAnotherFile, true, Modifier.testTag("pick-another"), on.pickAnother) }, on.close, behind, body)
}

/** The review (mockups `scifin-review`, `scifin-card`): each Profile's counts, then what asks a category, and Import. */
@Composable
private fun Review(
    flow: SciFinFlow, read: SciFinRead.Ok, phone: Boolean, lang: Lang, on: SciFinActions, panel: (@Composable () -> Unit)?, panelAction: Boolean, writing: Boolean,
    railPlaces: Boolean,
) {
    val s = LocalStrings.current
    val line = s.schemaLine(read.version, read.exportedAt?.let { DateText.dayMonth(it, lang) })
    val waiting = flow.waiting()
    val note = if (waiting.isNotEmpty()) s.needCategory(waiting) else null
    val import = @Composable { PrimaryAction(s.importProfiles(read.profiles.size), flow.canConfirm && !writing, Modifier.testTag("import"), on.confirm) }
    val asks = flow.asks()
    if (phone) {
        Task(s.importSciFin, line, on.close, {
            Column(Modifier.fillMaxWidth()) {
                if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(bottom = 4.dp).testTag("scifin-note"))
                import()
            }
        }) {
            Counts(read, lang)
            Asks(read, asks, lang, on)
        }
        return
    }
    val surface = LocalPalette.current.surface
    PcFrame(s.importSciFin, line, {
        QuietButton(s.close, Modifier.testTag("close"), on.close)
        if (!panelAction) import()
    }, null, on.nav.onPlace, on.nav.onSettings, places = railPlaces) {
        PcCols {
            Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) { Counts(read, lang) }
            Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) {
                Asks(read, asks, lang, on)
                if (note != null) Txt(note, TesoriereType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).testTag("scifin-note"))
            }
            if (panel != null) panel()
        }
    }
}

/** Each Profile of the file, arriving as a new one, with its Savings and counts (SPEC R19). */
@Composable
private fun Counts(read: SciFinRead.Ok, lang: Lang) {
    val s = LocalStrings.current
    read.review.profiles.forEach { c ->
        SectionHead(s.arrivesAsNew(c.name))
        // a Profile with its Savings unset reads as Savings does then (SPEC R49; owner, 2026-12-03)
        FigureRow(s.savings, c.savings?.let { MoneyText.format(it, lang) } ?: s.notSetYet)
        FigureRow(s.goals, c.goals.toString())
        FigureRow(s.categories, c.categories.toString())
        FigureRow(s.recurringExpenses, c.recurringExpenses.toString())
        FigureRow(s.accounts, c.accounts.toString())
        FigureRow(s.ledgerRows, c.ledgerRows.toString())
    }
}

/** A category for each recurring expense (SPEC R137), then for each card whose payments need one (SPEC R139). */
@Composable
private fun Asks(read: SciFinRead.Ok, asks: List<SciFinAsk>, lang: Lang, on: SciFinActions) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val expenses = asks.filter { !it.card }
    val cards = asks.filter { it.card }
    if (expenses.isNotEmpty()) {
        SectionHead(s.categoryForEachExpense)
        Txt(s.sciFinKeptNone, TesoriereType.small, p.secondary, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        expenses.forEach { AskRow(read, it, lang, on) }
    }
    if (cards.isNotEmpty()) {
        SectionHead(s.categoryForEachCard)
        cards.forEach { c ->
            Txt(s.cardPaidOff(c.name), TesoriereType.small, p.secondary, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            AskRow(read, c, lang, on)
        }
    }
}

/** One expense or card: its name and figure, and the field that opens the category picker. */
@Composable
private fun AskRow(read: SciFinRead.Ok, ask: SciFinAsk, lang: Lang, on: SciFinActions) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Line2({ Txt(ask.name, TesoriereType.strong) }, { Txt(MoneyText.format(ask.figure, lang), TesoriereType.strong) })
        Field(categoryName(read, ask) ?: s.pickOrCreate, Modifier.padding(top = 8.dp).testTag("ask-${ask.id}")) { on.pick(ask) }
    }
}

private fun categoryName(read: SciFinRead.Ok, ask: SciFinAsk): String? =
    ask.categoryId?.let { id -> read.profiles.firstOrNull { it.profileId == ask.profileId }?.categories?.firstOrNull { it.id == id }?.name }

/** What a picker's line names: the expense or card, its figure for a year or a month where the mockups word it, and its Profile. */
private fun askLine(s: Strings, ask: SciFinAsk, lang: Lang): String {
    val amount = MoneyText.format(ask.figure, lang)
    val what = when (ask.cadence) {
        Cadence.YEARLY -> s.forAYear(ask.name, amount)
        Cadence.MONTHLY -> s.forAMonth(ask.name, amount)
        else -> s.forItem(ask.name)
    }
    return s.dot(what, s.inProfile(ask.profileName))
}

/**
 * The import's category picker (mockup `scifin-pick-category`): New category at the top, then the
 * categories of the file's own Profile by name, the current one selected; a tap picks and closes.
 * On the phone a task screen, on the PC a panel beside the review.
 */
@Composable
fun SciFinCategoryPicker(flow: SciFinFlow, ask: SciFinAsk, phone: Boolean, lang: Lang, onPick: (String) -> Unit, onNew: () -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    val categories = flow.read?.profiles?.firstOrNull { it.profileId == ask.profileId }?.categories.orEmpty()
    PickerFrame(s.category, askLine(s, ask, lang), phone, onClose, width = 400.dp) {
        ButtonRow(s.newCategory, onClick = onNew)
        categories.forEach { c -> PickRow(c.name, null, c.id == ask.categoryId) { onPick(c.id) } }
    }
}

/**
 * A new category from the review (mockup `scifin-new-category`, SPEC R137): its name only, made in
 * the Profile as it arrives with a plan of 0.00, and given to the expense or card. On the phone a
 * task screen, on the PC a panel beside the review, whose Add is then the one primary action.
 */
@Composable
fun SciFinNewCategory(ask: SciFinAsk, phone: Boolean, lang: Lang, onAdd: (String) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var typed by remember { mutableStateOf("") }
    val name = typed.trim()
    val add = @Composable { PrimaryAction(if (name.isEmpty()) s.add else s.addNamed(name), name.isNotEmpty(), Modifier.testTag("add-category")) { onAdd(name) } }
    PickerFrame(s.newCategory, s.forItem(ask.name), phone, onClose, add, width = 400.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Txt(s.name, TesoriereType.small, p.secondary)
            TextEntry(typed, { typed = it }, password = false, tag = "category-name")
        }
        Txt(s.createdInProfile(ask.profileName, MoneyText.format(0, lang)), TesoriereType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

/** A field typed into, as the payee's: the surface with an ink underline, 48 dp high. */
@Composable
private fun TextEntry(value: String, onValue: (String) -> Unit, password: Boolean, tag: String, onDone: () -> Unit = {}) {
    val p = LocalPalette.current
    BasicTextField(
        value, onValue,
        Modifier.fillMaxWidth().heightIn(min = Dims.control).testTag(tag).clip(TesoriereShapes.field).background(p.surface)
            .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) },
        textStyle = TesoriereType.body.copy(color = p.ink),
        keyboardOptions = if (password) KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done)
        else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        cursorBrush = SolidColor(p.ink),
        decorationBox = { inner -> Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) { inner() } },
    )
}
