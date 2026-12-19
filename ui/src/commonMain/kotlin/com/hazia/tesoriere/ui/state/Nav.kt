package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.ui.frame.Place
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the app is (SPEC R16 Navigation): one of the four places, or a screen opened over one. */
sealed interface Screen {
    data class AtPlace(val place: Place) : Screen
    data object FirstRun : Screen

    /** First run's language picker (SPEC R16 First run): on the phone a task screen, on the PC a panel beside first run. */
    data object FirstRunLanguage : Screen
    data object Settings : Screen

    /** A step one of Settings' rows opens: a task screen on the phone, a panel beside Settings on the PC. [chatelaineId] is the link changed. */
    data class SettingsStep(val what: SettingsStepKind, val chatelaineId: String = "") : Screen

    /** Start month's question over Plan (SPEC R70, mockup `new-month`). */
    data object NewMonth : Screen

    /** A category's editor (mockups `edit-category`, `new-category`), null [id] making a new one: a task screen on the phone, a panel beside the screen it came from on the PC, as the editors below. */
    data class CategoryEditor(val id: String?) : Screen

    /** A goal's editor (mockups `edit-goal`, `new-goal`). */
    data class GoalEditor(val id: String?) : Screen

    /** A recurring expense's editor (mockups `edit-recurring`, `new-recurring`). */
    data class RecurringEditor(val id: String?) : Screen

    /** A picker one of an editor's fields opens. */
    data class EditorStep(val what: EditorStepKind) : Screen

    /** The category to take the place of [id] before it goes to the Trash (SPEC R123, mockup `trash-category`). */
    data class ReplaceCategory(val id: String) : Screen

    /** The reports' month picker (mockup `pick-month`): a task screen on the phone, a panel beside Reports on the PC. */
    data object ReportsMonth : Screen

    /** Savings' first figure or a change of it (SPEC R49, R52; mockups `set-savings`, `change-savings`): a task screen on the phone, a panel beside This month on the PC. */
    data object SetSavings : Screen

    /** A category's month (mockup `category-detail`). */
    data class CategoryDetail(val id: String) : Screen

    /** A payment's detail (mockup `entry-detail`): a task screen on the phone; on the PC the Ledger with it picked. */
    data class PaymentDetail(val id: String) : Screen

    /** The Ledger's search, over every month (mockup `ledger-search`). */
    data object LedgerSearch : Screen
    data object AddPayment : Screen
    data class Split(val paymentId: String?) : Screen

    /**
     * A picker of the payment open in Add payment or the split editor (SPEC R16): on the phone a task
     * screen, on the PC a panel beside the screen it came from. [part] is the split's part it fills,
     * one past the last for a new part, or null for the payment's own field.
     */
    data class Pick(val what: Picker, val part: Int? = null) : Screen
    data object ReceiptReview : Screen

    /**
     * A step of the receipt review (SPEC R16 Receipt review): a task screen on the phone, a panel
     * beside the review on the PC. [line] is the line moved, [chatelaineId] the Chatelaine category
     * linked or added.
     */
    data class ReceiptStep(val what: ReceiptStepKind, val line: Int = -1, val chatelaineId: String = "") : Screen

    /** The receipt folder's files not taken (SPEC R30): a task screen on the phone, a panel beside This month on the PC. */
    data object ReceiptsRefused : Screen
    data object StatementImport : Screen

    /**
     * A step of the statement import (SPEC R16 Statement import) for the row under [key]: a task
     * screen on the phone, a panel beside the rows on the PC.
     */
    data class StatementStep(val what: StatementStepKind, val key: String) : Screen
    data object SciFinImport : Screen

    /** The import review's category picker for expense or card [id] (SPEC R137, R139): a task screen on the phone, a panel beside the review on the PC. */
    data class SciFinPick(val id: String, val card: Boolean) : Screen

    /** New category from that picker, a name only, made in the Profile being imported (SPEC R137). */
    data class SciFinNew(val id: String, val card: Boolean) : Screen
}

/** Settings' steps (mockups `pick-theme`, `pick-language`, `category-links`), and the category a link files into (SPEC R34). */
enum class SettingsStepKind { THEME, LANGUAGE, LINKS, LINK }

/** The pickers of Plan's editors (mockups `pick-goal-month`, `pick-cadence`, `pick-due-day`): a goal's month; an expense's cadence, next due date, two days and category. */
enum class EditorStepKind { GOAL_MONTH, CADENCE, DUE, FIRST_DAY, SECOND_DAY, CATEGORY }

/** The pickers a payment's fields open (SPEC R16 Pickers on the phone). */
enum class Picker { CATEGORY, SOURCE, DATE, PAYEE }

/** The statement import's steps (mockups `statement-pick-category`, `file-difference`, `pair-by-hand`): a row's category, its pair's difference, a category in place of one deleted, Pair by hand. */
enum class StatementStepKind {
    CATEGORY, DIFFERENCE, REPLACE, PAIR_BY_HAND, REASON, MISSING, INCOMPLETE, ACCOUNT,
    /** The category of a row added by hand at a break, under the break's key (SPEC R152). */
    ADDED_CATEGORY,
}

/** The receipt review's steps (mockups `move-line`, `link-category`, `add-chatelaine-category`, `pick-source`, `file-difference`). */
enum class ReceiptStepKind { MOVE_LINE, LINK, ADD, SOURCE, DIFFERENCE }

/**
 * The way back (SPEC R16: no Back button; the system's back gesture on Android). A place is the
 * bottom of the stack: Settings and every task open over it, back returns to it, and back on a
 * place leaves the app. Choosing a place, from anywhere, makes it the whole stack.
 */
class Nav(start: Screen = Screen.AtPlace(Place.THIS_MONTH)) {
    private val _stack = MutableStateFlow(listOf(start))
    val stack: StateFlow<List<Screen>> = _stack.asStateFlow()
    val current: Screen get() = _stack.value.last()

    /** The month the reports show, `2026-12`; null is this month, whichever it is. */
    val reportsMonth = MutableStateFlow<String?>(null)

    /** What the Ledger's search holds, kept while a payment it found is open over it. */
    val search = MutableStateFlow("")

    /** The payment picked in the PC's Ledger or its search; null is the newest. Choosing a place lets it go. */
    val picked = MutableStateFlow<String?>(null)

    /** Opens [s] over the screen shown; a place replaces the stack. */
    fun go(s: Screen) {
        if (s is Screen.AtPlace) toPlace(s.place) else _stack.value = _stack.value + s
    }

    /**
     * Opens the picker or step [s]; one of its kind already shown is replaced, not stacked: on the PC
     * the screen beside a panel stays clickable, so a second field can be opened from it (SPEC R16).
     */
    fun panel(s: Screen) {
        val st = _stack.value
        val top = st.last()
        _stack.value = if (top::class == s::class) st.dropLast(1) + s else st + s
    }

    /** Opens [s] from one of Settings' own rows: a step already open beside them is replaced, and one under it too. */
    fun settingsStep(s: Screen.SettingsStep) {
        _stack.value = _stack.value.dropLastWhile { it is Screen.SettingsStep } + s
    }

    /**
     * Asked first by [systemBack] with the screen shown: true when it took the gesture itself, as the
     * receipt review does, leaving through its Close (SPEC R33). Set by the app while it is shown.
     */
    var onSystemBack: ((Screen) -> Boolean)? = null

    /** The system's back gesture (Android): the screen shown may take it; otherwise [back]. */
    fun systemBack(): Boolean = onSystemBack?.invoke(current) == true || back()

    /** One screen back; false when a place is shown, so the host leaves the app. */
    fun back(): Boolean {
        val s = _stack.value
        if (s.size <= 1) return false
        _stack.value = s.dropLast(1)
        return true
    }

    fun toPlace(p: Place) {
        picked.value = null
        _stack.value = listOf(Screen.AtPlace(p))
    }

    /** [s] alone, with nothing to go back to: first run left for This month. */
    fun reset(s: Screen) {
        _stack.value = listOf(s)
    }
}
