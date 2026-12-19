package com.hazia.tesoriere.ui.text

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import com.hazia.tesoriere.ui.state.CadenceChoice

/**
 * Every word the interface shows, in English ([En]) and Italian ([It]), as worded in the design
 * pass's mockups (SPEC R07, R13, R16); StringsTest holds each against design/mockups/strings.tsv.
 * Money and dates reach the functions already written by [MoneyText] and [DateText].
 * Forms for a count the mockups do not show (one receipt where they show three) are the builder's
 * drafts until the owner has seen them.
 */
interface Strings {
    val appName: String

    // the four places and the corner
    val thisMonth: String
    val ledger: String
    val plan: String
    val reports: String
    val settings: String

    // This month
    val savings: String
    val review: String
    val import: String
    val bankStatement: String
    val addPayment: String
    val spentAgainstPlan: String
    val latestInLedger: String
    fun receiptsWaiting(n: Int): String
    fun fromChatelaineLast(day: String): String
    fun lastImportedFor(month: String): String
    fun savingsLine(held: String, goals: Int, coverageDays: Int?): String
    fun of(plan: String): String
    fun amountOf(spent: String, plan: String): String

    // the receipt folder on This month (SPEC R16 Receipts on This month, R28, R30; the fourth set of mockups)
    val noReceiptFolderChosen: String
    val choose: String
    val receiptFolderNotFound: String
    val chooseAgain: String
    val show: String
    val filesStayInFolder: String
    val filesNotTaken: String
    val filesNotTakenNote: String
    val cannotBeRead: String
    /** `Documents/Chatelaine is gone or no longer allowed. No receipt was recorded.` */
    fun folderGone(folder: String): String
    /** `3 files not taken`; one file is the builder's count form. */
    fun filesNotTakenCount(n: Int): String
    /** `3 of the receipt folder’s files`. */
    fun folderFiles(n: Int): String
    /** A file in a format above the highest Tesoriere reads (SPEC R30). */
    fun needsNewerFormat(version: Int): String
    /** A file in another currency than the Profile's (SPEC R30, R47). */
    fun inCurrency(file: String, profile: String): String

    // receipt review
    val close: String
    val later: String
    val from: String
    val fromChatelaine: String
    val addAsCategory: String
    val linkToCategory: String
    val recordsAs: String
    val closeThisReceipt: String
    val stayInReview: String
    val closeAndLose: String
    val receiptWord: String
    val receiptAndBank: String
    fun receiptOf(i: Int, n: Int): String
    fun fromChatelaineMoreWaiting(n: Int): String
    fun linesFrom(lines: Int, categories: Int): String
    fun unlinkedNote(lines: Int): String
    /** The ask once every line of the unlinked category was moved by hand (mockup `receipt-notes`); more than one line is the builder's count form. */
    fun unlinkedMovedNote(lines: Int): String
    /** The note that keeps Record off, naming each unlinked category with a line in no category (mockups `receipt-review`, `receipt-two-unlinked`). */
    fun needsCategory(names: List<String>): String
    fun record(total: String): String
    fun noCategoryYet(name: String): String
    /**
     * R33's dialog body (mockups `receipt-close`, `close-many`, `receipt-close-link`, `receipt-close-source`):
     * the lines moved, the source picked, each link made (Chatelaine name to category name) and the
     * categories added; one change reads in the singular.
     */
    fun closeReceiptBody(linesMoved: Int, source: String?, links: List<Pair<String, String>>, added: List<String>): String
    val leaveForLater: String
    val laterAndLose: String
    /** A receipt line as Chatelaine names it: `2 × Milk, 1 l`, with its pack after a comma and its quantity when above 1. */
    fun lineLabel(name: String, pack: String?, quantity: Int): String
    /** R114's notes under a group (mockup `receipt-notes`). */
    fun namesDiffer(chatelaine: String, category: String): String
    fun renameInChatelaine(chatelaine: String, category: String): String
    fun addedAsCategory(name: String): String
    // the pair offered from the review (SPEC R114, R118; mockups `receipt-pair-available`, `receipt-pair-difference`)
    val bankRowToPair: String
    /** A bank row's text and its day: `COOP VIA ROMA 0412, 14 Dec`. */
    fun nameAndDay(name: String, day: String): String
    fun fromTheBank(categories: List<String>): String
    fun pairsWithBankRow(text: String, day: String, amount: String): String
    val fileTheDifference: String
    // the review's steps (mockups `move-line`, `move-line-unlinked`, `link-category`, `add-chatelaine-category`)
    val moveALine: String
    fun nowIn(category: String): String
    val inNoCategoryYet: String
    fun movesKeepsLink(chatelaine: String): String
    fun movesStaysUnlinked(chatelaine: String): String
    fun linkNamed(name: String): String
    /** `A Chatelaine category with 2 lines on this receipt`; one line is the builder's count form. */
    fun chatelaineCategoryWith(lines: Int): String
    fun linkNote(name: String): String
    val addACategory: String
    val planPerMonth: String
    fun filedHere(name: String): String

    // statement import
    val suggestedReceipt: String
    val pair: String
    val notThis: String
    val pairByHand: String
    val fileUnder: String
    val thisStatement: String
    val toRecordTicked: String
    val moneyOut: String
    val moneyInToSavings: String
    val pairsWaiting: String
    val recordedAlready: String
    val statusPairSuggested: String
    val statusFileDifference: String
    val statusToRecord: String
    val statusMoneyIn: String
    val statusRecordedAlready: String
    /** The import's line: the statement file's name (a statement names no bank, SPEC R103), its days and its rows. */
    fun statementLine(file: String, range: String, rows: Int): String
    /**
     * Record naming the rows, the money out, the money in and the money set aside; a figure at zero, null, is
     * left out (mockups `statement-import`, `statement-paired`, `statement-set-aside-note`).
     */
    fun recordRows(n: Int, out: String?, inn: String?, aside: String? = null): String
    /**
     * The strip's counts: ticked, pairs waiting, rows left unticked, set aside, the money set aside, set aside
     * before, recorded already; a count at zero is left out, and all at zero leave it empty (mockups
     * `statement-paired`, `statement-nothing`, the fifth set's `statement-set-aside*`).
     */
    fun statementStrip(ticked: Int, pairs: Int, recorded: Int, unticked: Int = 0, aside: Int = 0, asideMoney: String? = null, asideBefore: Int = 0): String
    fun pairsWithReceipt(store: String, day: String, total: String): String
    fun difference(amount: String): String
    fun suggestionLine(categories: List<String>): String
    // the fourth set's statement states (mockups `statement-*`, `pair-by-hand*`, `pair-waiting-review`)
    val statusPaired: String
    val statusRecurring: String
    val paired: String
    val nothingToRecord: String
    val noBankRowsFound: String
    val statementFormats: String
    val pairGone: String
    val noReceiptsToPair: String
    val waiting: String
    val recorded: String
    val receipt: String
    /** The note that keeps Record off: how many ticked rows need a category; many rows are the builder's count form. */
    fun rowsNeedCategory(n: Int): String
    /** CATEGORY_MISSING in a pair's box (SPEC R119): the categories deleted since and what their parts hold; more than one is the builder's count form. */
    fun categoryDeletedSince(names: List<String>, amount: String): String
    /** Pair by hand's note (SPEC R37, R40): the days a receipt meets the row in, `6` to `9 December`, and the tolerance. */
    fun pairByHandNote(from: String, to: String, within: String): String
    fun pairWith(store: String, day: String): String
    /** The line of a waiting receipt's review opened from Pair by hand: the bank row's text and day. */
    fun toPairWith(text: String, day: String): String
    // the fifth set's statement checks (Task 17c; mockups `statement-pair-logged`, `pair-by-hand-logged`, SPEC R153)
    val suggestedLoggedPayment: String
    /** A payment logged by hand suggested as the row's pair: its categories, then that pairing makes them one payment. */
    fun loggedSuggestionLine(categories: List<String>): String
    val loggedByYou: String
    val receiptsSection: String
    val nearDayFirst: String
    // a row left unticked, set aside with a reason (SPEC R154; mockups `statement-set-aside*`)
    val statusLeftUnticked: String
    val statusSetAside: String
    val statusSetAsideBefore: String
    val whyLeftOut: String
    val setAsideExplain: String
    val reasonOwnAccounts: String
    val reasonOwnAccountsSub: String
    val reasonNotMine: String
    val reasonNotMineSub: String
    val reasonCounted: String
    val reasonCountedSub: String
    val reasonOther: String
    val reasonOtherSub: String
    val note: String
    // the statement's balances and bank account (SPEC R150, R151, R152; the fifth set of mockups)
    val noBalance: String
    val balancesBreakHere: String
    /** The break's line: the file's figure and the rows'; [wentOut], when money is missing out, says so, and [cameIn] when money in is (mockup `statement-break-in`). */
    fun breakLine(file: String, rows: String, wentOut: String?, cameIn: String? = null): String
    val addMissingRow: String
    val setAsideIncomplete: String
    fun breakNote(payee: String, amount: String): String
    /**
     * The line under the added row's amount (K1; mockups `statement-missing-part`, `statement-missing-over`):
     * what is [missing] at the break, with what the amount leaves [left] to add, or, past the break, how much [more] money
     * in, or [moreOut] money out (`statement-missing-over-out`), comes next.
     */
    fun missingHere(missing: String, left: String? = null, more: String? = null, moreOut: String? = null): String
    /**
     * The break's line once a row is added (L1; mockups `statement-part`, `statement-over`, `statement-over-out`): the
     * money [added], with [left] to add, or [more] than is missing, money in to come, or [moreOut], money out to come.
     */
    fun addedLeft(added: String, left: String? = null, more: String? = null, moreOut: String? = null): String
    val addAnotherRow: String
    val leftToAdd: String
    /** The add-row form's switch beside [moneyOut] (O2). */
    val moneyIn: String
    val differenceInFile: String
    val addedByHand: String
    /** A row added by hand's status, in two pieces (mockup `statement-missing-added`: `6 Nov · Added by hand · to record`). */
    val statusAddedByHand: String
    val toRecordLower: String
    /** The money set aside at a break as File incomplete, its note shown as typed, as Other's (mockups `statement-file-incomplete`, `statement-rest-aside`). */
    fun missingAside(amount: String, note: String): String
    fun whereBreaks(payee: String, day: String): String
    val day: String
    val fileUnderTitle: String
    val addedNote: String
    val addThisRow: String
    val fileIncomplete: String
    fun missingAt(amount: String, payee: String, day: String): String
    fun incompleteExplain(amount: String): String
    val whichAccount: String
    val whichAccountExplain: String
    fun lastStatement(day: String, amount: String): String
    val newBankAccount: String
    val newAccountExplain: String
    val useThisName: String
    val bankAccount: String
    /**
     * The note from the previous statement; [less] the difference when this one starts lower, [more] when it starts
     * higher, which money that came in may explain (mockup `statement-between-higher`).
     */
    fun betweenNote(account: String, day: String, kept: String, start: String, less: String?, more: String? = null): String
    val dismiss: String
    // a statement row moved into a Goal (SPEC R107; mockups `pick-target`, `statement-goal`)
    val moveIntoGoalSection: String
    fun goalHeld(amount: String): String
    val countsInNoSpending: String
    fun intoGoal(goal: String): String
    val movedIntoGoals: String
    // Close with typed work (SPEC R16, R33; mockups `statement-close-typed`, `statement-close-note`, `statement-close-account`)
    val closeThisStatement: String
    /**
     * What Close would lose, as one list: the rows [added] by hand, the rows set aside with a typed note ([notes]), the
     * new bank [account] named here, and the money set aside as file incomplete ([incomplete]).
     */
    fun closeStatementBody(added: Int, notes: Int = 0, account: String? = null, incomplete: String? = null): String
    /** A row set aside as Other names its note as typed (mockup `statement-set-aside-other`). */
    fun otherNote(note: String): String
    /** A row added by hand is taken out again (mockup `statement-missing-added`). */
    val remove: String
    /** The summary's money set aside, and its count of rows set aside before. */
    val moneySetAside: String
    val setAsideBefore: String
    fun setAsideAmount(amount: String): String
    /** The note that keeps Record off: how many rows left unticked need a reason; many rows are the builder's count form. */
    fun rowsNeedReason(n: Int): String

    // a payment, the split editor, the ledger
    val newPayment: String
    val editThePayment: String
    val payment: String
    val amount: String
    val category: String
    val splitAcrossCategories: String
    val spentWithThisPayment: String
    val splitThePayment: String
    val parts: String
    val leftToFile: String
    val uncategorised: String
    val addAPart: String
    val date: String
    val payee: String
    val bankRow: String
    val noneEnteredByHand: String
    val split: String
    val edit: String
    val search: String
    val movedFromSavings: String
    fun inAll(total: String): String
    fun savePayment(amount: String): String
    fun splitNote(remainder: String): String
    fun splitStrip(inCategories: String, left: String): String
    val saveFailed: String
    fun loggedByHandInto(month: String): String
    fun categoryWithPayment(category: String, spent: String, plan: String): String
    fun categoryThisMonth(category: String): String
    fun today(day: String): String
    fun toGoal(name: String): String
    val incomeSalaryByHand: String
    val fromSavingsSource: String
    /** A payment's categories in the ledger, with the word for a pair's difference after them (SPEC R39). */
    fun categoryList(names: List<String>, difference: Boolean): String

    // the pickers of a payment and the Goal short of it (SPEC R16, R54)
    val newCategory: String
    val usedBefore: String
    val whoWasPaid: String
    val changeThePayment: String
    /** The days of the week's initials, Monday first, over the date picker's grid. */
    val weekdayInitials: List<String>
    fun partOf(payee: String, amount: String): String
    fun spentThisMonth(spent: String, plan: String): String
    fun comesFrom(amount: String): String
    fun goalSaved(amount: String): String
    fun nowOn(day: String): String
    fun useTyped(text: String): String
    fun lastOn(day: String): String
    fun goalHolds(goal: String, amount: String): String
    fun goalShortBody(rest: String): String
    fun takeFromSavings(rest: String): String

    // Plan
    val categories: String
    val goals: String
    val recurringExpenses: String
    val add: String
    val perMonth: String
    fun monthlyUntil(amount: String, month: String): String
    fun startMonth(month: String): String
    fun startMonthAsk(month: String): String
    /**
     * New Month's dialog (mockup `new-month`): the month left, the new one, nothing spent as money, and
     * each expense due on its 1st as `Rent, €650.00`; none and several are the builder's forms.
     */
    fun newMonthBody(left: String, month: String, zero: String, due: List<String>): String
    val notYet: String

    // Reports
    val coverage: String
    val ofSavingsAtRecentSpending: String
    val coverageNotYet: String
    val ageOfMoney: String
    val incomeAndExpenses: String
    val changeMonth: String
    val monthTitle: String
    val forTheReports: String
    fun amountSpent(amount: String): String
    fun spendingIn(month: String): String
    fun monthSoFar(month: String): String
    fun days(n: Int): String
    fun ageOfMoneyLine(threeMonthsAgo: Int?): String

    // Settings
    val lookAndLanguage: String
    val theme: String
    val accent: String
    val steel: String
    val mauve: String
    val language: String
    val asTheDevice: String
    val themePickerLine: String
    val light: String
    val dark: String
    val chatelaineReceipts: String
    val receiptFolder: String
    val pickUpReceipts: String
    val whenTheAppOpens: String
    val categoryLinks: String
    val categoryLinksHeader: String
    val linksNote: String
    val yourData: String
    val backupAndCopies: String
    val appLock: String
    val profiles: String
    val trash: String
    val scienceTopics: String
    val off: String
    fun items(n: Int): String
    fun linked(n: Int): String
    fun weeklyLastOn(day: String): String
    fun languageValue(device: Lang): String
    fun languageLine(device: Lang): String

    // first run
    val startEmpty: String
    val startEmptyLine: String
    val importSciFin: String
    val importSciFinLine: String
    val tagline: String
    val change: String
    /** The line once a language is picked by hand: it names the language in force (SPEC R16 First run). */
    val languagePicked: String
    val languagePickerLine: String
    fun asTheDeviceIs(device: Lang): String
    /** The two languages by their own names, the same in both (mockup `pick-language`). */
    val english: String
    val italiano: String
    /**
     * The name Start empty gives its Profile (SPEC R16 First run): on no screen, so not in the
     * mockups' strings; StringsTest holds it as a stated exception.
     */
    val firstProfileName: String

    // the Sci-Fin import (SPEC R16 Sci-Fin import, R19, R133, R134, R137, R139)
    val accounts: String
    val ledgerRows: String
    val categoryForEachExpense: String
    val sciFinKeptNone: String
    val pickOrCreate: String
    val categoryForEachCard: String
    val passwordOfBackup: String
    val wrongPassword: String
    val openTheBackup: String
    val theBackup: String
    val exported: String
    val encrypted: String
    val yesWithPassword: String
    val eachArrivesNew: String
    val pickAnotherFile: String
    val newerSciFin: String
    val notABackup: String
    val notABackupLine: String
    val otherApp: String
    val otherAppLine: String
    val newerFormat: String
    val newerFormatLine: String
    val damaged: String
    val damagedLine: String
    val name: String
    /** Savings unset (SPEC R49), as the set-savings mockup words it. */
    val notSetYet: String
    val setSavings: String
    fun setSavingsTo(amount: String): String
    val setSavingsNote: String
    val noCategoriesYet: String

    // Plan's editors (mockups `edit-*`, `new-*`, `pick-cadence`, `pick-due-day`, `pick-goal-month`)
    fun spentIn(month: String, amount: String): String
    val save: String
    fun saveNamed(name: String): String
    val goal: String
    val moneySetAsideOutOfSavings: String
    val target: String
    val savedSoFar: String
    val planItBy: String
    val aDate: String
    val aMonthlyAmount: String
    val by: String
    val eachMonth: String
    fun aMonth(amount: String): String
    /** The note under a goal: [plan], as [monthlyUntil] words it, when it has one, then what a change of the saved money does (SPEC R52). */
    fun goalNote(plan: String?): String
    val noTargetNote: String
    val savedComesOutOfSavings: String
    val recurringExpense: String
    val knownInAdvance: String
    val amountEachTime: String
    val every: String
    val nextDue: String
    val firstDay: String
    val secondDay: String
    fun dayNumber(n: Int): String
    fun setsAside(share: String, category: String): String
    fun dueThen(next: String, then: String): String
    fun twiceAMonthNote(total: String, next: String, then: String): String
    /** One of the cadences to pick: `Every 2 weeks`. */
    fun cadenceOption(c: CadenceChoice): String
    /** The same after the field's own label, `Every`: `2 weeks`. */
    fun cadenceValue(c: CadenceChoice): String
    fun howOften(name: String): String
    fun ofEveryMonthFor(name: String): String
    fun tapADay(taken: Int, takenIsFirst: Boolean): String
    val shortMonthNote: String
    /**
     * The line under a recurring expense in Plan (mockups `plan-cadences`, `plan-cadences-days`): [day] is its
     * date, with the weekday for a weekly one; [share] the month's share of a bimonthly or yearly one; [days]
     * the two days of one due twice a month.
     */
    fun dueLine(c: CadenceChoice, day: String, share: String?, days: Pair<Int, Int>?): String

    // moved to the Trash (mockups `trash-goal`, `trash-recurring`, `trash-category`, `trash-category-many`)
    fun moveToTrashAsk(name: String): String
    fun goalTrashBody(amount: String): String
    fun moveAndReturn(amount: String): String
    fun moveWithIts(amount: String): String
    fun keepItem(name: String): String

    /** The Loan ([loan]) or card an expense pays, going to the Trash with it, with what is [owed] if anything; [alone] when nothing else is said of the Trash (SPEC R66). */
    fun linkedTrash(name: String, owed: String?, loan: Boolean, alone: Boolean): String

    /** A payment's Goal, or its Account, deleted since (SPEC R54). */
    val goalGone: String
    val accountGone: String

    /** The money a change of that payment moves in Savings in the Goal's place: [back] into it, or out of it. */
    fun savingsInstead(amount: String, back: Boolean): String
    val accountGoneBody: String
    val keepThePayment: String
    /** [amount] swept for [day]; returned it counts as [negative] in [category] for [month] (SPEC R66). */
    fun recurringTrashBody(amount: String, day: String, negative: String, category: String, month: String): String
    fun moveLeaveSpent(amount: String): String
    val anotherCategory: String
    /** Before [category] goes; [item] when one expense alone files under it. */
    fun beforeTrash(category: String, item: String?): String
    fun categoryTrashNote(category: String, item: String?, monthly: String?): String

    /** A category in use and the only one: it needs another to take its place before it goes to the Trash. */
    fun onlyCategory(category: String): String

    /** Why Save is off on a payment: its parts come to [parts], not to its [amount]. */
    fun partsNotTheAmount(parts: String, amount: String): String
    val pickACategoryToSave: String
    fun moveNamedToTrash(name: String): String
    fun spentOfIn(spent: String, plan: String, month: String): String

    // Savings changed, a form left with changes, a month already counted (mockups `change-savings`, `edit-close`, `month-difference`)
    val changeSavings: String
    fun savingsNow(amount: String): String
    fun savingsCorrection(signed: String): String
    val closeWithoutSaving: String
    val notSavedYet: String
    val keepEditing: String
    fun changeMonthToo(month: String): String
    fun monthDifference(month: String, name: String, amount: String, more: Boolean, days: List<String>): String
    fun returnToSavings(amount: String): String
    fun leaveAsItIs(month: String): String

    /** A payment's bank row: the bank's own text and its day. */
    fun bankRowLine(text: String, day: String): String
    val notMatchedYet: String
    /** What a screen reader says on Remove beside a break's note and beside a row added by hand. */
    fun removeNote(missing: String): String
    fun removeAdded(amount: String): String

    // the start-up notices (SPEC R144, R145; mockups `notice-*`)
    val movedTitle: String
    fun movedBody(file: String): String
    val notMovedTitle: String
    val notMovedBody: String
    val noSpaceTitle: String
    val noSpaceBody: String
    val newerTitle: String
    fun newerBody(theirs: Int, ours: Int): String
    val updateFailedTitle: String
    val updateFailedBody: String
    val notReadTitle: String
    val notReadBody: String
    val busyTitle: String
    val busyBody: String
    val unreadableTitle: String
    val unreadableBody: String
    val tryAgain: String
    val carryOn: String

    // a category's and a payment's detail, the ledger's search
    val spent: String
    fun inMonth(month: String): String
    val moveToTrash: String
    val payeeCategoryOrAmount: String
    fun foundInEveryMonth(n: Int): String
    /** A label the engine stored in English (StoredLabels, SPEC R07), in this language; any other text as it is. */
    fun stored(label: String): String
    val writtenByTheApp: String
    /** `Schema 10 · exported 1 December`, or the schema alone when the file names no day. */
    fun schemaLine(schema: Int, exportedDay: String?): String
    /** A day with its year, as the backup's Exported row: `1 December 2026`. */
    fun dayAndYear(day: String, year: Int): String
    fun arrivesAsNew(profile: String): String
    fun cardPaidOff(card: String): String
    /** The note naming every expense and card still without a category; a count form the mockups show for one and two. */
    fun needCategory(names: List<String>): String
    fun importProfiles(n: Int): String
    fun newerSchemaLine(schema: Int, highest: Int): String
    fun forItem(name: String): String
    fun forAYear(name: String, amount: String): String
    fun forAMonth(name: String, amount: String): String
    fun inProfile(profile: String): String
    fun createdInProfile(profile: String, plan: String): String
    fun addNamed(name: String): String

    /** Two pieces of a line with the mockups' middle dot between them. */
    fun dot(a: String, b: String): String = "$a · $b"
}

fun strings(lang: Lang): Strings = if (lang == Lang.EN) En else It

/** The words in force; screens read every string from here (SPEC R07). */
val LocalStrings: ProvidableCompositionLocal<Strings> = staticCompositionLocalOf { En }
