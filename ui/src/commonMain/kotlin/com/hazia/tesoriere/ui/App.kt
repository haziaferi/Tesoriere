package com.hazia.tesoriere.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.entry.EntryActions
import com.hazia.tesoriere.ui.screens.entry.EntryFlow
import com.hazia.tesoriere.ui.screens.entry.EntryScreens
import com.hazia.tesoriere.ui.screens.entry.splitStart
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunActions
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunLanguagePicker
import com.hazia.tesoriere.ui.screens.firstrun.FirstRunScreen
import com.hazia.tesoriere.ui.screens.scifin.SciFinActions
import com.hazia.tesoriere.ui.screens.scifin.SciFinCategoryPicker
import com.hazia.tesoriere.ui.screens.scifin.SciFinFlow
import com.hazia.tesoriere.ui.screens.scifin.SciFinImportScreen
import com.hazia.tesoriere.ui.screens.scifin.SciFinNewCategory
import com.hazia.tesoriere.ui.state.FileKind
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.hazia.tesoriere.ui.screens.ledger.LedgerActions
import com.hazia.tesoriere.ui.screens.ledger.LedgerScreen
import com.hazia.tesoriere.ui.screens.ledger.ledgerLines
import com.hazia.tesoriere.ui.screens.plan.PlanActions
import com.hazia.tesoriere.ui.screens.plan.PlanScreen
import com.hazia.tesoriere.ui.screens.plan.planState
import com.hazia.tesoriere.ui.screens.reports.ReportsActions
import com.hazia.tesoriere.ui.screens.reports.ReportsScreen
import com.hazia.tesoriere.ui.screens.reports.reportsState
import com.hazia.tesoriere.ui.screens.settings.SettingsActions
import com.hazia.tesoriere.ui.screens.settings.SettingsScreen
import com.hazia.tesoriere.ui.screens.settings.settingsState
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthActions
import com.hazia.tesoriere.ui.screens.thismonth.ThisMonthScreen
import com.hazia.tesoriere.ui.screens.thismonth.thisMonthState
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.AppUi
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereTheme

/** Below this width the phone's layout is used, at or above it the PC's (SPEC R16: phone and Windows). */
val PHONE_MAX_WIDTH = 600.dp

/**
 * The whole app (SPEC R16): the theme and words in force, then the screen on top of [nav]'s stack,
 * in the phone's layout or the PC's by the window's width. While the store is read, and when it
 * could not be opened, only the page shows: how the start-up notices read is the second set of
 * mockups' (phase 2 plan, Task 5). With no Profile the app is on first run (Task 13).
 */
@Composable
fun TesoriereApp(model: AppModel, nav: Nav) {
    val ui by model.state.collectAsState()
    val stack by nav.stack.collectAsState()
    // the Sci-Fin backup open in the import, kept while its pickers open over the review
    val sciFin = remember { SciFinFlow() }
    TesoriereTheme(ui.look.dark, ui.look.accent) {
        CompositionLocalProvider(LocalStrings provides ui.strings) {
            BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.page)) {
                val phone = maxWidth < PHONE_MAX_WIDTH
                val d = ui.profile
                if (!ui.loading && ui.storeOpen) {
                    if (d != null) Screens(ui, d, stack, phone, model, nav, model.entry) else FirstRun(ui, stack.last(), phone, model, nav, sciFin)
                }
            }
        }
    }
}

/**
 * First run, while no Profile exists (SPEC R16 First run): Start empty makes the first Profile and
 * opens This month; Change opens the language picker, a task screen on the phone and a panel
 * beside first run on the PC; Import opens a Sci-Fin backup and its review (SPEC R19), whose
 * password and refusals are dialogs over first run on the PC.
 */
@Composable
private fun FirstRun(ui: AppUi, screen: Screen, phone: Boolean, model: AppModel, nav: Nav, sciFin: SciFinFlow) {
    val choice = ui.choices.language
    val scope = rememberCoroutineScope()
    // the system's file picker; none picked leaves everything as it was
    val openBackup = { then: () -> Unit -> scope.launch { model.openFile(FileKind.SCIFIN_BACKUP)?.let { sciFin.open(it); then() } }; Unit }
    val actions = FirstRunActions(
        startEmpty = { model.startEmpty(); nav.toPlace(Place.THIS_MONTH) },
        import = { openBackup { nav.go(Screen.SciFinImport) } },
        changeLanguage = { nav.go(Screen.FirstRunLanguage) },
    )
    val picker = @Composable {
        FirstRunLanguagePicker(choice, ui.deviceLang, phone, onPick = { model.setLanguage(it); nav.back() }, onClose = { nav.back() })
    }
    val first = @Composable { FirstRunScreen(ui.lang, choice, actions, phone) }
    val import = SciFinActions(
        close = { nav.back() },
        open = sciFin::tryPassword,
        pickAnother = { openBackup {} },
        pick = { nav.go(Screen.SciFinPick(it.id, it.card)) },
        confirm = { sciFin.read?.let(model::addSciFin); nav.toPlace(Place.THIS_MONTH) },
        nav = PlaceNav(onPlace = nav::toPlace, onSettings = {}),
    )
    when (screen) {
        Screen.FirstRunLanguage -> if (phone) picker() else FirstRunScreen(ui.lang, choice, actions, phone, panel = picker)
        Screen.SciFinImport -> SciFinImportScreen(sciFin, phone, ui.lang, import, behind = first)
        is Screen.SciFinPick, is Screen.SciFinNew -> {
            val (id, card) = if (screen is Screen.SciFinPick) screen.id to screen.card else (screen as Screen.SciFinNew).id to screen.card
            val ask = sciFin.asks().firstOrNull { it.id == id && it.card == card }
            if (ask == null) {
                SciFinImportScreen(sciFin, phone, ui.lang, import, behind = first)
                return
            }
            val panel = @Composable {
                if (screen is Screen.SciFinPick) {
                    SciFinCategoryPicker(sciFin, ask, phone, ui.lang, onPick = { sciFin.pick(ask, it); nav.back() },
                        onNew = { nav.go(Screen.SciFinNew(id, card)) }, onClose = { nav.back() })
                } else {
                    // the new category's id is the file's until the import gives every record a new one (SPEC R136)
                    SciFinNewCategory(ask, phone, ui.lang, onAdd = { sciFin.create(ask, it, model.newId()); nav.back(); nav.back() }, onClose = { nav.back() })
                }
            }
            if (phone) panel() else SciFinImportScreen(sciFin, phone, ui.lang, import, behind = first, panel = panel, panelAction = screen is Screen.SciFinNew)
        }
        else -> first()
    }
}

/**
 * A button whose screen comes with a later part of phase 2 (the receipt review and the statement
 * import in PR E) or waits for the second set of mockups (Task 5): it does nothing yet.
 */
private val LATER: () -> Unit = {}

@Composable
private fun Screens(ui: AppUi, d: ProfileData, stack: List<Screen>, phone: Boolean, model: AppModel, nav: Nav, entry: EntryFlow) {
    val screen = stack.last()
    val places = PlaceNav(onPlace = nav::toPlace, onSettings = { nav.go(Screen.Settings) })
    val place = (stack.first() as? Screen.AtPlace)?.place ?: Place.THIS_MONTH
    val addPayment = { entry.start(ui.today); nav.go(Screen.AddPayment) }
    when (screen) {
        Screen.AtPlace(Place.THIS_MONTH) -> ThisMonthScreen(
            // the receipt folder is read from phase 2's Task 15: until then none is counted
            thisMonthState(d, waiting = 0, lastReceipt = null, today = ui.today), phone, ui.lang,
            // a category's detail on the phone waits for the second set of mockups (Task 5)
            ThisMonthActions(review = LATER, import = LATER, add = addPayment, settings = { nav.go(Screen.Settings) }, category = { LATER() }, nav = places),
        )
        Screen.AtPlace(Place.LEDGER) -> {
            val lines = ledgerLines(d, ui.today.ymKey())
            var picked by remember { mutableStateOf<String?>(null) }
            // on the PC the newest payment shows until another entry is picked
            val selected = picked ?: lines.firstOrNull { l -> d.payments.any { it.id == l.id } }?.id
            LedgerScreen(d, lines, selected, ui.today, phone, ui.lang,
                LedgerActions(add = addPayment, open = { if (!phone) picked = it },
                    split = { id -> d.payments.firstOrNull { it.id == id }?.let { entry.split(it); nav.go(Screen.Split(id)) } },
                    // editing a payment's fields has no mockup of its own yet: Split edits its parts
                    edit = { LATER() }, nav = places))
        }
        Screen.AtPlace(Place.PLAN) -> PlanScreen(
            planState(d, ui.today), ui.today, phone, ui.lang,
            // editing and adding categories, goals and recurring expenses are not in the mockups:
            // they open nothing yet. Start month runs at once: the confirmation Task 5 mocks is not
            // built, and the same months are processed at the next open anyway (SPEC R70)
            PlanActions(category = { LATER() }, goal = { LATER() }, recurring = { LATER() }, addCategory = LATER, addGoal = LATER,
                addRecurring = LATER, nav = places, startMonth = model::startMonth),
        )
        Screen.AtPlace(Place.REPORTS) -> ReportsScreen(
            // this month's reports: the month picker that changes it waits for the second set of mockups (Task 5)
            reportsState(d, ui.today.ymKey(), ui.today, ui.trashed), ui.today, phone, ui.lang,
            ReportsActions(changeMonth = LATER, nav = places),
        )
        Screen.Settings -> SettingsScreen(
            settingsState(d, ui.app, ui.choices, ui.deviceLang, ui.device), phone, ui.lang,
            // the theme, language and folder steps, the links on the phone and a link's change
            // wait for the second set of mockups (Task 5); the data rows for phase 2b
            SettingsActions(theme = LATER, accent = model::setAccent, language = LATER, folder = LATER, links = LATER,
                link = { LATER() }, data = { LATER() }, nav = places),
        )
        // no payment open, as after the process was ended: back to the place, never a payment of nothing
        Screen.AddPayment, is Screen.Split, is Screen.Pick -> if (!entry.started) LaunchedEffect(Unit) { nav.toPlace(place) } else EntryScreens(
            d, stack, entry, ui.today, place, phone, ui.lang,
            EntryActions(
                change = { entry.entry = it },
                pick = { what, part -> nav.go(Screen.Pick(what, part)) },
                split = { entry.entry = entry.entry.splitStart(); nav.go(Screen.Split(entry.editing)) },
                save = { draft ->
                    entry.editing?.let { model.editPayment(it, draft) } ?: model.recordPayment(draft)
                    nav.toPlace(place)
                },
                close = { nav.back() },
                nav = places,
            ),
            back = { nav.back() },
        )
        // the screens of PR E
        else -> Unit
    }
}
