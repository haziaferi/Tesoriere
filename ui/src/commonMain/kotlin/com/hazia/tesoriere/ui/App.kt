package com.hazia.tesoriere.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.NoticeAction
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.StartNoticeScreen
import com.hazia.tesoriere.ui.screens.entry.EntryActions
import com.hazia.tesoriere.ui.screens.entry.EntryScreens
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunActions
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunScreen
import com.hazia.tesoriere.ui.screens.ledger.LedgerActions
import com.hazia.tesoriere.ui.screens.ledger.LedgerScreen
import com.hazia.tesoriere.ui.screens.ledger.ledgerLines
import com.hazia.tesoriere.ui.screens.plan.PlanActions
import com.hazia.tesoriere.ui.screens.plan.NewMonthDialog
import com.hazia.tesoriere.ui.screens.plan.PlanScreen
import com.hazia.tesoriere.ui.screens.plan.newMonthState
import com.hazia.tesoriere.ui.screens.plan.planState
import com.hazia.tesoriere.ui.screens.receipt.ReceiptReviewScreens
import com.hazia.tesoriere.ui.screens.reports.MonthPicker
import com.hazia.tesoriere.ui.screens.reports.ReportsActions
import com.hazia.tesoriere.ui.screens.reports.ReportsScreen
import com.hazia.tesoriere.ui.screens.reports.monthChoices
import com.hazia.tesoriere.ui.screens.reports.reportsState
import com.hazia.tesoriere.ui.screens.scifin.SciFinActions
import com.hazia.tesoriere.ui.screens.scifin.SciFinCategoryPicker
import com.hazia.tesoriere.ui.screens.scifin.SciFinImportScreen
import com.hazia.tesoriere.ui.screens.scifin.SciFinNewCategory
import com.hazia.tesoriere.ui.screens.settings.CategoryLinks
import com.hazia.tesoriere.ui.screens.settings.DataRow
import com.hazia.tesoriere.ui.screens.settings.LanguagePicker
import com.hazia.tesoriere.ui.screens.settings.LinkLine
import com.hazia.tesoriere.ui.screens.settings.LinkPicker
import com.hazia.tesoriere.ui.screens.settings.SETTINGS_PANEL
import com.hazia.tesoriere.ui.screens.settings.SettingsActions
import com.hazia.tesoriere.ui.screens.settings.SettingsScreen
import com.hazia.tesoriere.ui.screens.settings.ThemePicker
import com.hazia.tesoriere.ui.screens.settings.settingsState
import com.hazia.tesoriere.ui.screens.statement.StatementScreens
import com.hazia.tesoriere.ui.screens.thismonth.ReceiptsRefused
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthActions
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthScreen
import com.hazia.tesoriere.ui.screens.thismonth.receiptsRow
import com.hazia.tesoriere.ui.screens.thismonth.thisMonthState
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.AppUi
import com.hazia.tesoriere.ui.state.CloseOutcome
import com.hazia.tesoriere.ui.state.EditorAsk
import com.hazia.tesoriere.ui.state.EntryFlow
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.SavingsForm
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.SettingsStepKind
import com.hazia.tesoriere.ui.state.StartHost
import com.hazia.tesoriere.ui.state.sourceGone
import com.hazia.tesoriere.ui.state.splitStart
import com.hazia.tesoriere.ui.state.StartNotice
import com.hazia.tesoriere.data.StoreProblem
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereTheme
import androidx.compose.runtime.saveable.rememberSaveable
import com.hazia.tesoriere.ui.screens.ledger.LedgerSearch
import com.hazia.tesoriere.ui.screens.ledger.PaymentActions
import com.hazia.tesoriere.ui.screens.ledger.PaymentDetail
import com.hazia.tesoriere.ui.screens.ledger.ledgerSearch
import com.hazia.tesoriere.ui.screens.thismonth.CategoryDetail
import com.hazia.tesoriere.ui.screens.thismonth.SetSavings
import com.hazia.tesoriere.ui.screens.thismonth.categoryLines
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** Below this width the phone's layout is used, at or above it the PC's (SPEC R16: phone and Windows). */
val PHONE_MAX_WIDTH = 600.dp

/**
 * The whole app (SPEC R16): the theme and words in force, then the screen on top of [nav]'s stack,
 * in the phone's layout or the PC's by the window's width. The start-up notices come before it, one
 * at a time (SPEC R144, R145), [host] doing what their buttons ask; while the store is read only the
 * page shows. With no Profile the app is on first run.
 */
@Composable
fun TesoriereApp(model: AppModel, nav: Nav, host: StartHost = StartHost.NONE) {
    val ui by model.state.collectAsState()
    val stack by nav.stack.collectAsState()
    val review by model.review.collectAsState()
    val statement by model.statement.collectAsState()
    LetGoOnceLeft(nav, { model.sciFin.opened }, { it.isSciFin() }, model.reading) { model.sciFin.clear() }
    // the back gesture leaves the receipt review through its Close, asking first (SPEC R33)
    LetGoOnceLeft(nav, { review }, { it.isReceipt() }) { model.endReview() }
    LetGoOnceLeft(nav, { statement }, { it.isStatement() }, model.statementReading) { model.endStatement() }
    DisposableEffect(nav, model) {
        val hook = { s: Screen -> formBack(model, nav, s) || receiptBack(model, s) }
        nav.onSystemBack = hook
        onDispose { if (nav.onSystemBack === hook) nav.onSystemBack = null }
    }
    TesoriereTheme(ui.look.dark, ui.look.accent) {
        CompositionLocalProvider(LocalStrings provides ui.strings) {
            BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.page)) {
                val phone = maxWidth < PHONE_MAX_WIDTH
                val d = ui.profile
                val notice = ui.notices.firstOrNull()
                var trying by remember(model) { mutableStateOf(false) }
                if (notice != null && (!ui.loading || !ui.storeOpen)) StartNoticeScreen(notice, phone, enabled = !trying) { action ->
                    when (action) {
                        NoticeAction.CONTINUE -> { host.answered(notice); model.dismiss(notice) }
                        NoticeAction.RETRY -> { trying = true; host.retry { trying = false } }
                        NoticeAction.CLOSE -> host.close()
                    }
                } else if (!ui.loading && ui.storeOpen) {
                    // a store not read is no first run: there may be a Profile in it
                    if (ui.unread) StartNoticeScreen(StartNotice.NotOpened(StoreProblem.OPEN_FAILED), phone, enabled = !trying) { trying = true; model.openAgain { trying = false } }
                    else if (d != null) Screens(ui, d, stack, phone, model, nav, model.entry) else FirstRun(ui, stack.last(), phone, model, nav)
                }
            }
        }
    }
}

/**
 * Lets go what [held] gives, a file or a review open over the app, each its own object, once none of [its] screens is on
 * [nav]'s stack, whichever way they were left: the back gesture and a place on the rail included. While
 * [reading] it waits, as the screen opens just before the read ends. It follows the stack itself, not the
 * one drawn: a screen opened and left between two frames is never drawn.
 */
@Composable
private fun LetGoOnceLeft(nav: Nav, held: () -> Any?, its: (Screen) -> Boolean, reading: StateFlow<Boolean>? = null, letGo: () -> Unit) {
    val open = held()
    LaunchedEffect(nav, open) {
        if (open == null) return@LaunchedEffect
        reading?.first { !it }
        nav.stack.first { it.none(its) }
        letGo()
    }
}

/**
 * First run, while no Profile exists (SPEC R16 First run): Start empty makes the first Profile and
 * opens This month; Change opens the language picker, a task screen on the phone and a panel
 * beside first run on the PC; Import opens a Sci-Fin backup and its review (SPEC R19), whose
 * password and refusals are dialogs over first run on the PC. While the first Profile is written or
 * a file read, the two ways in and Change are off.
 */
@Composable
private fun FirstRun(ui: AppUi, screen: Screen, phone: Boolean, model: AppModel, nav: Nav) {
    val choice = ui.choices.language
    val adding by model.adding.collectAsState()
    val reading by model.reading.collectAsState()
    val open = !adding && !reading
    val actions = FirstRunActions(
        startEmpty = { model.startEmpty(); nav.toPlace(Place.THIS_MONTH) },
        import = { openSciFinFrom(model, nav) },
        changeLanguage = { nav.go(Screen.FirstRunLanguage) },
    )
    val picker = @Composable {
        LanguagePicker(choice, ui.deviceLang, phone, onPick = { model.setLanguage(it); nav.back() }, onClose = { nav.back() })
    }
    val first = @Composable { FirstRunScreen(ui.lang, choice, actions, phone, enabled = open, failed = model.startFailed) }
    when (screen) {
        Screen.FirstRunLanguage -> if (phone) picker() else FirstRunScreen(ui.lang, choice, actions, phone, panel = picker, enabled = open, failed = model.startFailed)
        // on first run the rail has nowhere to go: the review's rail shows the monogram only
        Screen.SciFinImport, is Screen.SciFinPick, is Screen.SciFinNew ->
            SciFinScreens(ui, screen, phone, model, nav, null, behind = first, imported = { nav.toPlace(Place.THIS_MONTH) })
        else -> first()
    }
}

/** Leaves the Sci-Fin import for the screen it was opened from, letting the file and its read go. */
private fun leaveSciFin(model: AppModel, nav: Nav) {
    while (nav.current.isSciFin()) {
        if (!nav.back()) break
    }
    model.sciFin.clear()
}

/**
 * The Sci-Fin import (SPEC R19), opened over [behind]: first run, or Settings' data rows. Its
 * pickers stand beside the review on the PC; with no file open it goes back. Import adds the file's
 * Profiles and, once they are written, runs [imported]; a store that fails keeps the review. [places]
 * is null on first run, where the rail has nowhere to go.
 */
@Composable
private fun SciFinScreens(
    ui: AppUi, screen: Screen, phone: Boolean, model: AppModel, nav: Nav, places: PlaceNav?,
    behind: @Composable () -> Unit, imported: () -> Unit,
) {
    val sciFin = model.sciFin
    if (!sciFin.started) {
        LaunchedEffect(Unit) { leaveSciFin(model, nav) }
        behind()
        return
    }
    val adding by model.adding.collectAsState()
    val import = SciFinActions(
        close = { leaveSciFin(model, nav) },
        open = model::trySciFinPassword,
        pickAnother = { model.openSciFin {} },
        pick = { nav.go(Screen.SciFinPick(it.id, it.card)) },
        confirm = {
            sciFin.read?.let { read ->
                model.addSciFin(read) { ok -> if (ok) { imported(); leaveSciFin(model, nav) } }
            }
        },
        nav = places ?: PlaceNav.NONE,
    )
    val (id, card) = when (screen) {
        is Screen.SciFinPick -> screen.id to screen.card
        is Screen.SciFinNew -> screen.id to screen.card
        else -> null to false
    }
    val ask = id?.let { sciFin.asks().firstOrNull { a -> a.id == it && a.card == card } }
    if (ask == null) {
        SciFinImportScreen(sciFin, phone, ui.lang, import, behind = behind, writing = adding, railPlaces = places != null)
        return
    }
    val panel = @Composable {
        if (screen is Screen.SciFinPick) {
            SciFinCategoryPicker(sciFin, ask, phone, ui.lang, onPick = { sciFin.pick(ask, it); nav.back() },
                onNew = { nav.go(Screen.SciFinNew(ask.id, ask.card)) }, onClose = { nav.back() })
        } else {
            // the new category's id is the file's until the import gives every record a new one (SPEC R136)
            SciFinNewCategory(ask, phone, ui.lang, onAdd = { sciFin.create(ask, it, model.newId()); nav.back(); nav.back() }, onClose = { nav.back() })
        }
    }
    if (phone) panel()
    else SciFinImportScreen(sciFin, phone, ui.lang, import, behind = behind, panel = panel, panelAction = screen is Screen.SciFinNew, writing = adding, railPlaces = places != null)
}

/**
 * The screens over the open Profile, from the top of [stack]. A form open anywhere in it is never
 * left with changes without asking, whichever way out is taken: Close, the back gesture, the rail
 * or a row beside it (mockup `edit-close`).
 */
@Composable
private fun Screens(ui: AppUi, d: ProfileData, stack: List<Screen>, phone: Boolean, model: AppModel, nav: Nav, entry: EntryFlow) {
    val screen = stack.last()
    val steps = EditorSteps(ui, d, model, nav)
    // a place leaves every screen open over it; Settings opens over them and loses nothing
    val places = PlaceNav(onPlace = { p -> leave(model, nav, 0) { nav.toPlace(p) } }, onSettings = { nav.go(Screen.Settings) })
    // closes what stands above the first [keep] screens, asking first when it holds changes, then goes on
    val downTo = { keep: Int, then: () -> Unit -> leave(model, nav, keep) { while (nav.stack.value.size > keep) if (!nav.back()) break; then() } }
    val place = (stack.first() as? Screen.AtPlace)?.place ?: Place.THIS_MONTH
    val addPayment = { entry.start(ui.today); nav.go(Screen.AddPayment) }
    val reading by model.reading.collectAsState()
    val statementReading by model.statementReading.collectAsState()
    val inbox by model.receipts.waiting.collectAsState()
    // the folder named once per reference, not on every composition
    val folderRef = d.receiptSettings?.folder
    val folderShown = remember(folderRef) { folderRef?.let(model::folderName) }
    val settingsNow = {
        settingsState(d, ui.app, ui.choices, ui.deviceLang, ui.device) { ref -> if (ref == folderRef) folderShown ?: ref else model.folderName(ref) }
            .copy(reading = reading)
    }
    val settings = @Composable { panel: (@Composable () -> Unit)? ->
        val step = { what: SettingsStepKind -> { nav.settingsStep(Screen.SettingsStep(what)) } }
        SettingsScreen(
            settingsNow(), phone, ui.lang,
            // the data rows but the import wait for phase 2b; the folder row opens the system's folder picker (SPEC R28)
            SettingsActions(theme = step(SettingsStepKind.THEME), accent = model::setAccent, language = step(SettingsStepKind.LANGUAGE),
                folder = model::chooseReceiptFolder, links = step(SettingsStepKind.LINKS),
                link = { nav.settingsStep(Screen.SettingsStep(SettingsStepKind.LINK, it)) },
                data = { if (it == DataRow.SCIFIN) openSciFinFrom(model, nav) }, nav = places),
            panel, failed = model.settingFailed,
        )
    }
    // what Settings, or This month, says of a change not stored goes as it is left
    val inSettings = stack.any { it == Screen.Settings }
    LaunchedEffect(inSettings, place) { model.settingFailed = false }
    // a payment whose move to the Trash could not be written: its detail says so until the next try
    var trashFailed by remember { mutableStateOf<String?>(null) }
    var trashing by remember { mutableStateOf(false) }
    val trashPayment = trash@{ id: String ->
        if (trashing) return@trash
        trashing = true
        trashFailed = null
        // on the PC it stays the one picked once gone, so a second click finds no other payment under it
        if (!phone) nav.picked.value = id
        var landed = false
        model.trashPayment(id) { landed = true; if (nav.current == Screen.PaymentDetail(id)) nav.back() }
            .invokeOnCompletion { trashing = false; if (!landed) trashFailed = id }
        Unit
    }
    // on the PC the payment changed stays the one shown, wherever its new day puts it
    val onPayment = PaymentActions(
        split = { id -> d.payments.firstOrNull { it.id == id }?.let { if (!phone) nav.picked.value = id; entry.split(it, ui.lang); nav.go(Screen.Split(id)) } },
        trash = { id -> if (sourceGone(d, id, null) == null) trashPayment(id) else model.editors.ask = EditorAsk.TrashPayment(id) },
        edit = { id -> d.payments.firstOrNull { it.id == id }?.let { if (!phone) nav.picked.value = id; entry.edit(it, ui.lang); nav.go(Screen.AddPayment) } },
        failed = trashFailed,
    )
    val ledger = @Composable { open: String? ->
        val lines = ledgerLines(d, ui.today.ymKey())
        val picked by nav.picked.collectAsState()
        // on the PC the newest payment shows until another entry is picked
        val selected = open ?: picked ?: lines.firstOrNull { it.isPayment }?.id
        LedgerScreen(d, lines, selected, ui.today, phone, ui.lang,
            LedgerActions(add = addPayment, open = { if (phone) nav.go(Screen.PaymentDetail(it)) else { if (open != null) nav.back(); nav.picked.value = it } },
                search = { nav.search.value = ""; nav.picked.value = null; nav.go(Screen.LedgerSearch) }, payment = onPayment, nav = places))
    }
    // a payment opened from a list: its detail on the phone, the Ledger with it picked on the PC
    val openPayment = { id: String -> if (phone) nav.go(Screen.PaymentDetail(id)) else leave(model, nav, 0) { nav.toPlace(Place.LEDGER); nav.picked.value = id } }
    val thisMonth = @Composable { panel: (@Composable () -> Unit)?, panelAction: Boolean ->
        // This month's own rows stay in reach beside the Savings panel: they close it first
        val away = { then: () -> Unit -> if (screen == Screen.SetSavings) downTo(1, then) else then() }
        ThisMonthScreen(
            thisMonthState(d, receiptsRow(d, ui.app, inbox), ui.today), phone, ui.lang,
            // Review opens the receipts waiting now, one at a time (SPEC R16 Receipt review)
            ThisMonthActions(review = { away { if (model.startReview()) nav.go(Screen.ReceiptReview) } }, import = { away { openStatementFrom(model, nav) } },
                add = { away(addPayment) }, settings = { nav.go(Screen.Settings) }, category = { away { nav.go(Screen.CategoryDetail(it)) } }, nav = places,
                setSavings = { if (screen != Screen.SetSavings) steps.savings() }, entry = openPayment,
                choose = model::chooseReceiptFolder, refused = { away { nav.go(Screen.ReceiptsRefused) } }, busy = statementReading),
            panel, panelAction, failed = model.settingFailed,
        )
    }
    val plan = @Composable { panel: (@Composable () -> Unit)?, open: String? ->
        PlanScreen(
            planState(d, ui.today), ui.today, phone, ui.lang,
            PlanActions(category = steps::category, goal = steps::goal, recurring = steps::recurring, addCategory = { steps.category(null) },
                addGoal = { steps.goal(null) }, addRecurring = { steps.recurring(null) }, nav = places, startMonth = { nav.go(Screen.NewMonth) }),
            panel, open,
        )
    }
    val categoryDetail = @Composable { id: String, panel: (@Composable () -> Unit)? ->
        val month = thisMonthState(d, receiptsRow(d, ui.app, inbox), ui.today)
        val c = month.categories.firstOrNull { it.id == id }
        if (c == null) LaunchedEffect(Unit) { nav.back() }
        else CategoryDetail(c, categoryLines(d, c.id, month.month), month, ui.today, phone, ui.lang, onEntry = openPayment,
            onCategory = { to -> downTo(stack.dropLastWhile { it.isEditor() }.size) { nav.panel(Screen.CategoryDetail(to)) } },
            onClose = { downTo(stack.dropLastWhile { it.isEditor() }.size - 1) {} }, nav = places, onEdit = { steps.category(id) }, panel = panel)
    }
    // the payment's form and its pickers, with a category made from the picker beside the form on the PC
    // a payment changed goes back to where it was picked, a new one to the place
    val leaveEntry = { if (nav.current.isEntry()) { if (entry.editing == null) nav.toPlace(place) else while (nav.current.isEntry()) if (!nav.back()) break } }
    val entryScreens = @Composable { under: List<Screen>, over: (@Composable () -> Unit)? ->
        // stored while Settings stood over it: left as it shows again
        if (entry.done) LaunchedEffect(screen) { leaveEntry() }
        // no payment open, as after the process was ended: back to the place, never a payment of nothing
        if (!entry.started) LaunchedEffect(Unit) { nav.toPlace(place) } else EntryScreens(
            d, under, entry, ui.today, place, phone, ui.lang,
            EntryActions(
                change = { entry.entry = it },
                pick = { what, part -> downTo(under.size) { nav.panel(Screen.Pick(what, part)) } },
                split = { downTo(under.size) { entry.entry = entry.entry.splitStart(); nav.go(Screen.Split(entry.editing)) } },
                // the form is left once the payment is stored: a write that fails keeps it, what was typed,
                // and a line saying so until the next Save (mockup add-payment-save-failed)
                save = save@{ draft ->
                    if (entry.saving || entry.done) return@save
                    entry.saving = true
                    entry.saveFailed = false
                    var landed = false
                    val editing = entry.editing
                    val stored = {
                        landed = true
                        entry.finish()
                        if (model.editors.ask is EditorAsk.Unsaved) model.editors.ask = null
                        leaveEntry()
                    }
                    val job = editing?.let { model.editPayment(it, draft, stored) } ?: model.recordPayment(draft, stored)
                    job.invokeOnCompletion { entry.saving = false; if (!landed) entry.saveFailed = true }
                },
                // a picker open beside the form closes with it
                close = { downTo(under.indexOfLast { it == Screen.AddPayment || it is Screen.Split }) {} },
                nav = places,
            ),
            back = { nav.back() }, newCategory = steps::categoryFromPicker, over = over,
        )
    }
    when (screen) {
        Screen.AtPlace(Place.THIS_MONTH) -> thisMonth(null, false)
        Screen.SetSavings -> {
            val step = @Composable { SetSavingsStep(ui, d, phone, model, nav) }
            if (phone) step() else thisMonth(step, true)
        }
        is Screen.CategoryDetail -> categoryDetail(screen.id, null)
        // an editor of Plan, or a step of one: beside the screen it was opened from on the PC
        is Screen.CategoryEditor, is Screen.GoalEditor, is Screen.RecurringEditor, is Screen.EditorStep, is Screen.ReplaceCategory -> {
            val panel = @Composable { steps.Panel(screen, phone) }
            val under = stack.dropLastWhile { it.isEditor() }
            val from = under.lastOrNull()
            when {
                phone -> panel()
                from is Screen.CategoryDetail -> categoryDetail(from.id, panel)
                from is Screen.Pick -> entryScreens(under, panel)
                else -> plan(panel, stack.firstNotNullOfOrNull {
                    when (it) { is Screen.CategoryEditor -> it.id; is Screen.GoalEditor -> it.id; is Screen.RecurringEditor -> it.id; else -> null }
                })
            }
        }
        is Screen.PaymentDetail -> {
            val p = d.payments.firstOrNull { it.id == screen.id }
            if (p == null) LaunchedEffect(Unit) { nav.back() }
            else if (phone) PaymentDetail(d, p, ui.today, ui.lang, onPayment, onClose = { nav.back() })
            else ledger(p.id)
        }
        Screen.LedgerSearch -> {
            val query by nav.search.collectAsState()
            val picked by nav.picked.collectAsState()
            val found = remember(d, query, ui.lang) { ledgerSearch(d, query, ui.strings) }
            // the one picked, the first found when it is not among them, and none when it has just gone to the Trash
            val selected = picked?.takeIf { id -> found.any { it.id == id } || d.payments.none { it.id == id } } ?: found.firstOrNull { it.isPayment }?.id
            LedgerSearch(d, query, { nav.search.value = it }, found, selected, ui.today, phone, ui.lang,
                onOpen = { if (phone) nav.go(Screen.PaymentDetail(it)) else nav.picked.value = it }, payment = onPayment, onClose = { nav.back() }, nav = places)
        }
        // the files not taken (SPEC R30): a task screen on the phone, a panel beside This month on the PC
        Screen.ReceiptsRefused -> {
            val list = @Composable { ReceiptsRefused(inbox.refused, phone, onClose = { nav.back() }) }
            if (phone) list() else thisMonth(list, false)
        }
        // the receipt review (SPEC R16): with no review open, or none left in it, back to where it was opened
        Screen.ReceiptReview, is Screen.ReceiptStep -> {
            val review by model.review.collectAsState()
            val r = review
            // only whether a receipt is left: the view itself is worked out once, by the review's screens
            if (r == null || r.done || r.current() == null) {
                LaunchedEffect(Unit) { leaveReview(model, nav) }
                thisMonth(null, false)
            } else {
                ReceiptReviewScreens(r, ui.app, d, screen, ui.today, phone, ui.lang, go = nav::panel, back = { nav.back() }, nav = places)
            }
        }
        // the statement import (SPEC R16 Statement import): with no import open, or once it ended, back to This month
        Screen.StatementImport, is Screen.StatementStep -> {
            val open by model.statement.collectAsState()
            val m = open
            if (m == null || m.done) {
                LaunchedEffect(Unit) { leaveStatement(model, nav) }
                thisMonth(null, false)
            } else {
                // a place or Settings from the rail leaves as Close does; nothing while a write runs
                // with a row added by hand Close asks first, and the place tapped is kept for Close and lose the changes, as the receipt review keeps it
                val exit = { to: Screen -> if (m.close(to) == CloseOutcome.CLOSED) leaveStatement(model, nav) }
                StatementScreens(
                    m, d, ui.trashed, screen, ui.today, phone, ui.lang, go = nav::panel, back = { nav.back() },
                    nav = PlaceNav(onPlace = { exit(Screen.AtPlace(it)) }, onSettings = { exit(Screen.Settings) }),
                    behind = { thisMonth(null, false) }, pickAnother = { model.openStatement {} },
                    openWaiting = { f, t -> if (model.startPairReview(f, t)) nav.go(Screen.ReceiptReview) }, waiting = inbox.ready,
                )
            }
        }
        Screen.AtPlace(Place.LEDGER) -> ledger(null)
        Screen.AtPlace(Place.PLAN), Screen.NewMonth -> {
            plan(null, null)
            if (screen == Screen.NewMonth) {
                // started meanwhile, as by the app coming back to the front: nothing left to ask
                val ym = planState(d, ui.today).nextMonth
                if (ym == null) LaunchedEffect(Unit) { nav.back() }
                else {
                    var starting by remember { mutableStateOf(false) }
                    var failed by remember { mutableStateOf(false) }
                    // left once the month is stored: there is then no month to start
                    NewMonthDialog(newMonthState(d, ym), ui.lang, onStart = {
                        starting = true
                        failed = false
                        var landed = false
                        model.startMonth { landed = true }.invokeOnCompletion { starting = false; failed = !landed }
                    }, onNotYet = { nav.back() }, enabled = !starting, failed = failed)
                }
            }
        }
        Screen.AtPlace(Place.REPORTS), Screen.ReportsMonth -> {
            val now = ui.today.ymKey()
            val picked by nav.reportsMonth.collectAsState()
            val ym = picked ?: now
            val months = @Composable {
                val choices = remember(d, ui.today, ui.trashed) { monthChoices(d, ui.today, ui.trashed.keys) }
                MonthPicker(choices, ym, now, phone, ui.lang, { nav.reportsMonth.value = it.takeIf { m -> m != now }; nav.back() }, { nav.back() })
            }
            val open = screen == Screen.ReportsMonth
            if (open && phone) months()
            else ReportsScreen(reportsState(d, ym, ui.today, ui.trashed), ui.today, phone, ui.lang,
                ReportsActions(changeMonth = { nav.go(Screen.ReportsMonth) }, nav = places), panel = if (open) months else null)
        }
        Screen.Settings -> settings(null)
        is Screen.SettingsStep -> {
            val picker = @Composable { SettingsStep(ui, d, screen, settingsNow().links, phone, model, nav) }
            if (phone) picker() else settings(picker)
        }
        // the import from Settings' data rows (SPEC R19): Import adds the file's Profiles and comes back to Settings
        Screen.SciFinImport, is Screen.SciFinPick, is Screen.SciFinNew -> SciFinScreens(ui, screen, phone, model, nav, places, behind = { settings(null) }, imported = {})
        Screen.AddPayment, is Screen.Split, is Screen.Pick -> entryScreens(stack, null)
        else -> Unit
    }
    steps.Ask(trashPayment)
}

/** Add payment, the split editor and their pickers. */
private fun Screen.isEntry() = this == Screen.AddPayment || this is Screen.Split || this is Screen.Pick

/** Savings' first figure, or a change of it: the form is left once it is stored; a write that fails keeps what was typed and says so. */
@Composable
private fun SetSavingsStep(ui: AppUi, d: ProfileData, phone: Boolean, model: AppModel, nav: Nav) {
    val flow = model.editors.savings
    if (flow.done) LaunchedEffect(Unit) { if (nav.current == Screen.SetSavings) nav.back() }
    SetSavings(flow.form.text, { flow.form = SavingsForm(it) }, phone, ui.lang, saving = flow.saving, failed = flow.failed, now = d.savings.amount,
        onClose = { close(model, nav) }, onSet = { amount ->
            model.save(flow, {
                if (model.editors.ask is EditorAsk.Unsaved) model.editors.ask = null
                if (nav.current == Screen.SetSavings) nav.back()
            }) { model.setSavings(amount, it) }
        })
}

/** The step one of Settings' rows opened (SPEC R16, R34): a pick is kept at once and goes one screen back. */
@Composable
private fun SettingsStep(ui: AppUi, d: ProfileData, step: Screen.SettingsStep, links: List<LinkLine>, phone: Boolean, model: AppModel, nav: Nav) {
    val close: () -> Unit = { nav.back() }
    when (step.what) {
        SettingsStepKind.THEME -> ThemePicker(ui.choices.theme, phone, { model.setTheme(it); close() }, close)
        SettingsStepKind.LANGUAGE -> LanguagePicker(ui.choices.language, ui.deviceLang, phone, { model.setLanguage(it); close() }, close, SETTINGS_PANEL)
        SettingsStepKind.LINKS -> CategoryLinks(links, phone, { nav.go(Screen.SettingsStep(SettingsStepKind.LINK, it)) }, close)
        SettingsStepKind.LINK -> {
            val link = links.firstOrNull { it.chatelaineId == step.chatelaineId }
            if (link == null) { LaunchedEffect(Unit) { close() }; return }
            val ym = ui.today.ymKey()
            val choices = d.categories.map { CategoryChoice(it.id, it.name, Spent.of(d, it.id, ym), it.planned) }
            LinkPicker(link, choices, phone, ui.lang, { id -> model.changeLink(link.chatelaineId, id); close() }, close)
        }
    }
}

/** The import's screens: the review and its pickers. */
private fun Screen.isSciFin() = this == Screen.SciFinImport || this is Screen.SciFinPick || this is Screen.SciFinNew

/**
 * Opens a Sci-Fin backup from the screen shown, and the import over it once the file is read; a
 * place picked meanwhile on the PC's rail stays shown, and the file is let go.
 */
private fun openSciFinFrom(model: AppModel, nav: Nav) {
    val from = nav.current
    model.openSciFin { if (nav.current == from) nav.go(Screen.SciFinImport) }
}

/** The statement import's screens: the rows and their steps. */
private fun Screen.isStatement() = this == Screen.StatementImport || this is Screen.StatementStep

/**
 * Opens a bank statement from the screen shown, and the import over it once the file is read; a
 * place picked meanwhile on the PC's rail stays shown, and the file is let go.
 */
private fun openStatementFrom(model: AppModel, nav: Nav) {
    val from = nav.current
    model.openStatement { if (nav.current == from) nav.go(Screen.StatementImport) }
}

/** Leaves the statement import for the screen it was opened from, or for the place or Settings the rail was asked for, and lets it go. */
private fun leaveStatement(model: AppModel, nav: Nav) {
    val to = model.statement.value?.exitTo
    while (nav.current.isStatement()) {
        if (!nav.back()) break
    }
    model.endStatement()
    to?.let(nav::go)
}

/** The receipt review's screens: the review and its steps. */
private fun Screen.isReceipt() = this == Screen.ReceiptReview || this is Screen.ReceiptStep

/**
 * Leaves the receipt review for the screen it was opened from, or for the place or Settings the
 * rail was asked for, and lets the review go.
 */
private fun leaveReview(model: AppModel, nav: Nav) {
    val to = model.review.value?.exitTo
    while (nav.current.isReceipt()) {
        if (!nav.back()) break
    }
    model.endReview()
    to?.let(nav::go)
}

/**
 * The system's back gesture on the review (SPEC R16, R33): it leaves through Close, which asks first
 * when the review holds changes; on a question shown, it stays in the review. A step goes back as usual.
 * On the statement import it asks only when a row was added by hand (SPEC R16), does nothing while a
 * write runs, and a question shown goes first.
 */
private fun receiptBack(model: AppModel, s: Screen): Boolean {
    if (s == Screen.StatementImport) {
        // the import asks on the way out only with typed work (SPEC R16), waits for a write under way, and a question shown goes first
        val m = model.statement.value ?: return false
        if (m.goalAsk != null || m.asking) { m.stay(); return true }
        return m.close() != CloseOutcome.CLOSED
    }
    if (s != Screen.ReceiptReview) return false
    val r = model.review.value ?: return false
    if (r.asking != null || r.goalAsk != null) r.stay() else r.close()
    return true
}
