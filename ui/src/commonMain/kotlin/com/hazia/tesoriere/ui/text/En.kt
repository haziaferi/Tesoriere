package com.hazia.tesoriere.ui.text

import com.hazia.tesoriere.ui.state.CadenceChoice

/** English, as the mockups word it (SPEC R07, R16). */
object En : Strings {
    private fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

    override val appName = "Tesoriere"

    override val thisMonth = "This month"
    override val ledger = "Ledger"
    override val plan = "Plan"
    override val reports = "Reports"
    override val settings = "Settings"

    override val savings = "Savings"
    override val review = "Review"
    override val import = "Import"
    override val bankStatement = "Bank statement"
    override val addPayment = "Add payment"
    override val spentAgainstPlan = "Spent against plan"
    override val latestInLedger = "Latest in the ledger"
    override fun receiptsWaiting(n: Int) = if (n == 0) "No receipts waiting" else "${n(n, "receipt", "receipts")} waiting"
    override fun fromChatelaineLast(day: String) = "From Chatelaine, last on $day"
    override fun lastImportedFor(month: String) = "Last imported for $month"
    override val noReceiptFolderChosen = "No receipt folder chosen"
    override val choose = "Choose"
    override val receiptFolderNotFound = "Receipt folder not found"
    override val chooseAgain = "Choose again"
    override val show = "Show"
    override val filesStayInFolder = "They stay in the folder; nothing was recorded from them."
    override val filesNotTaken = "Files not taken"
    override val filesNotTakenNote = "These files stay in the folder and nothing was recorded from them."
    override val cannotBeRead = "Cannot be read"
    override fun folderGone(folder: String) = "$folder is gone or no longer allowed. No receipt was recorded."
    override fun filesNotTakenCount(n: Int) = "${n(n, "file", "files")} not taken"
    override fun folderFiles(n: Int) = "$n of the receipt folder’s files"
    override fun needsNewerFormat(version: Int) = "Needs a newer Tesoriere: format $version"
    override fun inCurrency(file: String, profile: String) = "In $file; this Profile is in $profile"
    override fun savingsLine(held: String, goals: Int, coverageDays: Int?) = listOfNotNull(
        if (goals > 0) "$held held in ${n(goals, "goal", "goals")}" else null,
        coverageDays?.let { "covers about ${days(it)}" },
    ).joinToString(" · ")
    override fun of(plan: String) = "of $plan"
    override fun amountOf(spent: String, plan: String) = "$spent of $plan"

    override val close = "Close"
    override val later = "Later"
    override val from = "From"
    override val fromChatelaine = "From Chatelaine"
    override val addAsCategory = "Add as a category"
    override val linkToCategory = "Link to a category"
    override val recordsAs = "Records as"
    override val closeThisReceipt = "Close this receipt?"
    override val stayInReview = "Stay in the review"
    override val closeAndLose = "Close and lose the changes"
    override val receiptWord = "receipt"
    override val receiptAndBank = "receipt and bank"
    override fun receiptOf(i: Int, n: Int) = "Receipt $i of $n"
    override fun fromChatelaineMoreWaiting(n: Int) = if (n == 0) fromChatelaine else "From Chatelaine · $n more waiting"
    override fun linesFrom(lines: Int, categories: Int) =
        "${n(lines, "line", "lines")} from ${n(categories, "Chatelaine category", "Chatelaine categories")}"
    override fun unlinkedNote(lines: Int) = "New in Chatelaine, with no category of this name here. " +
        if (lines == 1) "Its line is in no category yet." else "Its $lines lines are in no category yet."
    override fun unlinkedMovedNote(lines: Int) = "New in Chatelaine, with no category of this name here. " +
        if (lines == 1) "Its line is in a category on this receipt; nothing is linked." else "Its $lines lines are in categories on this receipt; nothing is linked."
    override fun needsCategory(names: List<String>) =
        "${joined(names, "and")} ${if (names.size == 1) "needs" else "need"} a category before this can be recorded."
    override fun record(total: String) = "Record $total"
    override fun noCategoryYet(name: String) = "$name: no category yet"
    override fun closeReceiptBody(linesMoved: Int, source: String?, links: List<Pair<String, String>>, added: List<String>): String {
        val pieces = listOfNotNull(
            if (linesMoved > 0) "${n(linesMoved, "line", "lines")} moved to another category" else null,
            source?.let { "the source changed to $it" },
        ) + links.map { (c, t) -> "$c linked to $t" } +
            listOfNotNull(if (added.isEmpty()) null else "${joined(added, "and")} added as ${if (added.size == 1) "a category" else "categories"}")
        val one = linesMoved + (if (source != null) 1 else 0) + links.size + added.size == 1
        return "${if (one) "Your change here will be lost" else "Your changes here will be lost"}: ${pieces.joinToString(", ")}. The receipt stays waiting."
    }
    override val leaveForLater = "Leave this receipt for later?"
    override val laterAndLose = "Later, and lose the changes"
    override fun lineLabel(name: String, pack: String?, quantity: Int) =
        (if (quantity > 1) "$quantity × " else "") + name + (pack?.let { ", $it" } ?: "")
    override fun namesDiffer(chatelaine: String, category: String) = "Called $chatelaine in Chatelaine; linked here to $category."
    override fun renameInChatelaine(chatelaine: String, category: String) =
        "$chatelaine is linked to $category. Rename it $category in Chatelaine so the names match."
    override fun addedAsCategory(name: String) = "$name added as a category."
    override val bankRowToPair = "Bank row to pair"
    override fun nameAndDay(name: String, day: String) = "$name, $day"
    override fun fromTheBank(categories: List<String>) = "${categories.joinToString(", ")}, from the bank · pairing records it now, as one payment"
    override fun pairsWithBankRow(text: String, day: String, amount: String) = "Pairs with the bank row $text of $day, $amount"
    override val fileTheDifference = "File the difference"
    override val moveALine = "Move a line"
    override fun nowIn(category: String) = "now in $category"
    override val inNoCategoryYet = "in no category yet"
    override fun movesKeepsLink(chatelaine: String) = "Moves this line on this receipt only. $chatelaine from Chatelaine keeps its link."
    override fun movesStaysUnlinked(chatelaine: String) = "Moves this line on this receipt only. $chatelaine from Chatelaine stays unlinked."
    override fun linkNamed(name: String) = "Link $name"
    override fun chatelaineCategoryWith(lines: Int) = "A Chatelaine category with ${n(lines, "line", "lines")} on this receipt"
    override fun linkNote(name: String) =
        "$name from Chatelaine goes into the category you pick, on this receipt and the next ones. You can change it in the settings."
    override val addACategory = "Add a category"
    override val planPerMonth = "Plan per month"
    override fun filedHere(name: String) = "$name from Chatelaine will be filed here, on this receipt and the next ones."

    override val suggestedReceipt = "Suggested receipt"
    override val pair = "Pair"
    override val notThis = "Not this"
    override val pairByHand = "Pair by hand"
    override val fileUnder = "File under…"
    override val thisStatement = "This statement"
    override val toRecordTicked = "To record, ticked"
    override val moneyOut = "Money out"
    override val moneyInToSavings = "Money in, to Savings"
    override val pairsWaiting = "Pairs waiting for you"
    override val recordedAlready = "Recorded already"
    override val statusPairSuggested = "Pair suggested"
    override val statusFileDifference = "Pair: file the difference to record it"
    override val statusToRecord = "To record"
    override val statusMoneyIn = "Money in, to Savings, not income"
    override val statusRecordedAlready = "Recorded already: tick only to record it again"
    override fun statementLine(file: String, range: String, rows: Int) = "$file · $range · ${n(rows, "row", "rows")}"
    override fun pairsWithReceipt(store: String, day: String, total: String) = "Pairs with the $store receipt of $day, $total"
    override fun difference(amount: String) = "Difference $amount"
    override fun suggestionLine(categories: List<String>) = "${categories.joinToString(", ")} · pairing records it now, as one payment"
    override val statusPaired = "Paired: recorded as one payment"
    override val statusRecurring = "Recurring expense, paid already: tick only to record it again"
    override val paired = "Paired"
    override val nothingToRecord = "Nothing to record"
    override val noBankRowsFound = "No bank rows found"
    override val statementFormats = "Tesoriere reads CSV statements with a date and an amount column, and OFX statements. Nothing was recorded."
    override val pairGone = "This pair can no longer be recorded."
    override val noReceiptsToPair = "No receipts to pair with."
    override val waiting = "waiting"
    override val recorded = "recorded"
    override val receipt = "Receipt"
    override fun rowsNeedCategory(n: Int) =
        "${n(n, "row", "rows")} ${if (n == 1) "needs" else "need"} a category before this can be recorded."
    override fun categoryDeletedSince(names: List<String>, amount: String) =
        if (names.size == 1) "${names.single()} was deleted since: pick a category for its $amount."
        else "${joined(names, "and")} were deleted since: pick a category for their $amount."
    override fun pairByHandNote(from: String, to: String, within: String) =
        "Receipts from $from to $to whose total is within $within come first; any receipt can be picked."
    override fun pairWith(store: String, day: String) = "Pair with $store, $day"
    override fun toPairWith(text: String, day: String) = "To pair with $text, $day"
    override val suggestedLoggedPayment = "Suggested payment, logged by you"
    override fun loggedSuggestionLine(categories: List<String>) = "${categories.joinToString(", ")} · pairing makes them one payment"
    override val loggedByYou = "Logged by you"
    override val receiptsSection = "Receipts"
    override val nearDayFirst = "Those near this row’s day come first; any of them can be picked."
    override val statusLeftUnticked = "Left unticked"
    override val statusSetAside = "Set aside"
    override val statusSetAsideBefore = "Set aside before: tick to record it"
    override val whyLeftOut = "Why is it left out?"
    override val setAsideExplain = "A row set aside moves no money. Its reason is kept, and the row comes back set aside on a later statement."
    override val reasonOwnAccounts = "Between my own accounts"
    override val reasonOwnAccountsSub = "To or from another account of yours"
    override val reasonNotMine = "Not mine"
    override val reasonNotMineSub = "Someone else’s, on a shared account"
    override val reasonCounted = "Already counted"
    override val reasonCountedSub = "You recorded it another way"
    override val reasonOther = "Other"
    override val reasonOtherSub = "Anything else, with a note"
    override val note = "Note"
    override val noBalance = "This file gives no balance, so its rows are not checked against one."
    override val balancesBreakHere = "The balances break here"
    override fun breakLine(file: String, rows: String, wentOut: String?, cameIn: String?) =
        "After this row the file says $file; its rows make $rows." + (wentOut?.let { " $it went out that the file does not list." } ?: "") +
            (cameIn?.let { " $it came in that the file does not list." } ?: "")
    override val addMissingRow = "Add the missing row"
    override val setAsideIncomplete = "Set aside as file incomplete"
    override fun breakNote(payee: String, amount: String) = "The balances break at $payee by $amount: add the missing row or set it aside first."
    override fun missingHere(missing: String, left: String?, more: String?, moreOut: String?) = "$missing missing here" +
        (left?.let { " · $it left to add" } ?: "") + (more?.let { " · $it more: add the money in next" } ?: "") +
        (moreOut?.let { " · $it more: add the money out next" } ?: "")
    override fun addedLeft(added: String, left: String?, more: String?, moreOut: String?) = "$added added by hand" +
        (left?.let { " · $it left to add" } ?: "") + (more?.let { " · $it more than is missing: add the money that came in" } ?: "") +
        (moreOut?.let { " · $it more than is missing: add the money that went out" } ?: "")
    override val addAnotherRow = "Add another row"
    override val leftToAdd = "Left to add"
    override val moneyIn = "Money in"
    override val differenceInFile = "Difference in the file"
    override val addedByHand = "Added by hand"
    override val statusAddedByHand = "Added by hand"
    override val toRecordLower = "to record"
    override fun missingAside(amount: String, note: String) = "$amount missing here, set aside as file incomplete: $note"
    override fun whereBreaks(payee: String, day: String) = "Where the balances break, at $payee, $day"
    override val day = "Day"
    override val fileUnderTitle = "File under"
    override val addedNote = "Marked as added by hand. When its bank row comes in a later statement, it is offered as its pair."
    override val addThisRow = "Add this row"
    override val fileIncomplete = "File incomplete"
    override fun missingAt(amount: String, payee: String, day: String) = "$amount missing at $payee, $day"
    override fun incompleteExplain(amount: String) = "The $amount is kept with this statement as missing from the file. It moves no money."
    override val whichAccount = "Which bank account is this?"
    override val whichAccountExplain = "The file gives balances but no account number. Files with the same columns will be matched to your answer."
    override fun lastStatement(day: String, amount: String) = "Last statement to $day, $amount"
    override val newBankAccount = "New bank account"
    override val newAccountExplain = "Shown only in Tesoriere. Its closing balance is kept to check the next statement."
    override val useThisName = "Use this name"
    override val bankAccount = "Bank account:"
    override fun betweenNote(account: String, day: String, kept: String, start: String, less: String?, more: String?) =
        "The last statement of $account ended on $day at $kept; this one starts from $start" +
            (more?.let { ", $it more. Money that came in between the two statements may explain it." }
                ?: ((less?.let { ", $it less" } ?: "") + ". Payments you logged by hand may explain it."))
    override val dismiss = "Dismiss"
    override val moveIntoGoalSection = "Or move it into a goal, to spend later"
    override fun goalHeld(amount: String) = "$amount held"
    override val countsInNoSpending = "counts in no spending now"
    override fun intoGoal(goal: String) = "Into $goal, to spend later"
    override val movedIntoGoals = "Of it, moved into goals"
    override val closeThisStatement = "Close this statement?"
    override fun closeStatementBody(added: Int, notes: Int, account: String?, incomplete: String?): String {
        val pieces = listOfNotNull(
            "${n(added, "row", "rows")} added by hand".takeIf { added > 0 },
            "${n(notes, "row", "rows")} set aside with a note".takeIf { notes > 0 },
            account?.let { "$it added as a bank account" },
            incomplete?.let { "$it set aside as file incomplete" },
        )
        val one = added + notes + (if (account != null) 1 else 0) + (if (incomplete != null) 1 else 0) == 1
        return "${if (one) "Your change here will be lost" else "Your changes here will be lost"}: ${pieces.joinToString(", ")}."
    }
    override fun otherNote(note: String) = "Other: $note"
    override val remove = "Remove"
    override val moneySetAside = "Set aside"
    override val setAsideBefore = "Set aside before"
    override fun setAsideAmount(amount: String) = "Set aside $amount"
    override fun rowsNeedReason(n: Int) =
        "${n(n, "row", "rows")} left unticked ${if (n == 1) "needs" else "need"} a reason before this can be recorded."
    override fun recordRows(n: Int, out: String?, inn: String?, aside: String?) =
        "Record ${n(n, "row", "rows")}: " + listOfNotNull(out?.let { "$it out" }, inn?.let { "$it in" }, aside?.let { "$it set aside" }).joinToString(", ")
    override fun statementStrip(ticked: Int, pairs: Int, recorded: Int, unticked: Int, aside: Int, asideMoney: String?, asideBefore: Int) = listOfNotNull(
        "$ticked ticked".takeIf { ticked > 0 },
        "${n(pairs, "pair", "pairs")} waiting for you".takeIf { pairs > 0 },
        "$unticked left unticked".takeIf { unticked > 0 },
        "$aside set aside".takeIf { aside > 0 },
        asideMoney?.let { "$it set aside" },
        "$asideBefore set aside before".takeIf { asideBefore > 0 },
        "$recorded recorded already".takeIf { recorded > 0 },
    ).joinToString(" · ")

    override val newPayment = "New payment"
    override val editThePayment = "Edit the payment"
    override val payment = "Payment"
    override val amount = "Amount"
    override val category = "Category"
    override val splitAcrossCategories = "Split across categories"
    override val spentWithThisPayment = "Spent, with this payment"
    override val splitThePayment = "Split the payment"
    override val parts = "Parts"
    override val leftToFile = "Left to file"
    override val uncategorised = "Uncategorised"
    override val addAPart = "Add a part"
    override val date = "Date"
    override val payee = "Payee"
    override val bankRow = "Bank row"
    override val noneEnteredByHand = "none, entered by hand"
    override val split = "Split"
    override val edit = "Edit"
    override val search = "Search"
    override val movedFromSavings = "Moved from Savings"
    override fun inAll(total: String) = "$total in all"
    override fun savePayment(amount: String) = "Save payment, $amount"
    override fun splitNote(remainder: String) = "$remainder is in no category yet. Give it to a part to save."
    override fun splitStrip(inCategories: String, left: String) = "$inCategories in categories · $left left to file"
    override val saveFailed = "This could not be saved. Nothing was recorded. Try again."
    override fun loggedByHandInto(month: String) = "Logged by hand, into $month"
    override fun categoryWithPayment(category: String, spent: String, plan: String) =
        "$category this month, with this payment: $spent of $plan"
    override fun categoryThisMonth(category: String) = "$category this month"
    override fun today(day: String) = "Today, $day"
    override fun toGoal(name: String) = "To goal: $name"
    override val incomeSalaryByHand = "Income: salary, logged by hand"
    override val fromSavingsSource = "from Savings"
    override fun categoryList(names: List<String>, difference: Boolean) = (names + listOfNotNull("difference".takeIf { difference })).joinToString(", ")

    override val newCategory = "New category"
    override val usedBefore = "Used before"
    override val whoWasPaid = "Who was paid"
    override val changeThePayment = "Change the payment"
    override val weekdayInitials = listOf("M", "T", "W", "T", "F", "S", "S")
    override fun partOf(payee: String, amount: String) = "Part of $payee, $amount"
    override fun spentThisMonth(spent: String, plan: String) = "$spent of $plan this month"
    override fun comesFrom(amount: String) = "Where the $amount comes from"
    override fun goalSaved(amount: String) = "$amount saved"
    override fun nowOn(day: String) = "now $day"
    override fun useTyped(text: String) = "Use “$text”"
    override fun lastOn(day: String) = "last on $day"
    override fun goalHolds(goal: String, amount: String) = "$goal holds $amount"
    override fun goalShortBody(rest: String) = "This payment takes all of it, and the other $rest comes from Savings."
    override fun takeFromSavings(rest: String) = "Take $rest from Savings"

    override val categories = "Categories"
    override val goals = "Goals"
    override val recurringExpenses = "Recurring expenses"
    override val add = "Add"
    override val perMonth = "/month"
    override fun monthlyUntil(amount: String, month: String) = "$amount a month, until $month"
    override fun startMonth(month: String) = "Start $month"
    override fun startMonthAsk(month: String) = "Start $month?"
    override fun newMonthBody(left: String, month: String, zero: String, due: List<String>) =
        "$left stays as it is. $month starts with every category at $zero spent and the same plans" + when (due.size) {
            0 -> "."
            1 -> "; ${due[0]}, is due on 1 $month."
            else -> "; ${due.dropLast(1).joinToString("; ")}, and ${due.last()}, are due on 1 $month."
        }
    override val notYet = "Not yet"

    override val coverage = "Coverage"
    override val ofSavingsAtRecentSpending = "of Savings at recent spending"
    override val coverageNotYet = "shown once there is spending to compare Savings with"
    override val ageOfMoney = "Age of money"
    override val incomeAndExpenses = "Income and expenses"
    override val changeMonth = "Change month"
    override val monthTitle = "Month"
    override val forTheReports = "For the reports"
    override fun amountSpent(amount: String) = "$amount spent"
    override fun spendingIn(month: String) = "Spending in $month"
    override fun monthSoFar(month: String) = "$month, so far"
    override fun days(n: Int) = n(n, "day", "days")
    override fun ageOfMoneyLine(threeMonthsAgo: Int?) = "days a euro waits before it is spent" +
        (threeMonthsAgo?.let { "; $it three months ago" } ?: "")

    override val lookAndLanguage = "Look and language"
    override val theme = "Theme"
    override val accent = "Accent"
    override val steel = "Steel"
    override val mauve = "Mauve"
    override val language = "Language"
    override val asTheDevice = "As the device"
    override val themePickerLine = "Light or dark"
    override val light = "Light"
    override val dark = "Dark"
    override val chatelaineReceipts = "Chatelaine receipts"
    override val receiptFolder = "Receipt folder"
    override val pickUpReceipts = "Pick up receipts"
    override val whenTheAppOpens = "When the app opens"
    override val categoryLinks = "Category links"
    override val categoryLinksHeader = "Category links: Chatelaine → Tesoriere"
    override val linksNote = "A change files the next receipts; receipts recorded before stay as they are."
    override val yourData = "Your data"
    override val backupAndCopies = "Backup and automatic copies"
    override val appLock = "App lock"
    override val profiles = "Profiles"
    override val trash = "Trash"
    override val scienceTopics = "Science topics"
    override val off = "Off"
    override fun items(n: Int) = n(n, "item", "items")
    override fun linked(n: Int) = "$n linked"
    override fun weeklyLastOn(day: String) = "Weekly, last on $day"
    override fun languageValue(device: Lang) = "${if (device == Lang.EN) "English" else "Italian"}, as the device"
    override fun languageLine(device: Lang) = "Language: ${languageValue(device)}"

    override val startEmpty = "Start empty"
    override val startEmptyLine = "Set your Savings and categories by hand."
    override val importSciFin = "Import a Sci-Fin backup"
    override val importSciFinLine = "Brings over your ledger, categories, goals and settings."
    override val tagline = "Savings, categories and the receipts Chatelaine sends, kept on this device."
    override val change = "Change"
    override val languagePicked = "Language: English"
    override val languagePickerLine = "The words of the app; what you typed stays as typed"
    override fun asTheDeviceIs(device: Lang) = "As the device: ${if (device == Lang.EN) "English" else "Italian"}"
    override val english = "English"
    override val italiano = "Italiano"
    override val firstProfileName = "Main"

    override val accounts = "Accounts"
    override val ledgerRows = "Ledger rows"
    override val categoryForEachExpense = "A category for each recurring expense"
    override val sciFinKeptNone = "Sci-Fin kept none. Each one’s payments go into the category you give it from now on."
    override val pickOrCreate = "Pick or create a category"
    override val categoryForEachCard = "A category for each card’s payments"
    override val passwordOfBackup = "Password of the backup"
    override val wrongPassword = "That password does not open this file. Nothing was imported. Try again."
    override val openTheBackup = "Open the backup"
    override val theBackup = "The backup"
    override val exported = "Exported"
    override val encrypted = "Encrypted"
    override val yesWithPassword = "yes, with a password"
    override val eachArrivesNew = "Each Sci-Fin Profile in it arrives as a new Profile here; nothing is merged into this one."
    override val pickAnotherFile = "Pick another file"
    override val newerSciFin = "This backup is from a newer Sci-Fin"
    override val notABackup = "This is not a Sci-Fin backup"
    override val notABackupLine = "Tesoriere cannot read it as a backup file. Nothing was imported."
    override val otherApp = "This backup is from another app"
    override val otherAppLine = "It was not made by Sci-Fin. Nothing was imported."
    override val newerFormat = "This backup is locked in a newer way"
    override val newerFormatLine = "Its encryption is newer than this Tesoriere can open. Nothing was imported."
    override val damaged = "This backup is damaged"
    override val damagedLine = "Part of it cannot be read, so none of it was imported. Export a new backup from Sci-Fin."
    override val name = "Name"
    override val notSetYet = "Not set yet"
    override val setSavings = "Set Savings"
    override fun setSavingsTo(amount: String) = "Set Savings, $amount"
    override val setSavingsNote = "The money you have, not set aside in a goal. Changing it later logs the change in the ledger."
    override val noCategoriesYet = "No categories yet: add them in Plan."
    override fun spentIn(month: String, amount: String) = "Spent in $month: $amount"
    override val save = "Save"
    override fun saveNamed(name: String) = "Save $name"
    override val goal = "Goal"
    override val moneySetAsideOutOfSavings = "Money set aside out of Savings"
    override val target = "Target"
    override val savedSoFar = "Saved so far"
    override val planItBy = "Plan it by"
    override val aDate = "A date"
    override val aMonthlyAmount = "A monthly amount"
    override val by = "By"
    override val eachMonth = "Each month"
    override fun aMonth(amount: String) = "$amount a month"
    override fun goalNote(plan: String?) = (plan?.let { "$it. " } ?: "") +
        "If you change what is saved so far, the difference comes out of Savings or goes back to it."
    override val noTargetNote = "Without a target, the goal has no date and no monthly amount."
    override val savedComesOutOfSavings = "What you have saved so far comes out of Savings."
    override val recurringExpense = "Recurring expense"
    override val knownInAdvance = "A cost known in advance"
    override val amountEachTime = "Amount, each time"
    override val every = "Every"
    override val nextDue = "Next due"
    override val firstDay = "First day"
    override val secondDay = "Second day"
    override fun dayNumber(n: Int) = "Day $n"
    override fun setsAside(share: String, category: String) = "Sets aside $share a month in $category until it is due."
    override fun dueThen(next: String, then: String) = "Next due $next, then $then."
    override fun twiceAMonthNote(total: String, next: String, then: String) = "$total a month. ${dueThen(next, then)}"
    override fun cadenceOption(c: CadenceChoice) = when (c) {
        CadenceChoice.WEEK -> "Every week"
        CadenceChoice.TWO_WEEKS -> "Every 2 weeks"
        CadenceChoice.TWO_DAYS -> "Twice a month, on two days you pick"
        CadenceChoice.MONTH -> "Every month, on the same date"
        CadenceChoice.DAYS_30 -> "Every 30 days"
        CadenceChoice.TWO_MONTHS -> "Every 2 months, on the same date"
        CadenceChoice.DAYS_60 -> "Every 60 days"
        CadenceChoice.YEAR -> "Every year, on the same date"
        CadenceChoice.DAYS_365 -> "Every 365 days"
    }
    override fun cadenceValue(c: CadenceChoice) =
        if (c == CadenceChoice.TWO_DAYS) "Month, on two days you pick" else cadenceOption(c).removePrefix("Every ").replaceFirstChar { it.uppercase() }
    override fun howOften(name: String) = "How often $name is due"
    override fun ofEveryMonthFor(name: String) = "Of every month, for $name"
    override fun tapADay(taken: Int, takenIsFirst: Boolean) = "Tap a day to pick it. Day $taken is already the ${if (takenIsFirst) "first" else "second"} day."
    override val shortMonthNote = "In a month without this day, the last day of the month counts."
    override fun dueLine(c: CadenceChoice, day: String, share: String?, days: Pair<Int, Int>?): String {
        val how = when (c) {
            CadenceChoice.WEEK -> "weekly"
            CadenceChoice.TWO_WEEKS -> "every 2 weeks"
            CadenceChoice.TWO_DAYS -> days?.let { (a, b) -> "on the ${ordinal(a)} and the ${ordinal(b)}" } ?: "twice a month"
            CadenceChoice.MONTH -> "monthly"
            CadenceChoice.DAYS_30 -> "every 30 days"
            CadenceChoice.TWO_MONTHS -> "every 2 months"
            CadenceChoice.DAYS_60 -> "every 60 days"
            CadenceChoice.YEAR -> "yearly"
            CadenceChoice.DAYS_365 -> "every 365 days"
        }
        return "due $day · $how" + (share?.let { ", $it a month" } ?: "")
    }
    private fun ordinal(n: Int) = "$n" + when {
        n in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }

    override fun moveToTrashAsk(name: String) = "Move $name to the Trash?"
    override fun goalTrashBody(amount: String) =
        "It holds $amount. Return it to Savings, or it goes to the Trash with the goal and no longer counts. The Trash keeps it for 30 days."
    override fun moveAndReturn(amount: String) = "Move it, return $amount"
    override fun moveWithIts(amount: String) = "Move it with its $amount"
    override fun keepItem(name: String) = "Keep $name"
    override fun linkedTrash(name: String, owed: String?, loan: Boolean, alone: Boolean) =
        "The ${if (loan) "loan" else "card"} $name${owed?.let { ", with $it still owed," } ?: ""} goes to the Trash with it." +
            if (alone) " The Trash keeps both for 30 days." else ""
    override val goalGone = "The goal it came from was deleted"
    override val accountGone = "The account it was charged to was deleted"
    override fun savingsInstead(amount: String, back: Boolean) = if (back) "$amount goes back to Savings instead." else "$amount comes out of Savings instead."
    override val accountGoneBody = "It is no longer in the app, so its balance does not change."
    override val keepThePayment = "Keep the payment"
    override fun recurringTrashBody(amount: String, day: String, negative: String, category: String, month: String) =
        "$amount is set aside for $day. Returned to Savings, it counts as $negative in $category for $month. Otherwise it stays counted as spent. The Trash keeps the expense for 30 days."
    override fun moveLeaveSpent(amount: String) = "Move it, leave $amount as spent"
    override val anotherCategory = "Another category"
    override fun beforeTrash(category: String, item: String?) =
        if (item == null) "Before $category goes to the Trash" else "For $item, before $category goes to the Trash"
    override fun onlyCategory(category: String) = "$category is in use and it is your only category. Add another one in Plan first, to take its place."
    override fun partsNotTheAmount(parts: String, amount: String) = "The split comes to $parts, not $amount. Change its parts to save."
    override val pickACategoryToSave = "Pick a category to save."
    override fun categoryTrashNote(category: String, item: String?, monthly: String?) =
        (if (item != null && monthly != null) "$item, $monthly a month, goes into the category you pick from now on."
        else "Everything that files under $category goes into the category you pick from now on.") +
            " What was already spent stays in $category. The Trash keeps $category for 30 days."
    override fun moveNamedToTrash(name: String) = "Move $name to the Trash"
    override fun spentOfIn(spent: String, plan: String, month: String) = "$spent of $plan in $month"

    override val changeSavings = "Change Savings"
    override fun savingsNow(amount: String) = "Now $amount"
    override fun savingsCorrection(signed: String) = "The money you have, not set aside in a goal. Adds a correction of $signed to the ledger."
    override val closeWithoutSaving = "Close without saving?"
    override val notSavedYet = "What you changed here is not saved yet."
    override val keepEditing = "Keep editing"
    override fun changeMonthToo(month: String) = "Change $month too?"
    override fun monthDifference(month: String, name: String, amount: String, more: Boolean, days: List<String>) =
        "$month is already counted with the old details. With the new ones, $name takes $amount ${if (more) "more" else "less"} from Savings, on ${joined(days, "and")}."
    override fun returnToSavings(amount: String) = "Return $amount to Savings"
    override fun leaveAsItIs(month: String) = "Leave $month as it is"

    override fun bankRowLine(text: String, day: String) = "$text, $day"
    override val notMatchedYet = "not matched yet"
    override fun removeNote(missing: String) = "Remove the note, $missing missing"
    override fun removeAdded(amount: String) = "Remove the added row, $amount"

    override val movedTitle = "Your data file was damaged"
    override fun movedBody(file: String) =
        "Tesoriere set it aside as $file and started with an empty file. Nothing was deleted. Restore your latest backup to bring your data back."
    override val notMovedTitle = "Your data file is damaged"
    override val notMovedBody = "Tesoriere could not set it aside, so it did not open it. Nothing was deleted. Make room on the device or move the file yourself, then open Tesoriere again."
    override val noSpaceTitle = "Not enough free space"
    override val noSpaceBody = "Before this update Tesoriere keeps a copy of your data, and there is no room for it. Your data is as it was. Free some space, then try again."
    override val newerTitle = "Your data is from a newer Tesoriere"
    override fun newerBody(theirs: Int, ours: Int) =
        "It was saved by a version that writes schema $theirs; this one reads up to schema $ours. Nothing was changed. Install the newer Tesoriere."
    override val updateFailedTitle = "The update of your data did not finish"
    override val updateFailedBody = "Your data is as it was before, and a copy is kept beside it. Tesoriere will try again when it opens next."
    override val notReadTitle = "Tesoriere could not read your data"
    override val notReadBody = "The file is in place and nothing was changed. Restart the device, then open Tesoriere again."
    override val busyTitle = "Tesoriere is already open"
    override val busyBody = "Another Tesoriere window is using your data. Close it first, then open Tesoriere here."
    override val unreadableTitle = "A data file was damaged"
    override val unreadableBody = "Tesoriere kept the damaged file and deleted nothing, but its note of which file and when can no longer be read. If your figures are not what you expect, restore your latest backup."
    override val tryAgain = "Try again"
    override val carryOn = "Continue"

    override val spent = "Spent"
    override fun inMonth(month: String) = "In $month"
    override val moveToTrash = "Move to the Trash"
    override val payeeCategoryOrAmount = "Payee, category or amount"
    override fun foundInEveryMonth(n: Int) = "$n found, in every month"
    override fun stored(label: String) = label
    override val writtenByTheApp = "written by the app"
    override fun schemaLine(schema: Int, exportedDay: String?) = "Schema $schema" + (exportedDay?.let { " · exported $it" } ?: "")
    override fun dayAndYear(day: String, year: Int) = "$day $year"
    override fun arrivesAsNew(profile: String) = "Profile “$profile”, arrives as a new Profile"
    override fun cardPaidOff(card: String) =
        "Sci-Fin paid $card off with no category. Its payments go into the category you give it, so what the card paid counts once."
    override fun needCategory(names: List<String>) =
        "${joined(names, "and")} ${if (names.size == 1) "needs" else "need"} a category before this can be imported."
    override fun importProfiles(n: Int) = "Import ${n(n, "Profile", "Profiles")}"
    override fun newerSchemaLine(schema: Int, highest: Int) =
        "Its schema is $schema; Tesoriere reads Sci-Fin backups up to schema $highest. Nothing was imported."
    override fun forItem(name: String) = "For $name"
    override fun forAYear(name: String, amount: String) = "For $name, $amount a year"
    override fun forAMonth(name: String, amount: String) = "For $name, $amount a month"
    override fun inProfile(profile: String) = "in Profile “$profile”"
    override fun createdInProfile(profile: String, plan: String) = "It is created in Profile “$profile” as it arrives, with a plan of $plan."
    override fun addNamed(name: String) = "Add $name"
}

/** [names] as a list: `A`, `A and B`, `A, B and C`, with [and] the language's word. */
internal fun joined(names: List<String>, and: String): String =
    if (names.size <= 1) names.joinToString() else names.dropLast(1).joinToString(", ") + " $and " + names.last()
