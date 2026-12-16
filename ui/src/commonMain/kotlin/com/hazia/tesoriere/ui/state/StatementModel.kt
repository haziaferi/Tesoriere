package com.hazia.tesoriere.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.minusDays
import com.hazia.tesoriere.engine.plusDays
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.pairing.PAIR_DAYS_AFTER
import com.hazia.tesoriere.pairing.PairProblem
import com.hazia.tesoriere.pairing.Pairing
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.statements.BalanceBreak
import com.hazia.tesoriere.statements.Balances
import com.hazia.tesoriere.statements.BankRow
import com.hazia.tesoriere.statements.BreakId
import com.hazia.tesoriere.statements.KeptAccount
import com.hazia.tesoriere.statements.SinceLast
import com.hazia.tesoriere.statements.Statement
import com.hazia.tesoriere.statements.ReviewRow
import com.hazia.tesoriere.statements.RowStatus
import com.hazia.tesoriere.statements.SetAside
import com.hazia.tesoriere.statements.SetAsideReason
import com.hazia.tesoriere.statements.StatementImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.concurrent.Volatile

/** Where a statement opened stands: being read, read with no bank row (or too large to read), or under review (SPEC R16 Statement import). */
enum class StatementStep { READING, NO_ROWS, REVIEW }

/**
 * How a row reads (SPEC R16 Statement import; mockups `statement-import`, `statement-paired`):
 * a pair suggested, or one whose difference is to be filed first; paired, recorded as one payment;
 * to record; money in; recorded already; a recurring expense paid already.
 */
enum class RowLook {
    PAIR_SUGGESTED, PAIR_DIFFERENCE, PAIRED, TO_RECORD, MONEY_IN, RECORDED_ALREADY, RECURRING,
    /** Left unticked with no reason yet, set aside with one, and set aside by an earlier review (SPEC R154). */
    LEFT_UNTICKED, SET_ASIDE, SET_ASIDE_BEFORE,
    /** A row the file lacks, added by hand where its balances break (SPEC R152). */
    ADDED,
}

/**
 * The receipt's payment a row pairs with, as its box shows it (SPEC R37, R39, R118, R119): its
 * store, day and total, the categories it is filed under, the difference to file and the category
 * picked for it, the categories deleted since ([missing], what their parts hold, and the category
 * picked in their place), whether Pair is on, and whether the user picked it by hand (SPEC R40).
 */
data class PairBox(
    val paymentId: String,
    val store: String,
    val day: LocalDate,
    val total: Money,
    val categories: List<String?>,
    val difference: Money,
    val differenceCategoryId: String?,
    val missing: List<String>,
    val missingAmount: Money,
    val replacementCategoryId: String?,
    val canPair: Boolean,
    val hand: Boolean,
    /** The payment was logged by hand, not from a receipt (SPEC R153): the box names a payment, not a receipt. */
    val logged: Boolean = false,
)

/**
 * One row as the import shows it, under its own [key]: the bank row, how it reads, its tick (null
 * for none, as on a pair), whether it is ticked and recorded already, the category it is filed
 * under, whether it shows the File under field and Pair by hand, the pair's box, and [gone] when a
 * pair it named can no longer be recorded (SPEC R119), the row then to record alone.
 */
data class RowView(
    val key: String,
    val row: BankRow,
    val look: RowLook,
    val tick: Boolean?,
    val ticked: Boolean,
    val duplicate: Boolean,
    val categoryId: String?,
    val field: Boolean,
    val pairByHand: Boolean,
    val box: PairBox?,
    val gone: Boolean,
    /** A row left unticked shows the reason's field in place of File under (SPEC R154), with [reason] given, if any. */
    val reasonField: Boolean = false,
    val reason: SetAside? = null,
    /** The Goal an outflow is moved into, shown in place of its category (SPEC R107). */
    val intoGoalId: String? = null,
)

/**
 * The import as shown (SPEC R16 Statement import, R107): the file's name, its first and last day,
 * the rows, what Record would record ([count] rows, [moneyOut], [moneyIn]), the pairs waiting,
 * the rows paired and those recorded already, how many ticked rows still need a category, and
 * whether Record is on.
 */
data class StatementView(
    val name: String,
    val from: LocalDate,
    val to: LocalDate,
    val rows: List<RowView>,
    val count: Int,
    val moneyOut: Money,
    val moneyIn: Money,
    val pairsWaiting: Int,
    val paired: Int,
    val recordedAlready: Int,
    val needCategory: Int,
    val canRecord: Boolean,
    val writing: Boolean,
    /** Category names by id. */
    val names: Map<String, String>,
    /** The money set aside in this review, the rows left unticked with no reason, those set aside, and those set aside before (SPEC R154). */
    val moneySetAside: Money = 0,
    val leftUnticked: Int = 0,
    val setAside: Int = 0,
    val setAsideBefore: Int = 0,
    /** The checks of the statement's balances (SPEC R150, R151, R152). */
    val checks: Checks = Checks(),
    /** Of the money out, what moves into Goals (SPEC R107), and the Goals' names by id. */
    val movedIntoGoals: Money = 0,
    val goals: Map<String, String> = emptyMap(),
    /** The last Record or Pair was not stored (SPEC R141). */
    val failed: Boolean = false,
)

/**
 * Where a file's balances break (SPEC R150) after [at], the row under [rowKey]: the file's figure, the
 * rows' one, and what accounts for it, the rows added by hand (SPEC R152), the newest on top, and the
 * money set aside as File incomplete with its note (SPEC R154); [open] while they do not cover it. A
 * row added there is dated from [from], the row before's day, to the break row's own.
 * [left] is what is left to add, signed as a row would be; [addedSum] the rows added, signed; and
 * [asideAmount] the money set aside, signed. [id] is the break itself, its row's place in the file;
 * [key], its steps' key, is the row's key, or, for the closing line's break on a row that breaks
 * too, a key of its own.
 */
data class BreakView(
    val key: String, val rowKey: String, val id: BreakId, val at: BankRow, val fileBalance: Money, val rowsBalance: Money, val missing: Money,
    val open: Boolean, val added: List<RowView>, val aside: String?, val from: LocalDate = at.date,
    val left: Money = missing, val addedSum: Money = 0, val asideAmount: Money = 0,
)

/**
 * The statement checks as shown (SPEC R150, R151): whether the file gives no balance, its breaks,
 * the money in breaks not accounted for, the rows added by hand, the question of which bank
 * account it is with the accounts named before, the account it is of, and the note from its
 * previous statement, null once dismissed or when the two agree.
 */
data class Checks(
    val noBalance: Boolean = false,
    val breaks: List<BreakView> = emptyList(),
    val difference: Money = 0,
    val added: Int = 0,
    val askAccount: Boolean = false,
    val accounts: List<KeptAccount> = emptyList(),
    val account: String? = null,
    val sinceLast: SinceLast? = null,
    /** The money in breaks set aside as File incomplete, which the strip names as money (mockup `statement-file-incomplete`). */
    val asideMoney: Money = 0,
    /**
     * What is left to add at the open breaks a row was added at, signed, which the PC's summary names (mockup
     * `statement-part`): their sum while they all lean one way; null with none, or when they lean apart.
     */
    val leftToAdd: Money? = null,
)

/**
 * What Pair by hand offers (SPEC R40, R153): a receipt payment recorded ([waiting] false), a receipt
 * still waiting, or a payment logged by hand ([logged], filed under [categoryId]); and whether it
 * meets the row as R37 says, or, logged by hand, is dated near the row's day.
 */
data class HandChoice(
    val id: String, val store: String, val day: LocalDate, val total: Money, val waiting: Boolean, val inRange: Boolean,
    val logged: Boolean = false, val categoryId: String? = null,
)

/** A Goal short of what Pair would take, asked first (SPEC R54, mockup `goal-short`), for the row under [key]. */
data class PairGoalAsk(val key: String, val short: GoalShort)

/**
 * A bank statement opened for import (SPEC R16 Statement import, R26, R37-R40, R103-R108, R118,
 * R119), held by [AppModel] beside the way back so a recreated Activity finds it as it was. [read]
 * decodes the file ([decodeText]), parses it as OFX when its text holds `<OFX>` in any case and as
 * CSV otherwise, and builds the review, off the calling thread; a read that ends after Close is
 * dropped. Until Record nothing is written: ticks, categories, differences and turned-down
 * suggestions live here, kept under each row's own key. Pair is the exception the engine and the
 * mockups make (SPEC R119, "pairing records it now"): it writes at once through
 * [Pairing.pairBankWithPayment], and so does Record of a waiting receipt's review opened from Pair
 * by hand. Record writes the ticked rows through [StatementImport.confirm]. Every outflow is filed
 * from Savings under one category (PR E's scope); money in goes to Savings. [data] is the Profile
 * as shown, [waiting] the receipts waiting in the folder.
 */
class StatementModel(
    val file: OpenedFile,
    private val model: AppModel,
    private val data: () -> ProfileData? = { model.state.value.profile },
    private val waiting: () -> List<ReceiptFile> = { model.receipts.waiting.value.ready },
) {
    val name: String get() = file.name

    var step by mutableStateOf(StatementStep.READING)
        private set

    /** The review as the engine built it, with the user's ticks, categories and turned-down suggestions, and the pairs the engine named since. */
    private var rows by mutableStateOf<List<ReviewRow>>(emptyList())

    /** Each row's own key, in the review's order (the order never changes). */
    private var keys: List<String> = emptyList()

    /**
     * What the user did on a row that the engine's row does not hold: the difference's category, the
     * one in place of a category gone, a receipt picked by hand, and the suggestion turned down.
     */
    private data class Held(
        val differenceCategory: String? = null,
        val replacement: String? = null,
        val hand: String? = null,
        val rejected: Boolean = false,
        /** Ticked or unticked by hand, as a row whose pair is gone keeps it. */
        val ticked: Boolean? = null,
    )

    private var held by mutableStateOf<Map<String, Held>>(emptyMap())

    /** The receipt picked on Pair by hand's page, by row. */
    private var picks by mutableStateOf<Map<String, String>>(emptyMap())

    /** The rows whose Pair by hand page has acted since it opened: its action is off until the page opens again. */
    private var handUsed by mutableStateOf<Set<String>>(emptySet())

    /** A write of Pair or Record runs: every action is off, and Close is BUSY. */
    var writing by mutableStateOf(false)
        private set

    /** The last Record or Pair was not stored: the review says so until the next. */
    var failed by mutableStateOf(false)
        private set

    /** Closed or recorded: the screens leave the import. */
    var done by mutableStateOf(false)
        private set

    var goalAsk by mutableStateOf<PairGoalAsk?>(null)
        private set

    /** Counts the reads and writes started and the import's end: a result applies only under the count it started with. */
    @Volatile
    private var generation = 0

    /** The statement's rows as parsed, and the day the review was built on: a rebuild reviews them again. */
    private var parsed: List<BankRow> = emptyList()

    /** The statement as read, where its balances break, and the rows added by hand or set aside there (SPEC R150, R152, R154). */
    private var statement: Statement = Statement(emptyList())
    var breaks: List<BalanceBreak> = emptyList()
        private set

    /** The statement's closing balance and day (SPEC R150), worked out once off the main thread by [read]. */
    private var closing: Pair<Money, LocalDate>? = null

    /** What [read] works out off the calling thread. */
    private class Read(val statement: Statement, val rows: List<ReviewRow>, val breaks: List<BalanceBreak>, val closing: Pair<Money, LocalDate>?)

    /** A row added by hand at a break, or a File incomplete set aside there, under its own [key] (SPEC R152, R154). */
    private data class Hand(val key: String, val row: ReviewRow)

    private var added by mutableStateOf<List<Hand>>(emptyList())
    private var handCount = 0

    /** The rows added by hand and set aside at breaks, as Record takes them. */
    private val addedRows: List<ReviewRow> get() = added.map { it.row }

    /** The bank account the user named for a file that names none (SPEC R151), and whether the note from the previous statement was dismissed (SPEC R150). */
    private var namedAccount by mutableStateOf<String?>(null)
    private var noteDismissed by mutableStateOf(false)

    /** The account the statement is of: the one it names, the one kept with its header line, or the one named here (SPEC R151). */
    private fun accountOf(d: ProfileData): String? = namedAccount ?: Balances.account(d, statement)

    /** Change, by the account's name: the question of which bank account it is asked again (SPEC R151). */
    private var changing by mutableStateOf(false)

    fun changeAccount() { if (!writing && !done) changing = true }

    /** Names the statement's bank account (SPEC R151): one named before, or a new name. */
    fun nameAccount(name: String) {
        if (writing || done || name.isBlank()) return
        namedAccount = name.trim()
        changing = false
        noteDismissed = false
    }

    /** Dismisses the note from the previous statement (SPEC R150); Record was on all along. */
    fun dismissNote() { noteDismissed = true }

    /**
     * Adds a row the file lacks at the break [at] (SPEC R152), beside any added there before:
     * ticked, of either sign and any amount, past the break too; an outflow filed
     * under [categoryId]; money in goes to Savings as any row of money in, under no category,
     * so [categoryId] is then not asked.
     */
    fun addMissing(at: BreakId, day: LocalDate, amount: Money, payee: String, categoryId: String?) {
        if (writing || done || payee.isBlank() || amount == 0L) return
        if (amount < 0 && categoryId == null) return
        val from = breaks.firstOrNull { it.id == at }?.from ?: return
        val r = StatementImport.addedRow(at, day, amount, payee.trim(), from)
        val filed = if (amount < 0 && categoryId != null) r.copy(draft = StatementImport.draft(r.row, listOf(Part(categoryId, -amount)))) else r
        added = added + Hand("added:${++handCount}", filed)
    }

    /** Sets what is left of the difference at the break [at] aside as File incomplete with [note], in place of one set aside before (SPEC R150, R152, R154). */
    fun setAsideBreak(at: BreakId, note: String) {
        if (writing || done || note.isBlank()) return
        val br = breaks.firstOrNull { it.id == at } ?: return
        val rest = added.filter { it.row.addedAt != at || it.row.include }
        val aside = StatementImport.fileIncomplete(br, note.trim(), rest.map { it.row })
        if (aside.row.amount == 0L) return
        added = rest + Hand("added:${++handCount}", aside)
    }

    /** Takes back the File incomplete at the break [at], to choose again (mockups `statement-file-incomplete`, `statement-rest-aside`'s Remove); the rows added there stay. */
    fun undoAside(at: BreakId) { if (!writing && !done) added = added.filter { it.row.addedAt != at || it.row.include } }

    /**
     * Remove on the row added by hand under [key] (mockup `statement-missing-added`): it alone goes, and with it a File
     * incomplete set aside at its break, which was for the rest it left; the break comes back with what is left.
     */
    fun removeAdded(key: String) {
        if (writing || done) return
        val at = added.firstOrNull { it.key == key }?.row?.addedAt ?: return
        added = added.filter { it.key != key && (it.row.addedAt != at || it.row.include) }
    }

    /** The outflow added by hand under [key] filed under [categoryId] instead (SPEC R152; its category stays a live field). */
    fun fileAdded(key: String, categoryId: String) {
        if (writing || done) return
        added = added.map { h ->
            val r = h.row
            if (h.key == key && r.include && r.row.amount < 0) h.copy(row = r.copy(draft = StatementImport.draft(r.row, listOf(Part(categoryId, -r.row.amount))))) else h
        }
    }
    private var today: LocalDate = LocalDate(1970, 1, 1)

    /** The Profile data the review was built from, or null when it is to be built again. */
    @Volatile
    private var builtFrom: ProfileData? = null

    /**
     * Reads the file off the calling thread and builds the review (SPEC R103-R107); nothing applies
     * once the import ended. Should the Profile shown have changed during the read (a receipt
     * recorded meanwhile, say), the review is built again on it, so its pairs are suggested.
     */
    suspend fun read() {
        val mine = ++generation
        if (done) return
        val d = data() ?: return
        val day = model.state.value.today
        val read = withContext(Dispatchers.Default) {
            val none = Read(Statement(emptyList()), emptyList(), emptyList(), null)
            if (file.tooLarge) return@withContext none
            val text = decodeText(file.bytes)
            val st = StatementImport.statement(text)
            val p = st.rows
            // past the cap the statement is refused as too large, before any review is built;
            // the closing balance is worked out here once, as the breaks are, so no check walks the file again on the main thread
            if (p.isEmpty() || p.size > MAX_ROWS) none else Read(st, StatementImport.review(d, p, day), Balances.breaks(st), Balances.closing(st))
        }
        if (mine != generation || done) return
        val rowsRead = read.statement
        val built = read.rows
        statement = rowsRead
        breaks = read.breaks
        closing = read.closing
        parsed = rowsRead.rows
        today = day
        keys = keysOf(built)
        rows = built
        builtFrom = d
        step = if (built.isEmpty()) StatementStep.NO_ROWS else StatementStep.REVIEW
        data()?.let(::refresh)
    }

    /**
     * The review built again on [d] when it was built from other data: a receipt recorded or paired
     * since gets its row suggested. It changes only that: every other row stays as it was, its
     * status, tick, category and the keys held when the review was built, so a twin of a row paired
     * here is not read as recorded, and a category the user filed is never replaced by a payee
     * rule's. Nothing while a write runs; the screens call it when the Profile shown changes, and
     * Record and Pair before they act.
     */
    fun refresh(d: ProfileData) {
        if (done || writing || step != StatementStep.REVIEW || d === builtFrom) return
        rows = rebuilt(d)
        builtFrom = d
    }

    /** The last rebuild worked out and what from, so the screens' view and the refresh after it share one. */
    private class Rebuilt(val d: ProfileData, val rows: List<ReviewRow>, val held: Map<String, Held>, val result: List<ReviewRow>)

    @Volatile
    private var lastRebuilt: Rebuilt? = null

    /**
     * The rows as a refresh over [d] would leave them, written nowhere: the view shows them at once,
     * before the refresh lands, so no frame shows the rows as they were.
     */
    private fun rebuilt(d: ProfileData): List<ReviewRow> {
        val rs = rows
        val h = held
        if (d === builtFrom || writing || done || step != StatementStep.REVIEW) return rs
        lastRebuilt?.let { if (it.d === d && it.rows === rs && it.held === h) return it.result }
        val fresh = StatementImport.review(d, parsed, today)
        val byKey = keysOf(fresh).zip(fresh).toMap()
        val out = rs.mapIndexed { i, o -> byKey[keys[i]]?.let { n -> merged(d, o, n, h[keys[i]]) } ?: o }
        lastRebuilt = Rebuilt(d, rs, h, out)
        return out
    }

    /**
     * Row [o] after the review is built again over [d]: the fresh suggestion [n] is taken only by a
     * row to record (READY, naming no pair, not turned down, no receipt picked by hand) that the
     * fresh review suggests as a pair; that row is left unticked, as a suggestion arrives. Every
     * other row stays exactly as it was.
     */
    private fun merged(d: ProfileData, o: ReviewRow, n: ReviewRow, h: Held?): ReviewRow {
        if (paired(d, o)) return o
        val toRecord = o.status == RowStatus.READY && o.pairPaymentId == null && h?.rejected != true && h?.hand == null
        if (toRecord && n.status == RowStatus.PAIR && n.pairPaymentId != null) {
            return o.copy(status = RowStatus.PAIR, include = false, pairPaymentId = n.pairPaymentId)
        }
        return o
    }

    private fun index(key: String): Int = keys.indexOf(key)

    /** [change] applied to the row under [key]; nothing while a write runs. */
    private fun change(key: String, change: (ReviewRow) -> ReviewRow) {
        if (writing || done) return
        val i = index(key).takeIf { it >= 0 } ?: return
        rows = rows.mapIndexed { j, r -> if (j == i) change(r) else r }
    }

    private fun hold(key: String, change: (Held) -> Held) {
        if (writing || done || index(key) < 0) return
        held = held + (key to change(held[key] ?: Held()))
    }

    fun tick(key: String, on: Boolean) {
        change(key) { it.copy(include = on) }
        hold(key) { it.copy(ticked = on) }
    }

    /** The row filed under [categoryId], one part from Savings (SPEC R107; PR E files every outflow so). */
    fun file(key: String, categoryId: String) = change(key) { r -> r.copy(draft = StatementImport.draft(r.row, listOf(Part(categoryId, -r.row.amount))), intoGoalId = null) }

    /** The outflow under [key] moved into the Goal [goalId], as cash to spend later from it, in place of a category (SPEC R107, R54). */
    fun moveIntoGoal(key: String, goalId: String) = change(key) { r -> if (r.row.amount < 0) r.copy(draft = null, intoGoalId = goalId) else r }

    /**
     * Not this: the row names no pair from now on, to record alone (SPEC R118), and is ticked, as a
     * row to record arrives, so no row is left unticked without a reason (SPEC R154).
     */
    fun notThis(key: String) {
        if (writing || done) return
        change(key) { it.copy(pairPaymentId = null, include = true) }
        hold(key) { Held(rejected = true) }
    }

    /** The row under [key], left unticked, set aside with [reason] and [note] (SPEC R154). */
    fun setAside(key: String, reason: SetAsideReason, note: String?) {
        if (writing || done || index(key) < 0) return
        change(key) { it.copy(setAside = SetAside(reason, note)) }
        typedNotes = if (reason == SetAsideReason.OTHER && !note.isNullOrBlank()) typedNotes + key else typedNotes - key
    }

    /** The rows set aside here as Other with a note typed, typed work Close would lose (SPEC R16, R154). */
    private var typedNotes by mutableStateOf<Set<String>>(emptySet())

    fun fileDifference(key: String, categoryId: String) = hold(key) { it.copy(differenceCategory = categoryId) }

    /** The category given in place of one deleted since (SPEC R119, CATEGORY_MISSING). */
    fun replace(key: String, categoryId: String) = hold(key) { it.copy(replacement = categoryId) }

    /** The receipt payment the row would pair with: picked by hand, else the one suggested. */
    private fun pairOf(key: String, r: ReviewRow): String? = held[key]?.hand ?: r.pairPaymentId

    /**
     * Whether [r] is paired: the payment it names holds its keys (SPEC R119), or, money in, the
     * Savings row added by hand it names waits for its bank row no more (SPEC R152, R153).
     */
    private fun paired(d: ProfileData, r: ReviewRow): Boolean = r.pairPaymentId?.let { pid ->
        d.payments.any { it.id == pid && it.bankKeys?.let { k -> StatementImport.sameRow(k, r.keys) } == true } ||
            (r.row.amount > 0 && d.transactions.any { it.id == pid && it.addedFrom == null })
    } == true

    /** The pairing's arguments for the row under [key]: payment, difference category and the category in place of one gone. */
    private fun pairing(d: ProfileData, key: String, r: ReviewRow): Triple<String, String?, String?>? {
        val pid = pairOf(key, r) ?: return null
        val p = d.payments.firstOrNull { it.id == pid }
        val h = held[key]
        val diff = p?.let { Pairing.differencePart(it.total, -r.row.amount) } ?: 0L
        return Triple(pid, h?.differenceCategory.takeIf { diff != 0L }, h?.replacement)
    }

    /** Pair, asking first when its Goal holds less than the pair would take (SPEC R54). */
    fun askPair(key: String) {
        if (writing || done) return
        val d = data() ?: return
        refresh(d)
        val i = index(key).takeIf { it >= 0 } ?: return
        val r = rows[i]
        val (pid, diff, repl) = pairing(d, key, r) ?: return
        if (Pairing.bankPairProblem(d, pid, r, diff, rows, repl) != null) return
        if (Pairing.bankPairNotice(d, pid, r, diff, repl) == PaymentNotice.GOAL_SHORT) {
            Pairing.bankPairDraft(d, pid, r, diff, repl)?.let { goalShort(d, it, pid) }?.let { goalAsk = PairGoalAsk(key, it); return }
        }
        pair(key)
    }

    /** Take the rest from Savings: the Pair asked about goes ahead. */
    fun takeFromSavings() {
        val a = goalAsk ?: return
        goalAsk = null
        pair(a.key)
    }

    fun stay() {
        goalAsk = null
        asking = false
        exitTo = null
    }

    /** Where the import goes once closed: a place or Settings the rail was asked for, or null for back where it was opened (as the receipt review's). */
    var exitTo by mutableStateOf<Screen?>(null)
        private set

    /** R33's question on Close, while the review holds typed work (SPEC R16; mockup `statement-close-typed`). */
    var asking by mutableStateOf(false)
        private set

    /** The rows added by hand, typed work that Close would lose (SPEC R16, R152). */
    val addedByHand: Int get() = added.count { it.row.include }

    /** The rows still set aside here as Other with the note typed for them (SPEC R16, R154). */
    val notesTyped: Int get() = typedNotes.count { k ->
        rows.getOrNull(index(k))?.let { r -> val a = r.setAside; !r.include && a?.reason == SetAsideReason.OTHER && !a.note.isNullOrBlank() } == true
    }

    /** The bank account named here, when it is a new name and not one named before (SPEC R16, R151). */
    val accountTyped: String? get() = namedAccount?.takeIf { n -> data()?.importState?.accounts?.none { it.name == n } != false }

    /** The money set aside here as file incomplete, with its note (SPEC R16, R154). */
    val incompleteTyped: Money get() = addedRows.filter { !it.include && it.setAside != null }.sumOf { kotlin.math.abs(it.row.amount) }

    /** Whether the review holds typed work that Close would lose (SPEC R16). */
    private val typedWork: Boolean get() = addedByHand > 0 || notesTyped > 0 || accountTyped != null || incompleteTyped != 0L

    /** Whether the import is open with typed work in it (SPEC R16). */
    val hasChanges: Boolean get() = !done && typedWork

    /** Close and lose the changes (SPEC R16, R33). */
    fun discardAndClose() {
        if (writing) return
        end()
    }

    /**
     * Pairs the row under [key] with its receipt's payment now (SPEC R38, R40, R119), through
     * [Pairing.pairBankWithPayment] in one write; the review the engine gives back names the payment
     * on that row from then on, so Record leaves it, and not a twin, to the pair.
     */
    private fun pair(key: String) {
        if (writing || done) return
        val d = data() ?: return
        val i = index(key).takeIf { it >= 0 } ?: return
        val r = rows[i]
        val (pid, diff, repl) = pairing(d, key, r) ?: return
        if (Pairing.bankPairProblem(d, pid, r, diff, rows, repl) != null) return
        val mine = ++generation
        writing = true
        failed = false
        val job = model.pairBankRow(pid, r, rows, diff, repl, finished(mine)) { named ->
            if (mine == generation) {
                rows = named
                held = held - key
                // built again on the data after the pair, the paired row kept as named
                builtFrom = null
            }
        }
        settle(job, mine)
    }

    /** The step that ends write [mine] for the import: run inside its job, so it is over before [AppModel.awaitWrites] returns. */
    private fun finished(mine: Int): (Boolean) -> Unit = { stored -> if (mine == generation) { writing = false; failed = !stored } }

    private fun settle(job: Job, mine: Int) {
        job.invokeOnCompletion { if (mine == generation) writing = false }
    }

    // --- Pair by hand (SPEC R40) ---

    /** The days a receipt meets the row in (SPEC R37): from three days before it to its own day. */
    fun handRange(key: String): Pair<LocalDate, LocalDate>? =
        rows.getOrNull(index(key))?.row?.date?.let { it.minusDays(PAIR_DAYS_AFTER) to it }

    /**
     * The receipts the row under [key] can be paired with (SPEC R40): the receipt payments with no
     * bank keys and the receipts waiting, those meeting the row as R37 says first, then the newest
     * first.
     */
    fun handChoices(key: String, waiting: List<ReceiptFile> = this.waiting()): List<HandChoice> {
        val d = data() ?: return emptyList()
        val row = rows.getOrNull(index(key))?.row ?: return emptyList()
        val recorded = d.payments.filter { it.receiptId != null && it.bankKeys == null && it.total > 0 }.map {
            HandChoice("p:${it.id}", it.payee ?: "", it.date, it.total, false, Pairing.match(it.date, it.total, row) != null)
        }
        val waits = waiting.filter { !Receipts.recorded(d, it.receiptId) }.map {
            HandChoice("f:${it.receiptId}", it.store, it.date, it.totalPaid, true, Pairing.match(it.date, it.totalPaid, row) != null)
        }
        // payments logged by hand, at any amount (SPEC R40, R153), less those standing for a row the import keeps, as
        // suggestions leave them out, and unbounded by day as the receipts are: those dated near the row's day first, then
        // the newest; a row added at a break is near from the break's earliest day (SPEC R152)
        val logged = Pairing.loggedPayments(d).map { d.payments[it] }.map {
            val near = (it.addedFrom ?: it.date)..it.date.plusDays(PAIR_DAYS_AFTER)
            HandChoice("p:${it.id}", it.payee ?: "", it.date, it.total, false, row.date in near, logged = true,
                categoryId = it.parts.firstOrNull { p -> !p.difference }?.categoryId)
        }
        val order = compareByDescending<HandChoice> { it.inRange }.thenByDescending { it.day }
        return logged.sortedWith(order) + (recorded + waits).sortedWith(order)
    }

    /** The receipt picked on Pair by hand's page among [choices]; the first offered until one is tapped. */
    fun handPicked(key: String, choices: List<HandChoice> = handChoices(key)): String? =
        picks[key]?.takeIf { p -> choices.any { it.id == p } } ?: choices.firstOrNull()?.id

    /** Pair by hand's page opens for the row under [key]: its action is on again, no receipt picked yet. */
    fun openHand(key: String) {
        handUsed = handUsed - key
        picks = picks - key
    }

    /** Whether Pair by hand's action has acted since its page opened. */
    fun handActed(key: String): Boolean = key in handUsed

    fun pickHand(key: String, id: String) {
        if (writing || done) return
        picks = picks + (key to id)
    }

    /**
     * Pairs the row under [key] with the receipt picked (SPEC R40): a receipt payment recorded is
     * paired at once when nothing is to be filed first, else its box asks the difference (or a
     * category gone) under the row; a waiting receipt comes back, for its review to open with
     * [target], whose Record records it and pairs it. [id] is the receipt the page shows picked;
     * one no longer offered, a second activation, or one while a write runs does nothing.
     */
    fun pairByHand(key: String, id: String, waiting: List<ReceiptFile> = this.waiting()): ReceiptFile? {
        if (writing || done || key in handUsed) return null
        if (handChoices(key, waiting).none { it.id == id }) return null
        handUsed = handUsed + key
        picks = picks - key
        if (id.startsWith("f:")) return waiting.firstOrNull { it.receiptId == id.removePrefix("f:") }
        hold(key) { Held(hand = id.removePrefix("p:"), rejected = it.rejected) }
        val d = data() ?: return null
        val r = rows.getOrNull(index(key)) ?: return null
        val (pid, diff, repl) = pairing(d, key, r) ?: return null
        val diffNeeded = d.payments.firstOrNull { it.id == pid }?.let { Pairing.differencePart(it.total, -r.row.amount) != 0L } == true
        if (!diffNeeded && Pairing.bankPairProblem(d, pid, r, diff, rows, repl) == null) askPair(key)
        return null
    }

    /** What a waiting receipt's review pairs with (SPEC R40): the row under [key] as the review stands at its Record. */
    fun target(key: String): BankPairTarget {
        val r = rows[index(key)].row
        return BankPairTarget(
            r.description, r.date, -r.amount,
            row = { rows.getOrNull(index(key))?.let { it to rows }?.takeIf { !done } },
            paired = { named -> if (!done) { rows = named; held = held - key; builtFrom = null } },
        )
    }

    // --- Record and Close ---

    /** The rows as Record takes them: a pair that can no longer be recorded falls back to the row alone; a receipt picked by hand keeps its row out until it pairs. */
    private fun effective(looks: List<RowView>, rs: List<ReviewRow> = rows): List<ReviewRow> = rs.mapIndexed { i, r ->
        val v = looks[i]
        when {
            v.look == RowLook.PAIRED -> r
            v.gone -> r.copy(pairPaymentId = null, include = v.ticked == true)
            // left out until it pairs, naming the receipt picked, so it records nothing and needs no reason (SPEC R154)
            held[keys[i]]?.hand != null -> r.copy(include = false, pairPaymentId = r.pairPaymentId ?: held[keys[i]]?.hand)
            else -> r
        }
    }

    /** Records the ticked rows (SPEC R107) in one write through [StatementImport.confirm]; the import then ends. */
    fun confirm() {
        if (writing || done) return
        val d = data() ?: return
        // Record acts on the review as the Profile shown has it: a receipt recorded meanwhile is
        // suggested, not recorded twice
        refresh(d)
        val v = view(d) ?: return
        if (!v.canRecord) return
        val eff = effective(v.rows) + addedRows
        val mine = ++generation
        writing = true
        failed = false
        settle(model.recordStatement(eff, finished(mine), breaks, statement, accountOf(d)) { if (mine == generation) end() }, mine)
    }

    /**
     * Close (SPEC R16): nothing is recorded before Record; with typed work, a row added by hand, a
     * note, a new bank account's name or the money set aside as file incomplete, R33's question is
     * asked first, else nothing; BUSY while a write runs.
     * [to] is where the user was going, a place or Settings from the rail, kept in [exitTo] so
     * Close and lose the changes goes there; null for back where the import was opened.
     */
    fun close(to: Screen? = null): CloseOutcome {
        if (writing) return CloseOutcome.BUSY
        exitTo = to
        if (typedWork) {
            asking = true
            return CloseOutcome.ASK
        }
        end()
        return CloseOutcome.CLOSED
    }

    /** The import ended: a read or write still under way lands in the store, but nothing of it applies here. */
    fun end() {
        generation++
        writing = false
        goalAsk = null
        asking = false
        done = true
    }

    /** The view over the Profile shown, the review built again on it first when it changed. */
    fun view(): StatementView? = data()?.let { d -> refresh(d); view(d) }

    /** The view last worked out and what it was worked out from. */
    private class Memo(val d: ProfileData, val rows: List<ReviewRow>, val held: Map<String, Held>, val writing: Boolean, val checks: Any, val view: StatementView)

    @Volatile
    private var memo: Memo? = null

    /**
     * What the screens show of the import over [d], or null before the review is read or once it
     * ended; worked out once per Profile, rows, held state and write, since each check walks the
     * whole review.
     */
    fun view(d: ProfileData): StatementView? {
        if (done || step != StatementStep.REVIEW) return null
        // the rows as a refresh over [d] leaves them, before it lands
        val rs = rebuilt(d)
        val h = held
        val w = writing
        val c = listOf(added, namedAccount, noteDismissed, changing, failed)
        memo?.let { m -> if (m.d === d && m.rows === rs && m.held === h && m.writing == w && m.checks == c) return m.view }
        return work(d, rs).also { memo = Memo(d, rs, h, w, c, it) }
    }

    private fun work(d: ProfileData, rows: List<ReviewRow>): StatementView {
        val names = d.categories.associate { it.id to it.name }
        val looks = rows.mapIndexed { i, r -> look(d, keys[i], r, rows) }
        // the rows added by hand where the file breaks, and the differences set aside there, record with the file's (SPEC R152, R154)
        val eff = effective(looks, rows) + addedRows
        val sum = StatementImport.confirmSummary(d, eff)
        val live = names.keys
        val checks = checks(d, rows, eff)
        // the ticked outflows to record with no category that exists: the note that keeps Record off counts them (SPEC R16, R107)
        val need = eff.indices.count { i ->
            val r = eff[i]
            looks.getOrNull(i)?.look != RowLook.PAIRED && r.include && r.pairPaymentId == null && r.row.amount < 0 && r.payoffAccountId == null &&
                r.intoGoalId == null && (r.draft?.parts?.any { it.categoryId !in live } ?: true)
        }
        // a review that only sets rows aside, or only gives a row set aside before a new reason, still keeps them (SPEC R154)
        val can = (sum.count > 0 || sum.moneySetAside > 0 || StatementImport.reasonsChanged(d, eff)) && need == 0 && !writing &&
            StatementImport.canConfirm(d, eff, breaks)
        return StatementView(
            name, rows.minOf { it.row.date }, rows.maxOf { it.row.date }, looks, sum.count, sum.moneyOut, sum.moneyIn,
            looks.count { it.box != null }, looks.count { it.look == RowLook.PAIRED },
            looks.count { it.look == RowLook.RECORDED_ALREADY && !it.ticked }, need, can, writing, names,
            moneySetAside = sum.moneySetAside, leftUnticked = StatementImport.rowsNeedingReason(eff),
            setAside = looks.count { it.look == RowLook.SET_ASIDE }, setAsideBefore = looks.count { it.look == RowLook.SET_ASIDE_BEFORE },
            checks = checks,
            movedIntoGoals = sum.movedIntoGoals,
            goals = d.goals.associate { it.id to it.name },
            failed = failed,
        )
    }

    /** The checks of the statement's balances over the review [rows] and what Record records, [eff] (SPEC R150, R151, R152). */
    private fun checks(d: ProfileData, rows: List<ReviewRow>, eff: List<ReviewRow>): Checks {
        // a break's row found in the review by its place in the file, so two equal rows are two rows
        val reviewIndex = IntArray(parsed.size).also { at -> StatementImport.reviewOrder(parsed).forEachIndexed { j, i -> at[i] = j } }
        val taken = HashSet<String>()
        val views = breaks.map { br ->
            val rowKey = keys.getOrNull(reviewIndex.getOrElse(br.index) { -1 }) ?: ""
            // the row's own break takes the row's key; the closing line's on the same row one of its own
            val key = if (taken.add(rowKey)) rowKey else "break:${br.index}:closing"
            val mine = added.filter { it.row.addedAt == br.id }
            // the newest day on top, and of one day the newest added (mockup `statement-covered`)
            val shown = mine.filter { it.row.include }.reversed().sortedByDescending { it.row.row.date }
            val aside = mine.firstOrNull { !it.row.include }?.row
            BreakView(key, rowKey, br.id, br.row, br.fileBalance, br.rowsBalance, br.missing, !Balances.accounted(listOf(br), eff),
                shown.map { addedView(it) }, aside?.setAside?.note, br.from,
                left = Balances.left(br, eff), addedSum = shown.sumOf { it.row.row.amount }, asideAmount = aside?.row?.amount ?: 0)
        }
        // signed sums of breaks leaning apart would cancel out (−4.00 and +4.00 read +0.00): then no figure at all
        val partly = views.filter { it.open && it.added.isNotEmpty() }
        val oneWay = partly.all { it.left < 0 } || partly.all { it.left > 0 }
        val account = accountOf(d)
        return Checks(
            noBalance = !Balances.gives(statement),
            breaks = views,
            difference = views.filter { it.open }.sumOf { kotlin.math.abs(it.missing) },
            added = added.count { it.row.include },
            askAccount = changing || (Balances.asks(d, statement) && namedAccount == null),
            accounts = d.importState.accounts,
            account = account,
            sinceLast = if (noteDismissed) null else Balances.sinceLast(d, statement, account, closing),
            asideMoney = incompleteTyped,
            leftToAdd = partly.takeIf { it.isNotEmpty() && oneWay }?.sumOf { it.left },
        )
    }

    /** A row added by hand as shown (SPEC R152), under its own key: ticked, filed, marked as added by hand. */
    private fun addedView(h: Hand) = RowView(
        h.key, h.row.row, RowLook.ADDED, null, true, false,
        h.row.draft?.parts?.singleOrNull()?.categoryId, field = false, pairByHand = false, box = null, gone = false,
    )

    private fun look(d: ProfileData, key: String, r: ReviewRow, rows: List<ReviewRow>): RowView {
        val out = r.row.amount < 0
        val category = r.draft?.parts?.singleOrNull()?.categoryId
        fun plain(look: RowLook, gone: Boolean = false, inc: Boolean = r.include): RowView {
            // a row to record or of money in left unticked is set aside, and asks its reason in place of a category (SPEC R154)
            val aside = !inc && r.status in ASIDEABLE
            val shown = when {
                !aside -> look
                r.status == RowStatus.SET_ASIDE -> RowLook.SET_ASIDE_BEFORE
                r.setAside?.complete == true -> RowLook.SET_ASIDE
                else -> RowLook.LEFT_UNTICKED
            }
            return RowView(
                key, r.row, shown, inc, inc, r.status == RowStatus.DUPLICATE, category,
                field = out && !aside && (look == RowLook.TO_RECORD || inc), pairByHand = shown == RowLook.TO_RECORD, box = null, gone = gone,
                reasonField = aside, reason = r.setAside, intoGoalId = r.intoGoalId,
            )
        }
        if (r.status == RowStatus.DUPLICATE) return plain(RowLook.RECORDED_ALREADY)
        if (!out) return moneyIn(d, key, r, rows, ::plain)
        if (paired(d, r)) return RowView(key, r.row, RowLook.PAIRED, null, false, false, null, false, false, null, false)
        val (pid, diff, repl) = pairing(d, key, r) ?: return plain(if (r.status == RowStatus.RECURRING) RowLook.RECURRING else RowLook.TO_RECORD)
        val problem = Pairing.bankPairProblem(d, pid, r, diff, rows, repl)
        val p = d.payments.firstOrNull { it.id == pid }
        // a pair gone is a row to record, ticked as one arrives unless unticked by hand (SPEC R154)
        if (p == null || problem !in OPEN) return plain(RowLook.TO_RECORD, gone = true, inc = held[key]?.ticked ?: true)
        val live = d.categories.mapTo(HashSet()) { it.id }
        val own = p.parts.filter { !it.difference }
        val missing = own.filter { it.categoryId !in live }
        val difference = Pairing.differencePart(p.total, -r.row.amount)
        val box = PairBox(
            pid, p.payee ?: "", p.date, p.total, own.map { it.categoryId }.distinct(), difference, diff,
            missing.mapNotNull { it.categoryId }.distinct(), missing.sumOf { it.amount }, repl,
            canPair = problem == null && !writing, hand = held[key]?.hand != null, logged = p.receiptId == null,
        )
        return RowView(key, r.row, if (difference != 0L) RowLook.PAIR_DIFFERENCE else RowLook.PAIR_SUGGESTED, null, false, false, null, false, false, box, false)
    }

    /**
     * A row of money in (SPEC R107): money in to record, or, named as the bank row of money in
     * added by hand at a break (SPEC R152, R153), paired, or under the box of a payment logged by
     * you, with Not this and Pair; one whose Savings row is gone is money in to record, ticked.
     */
    private fun moneyIn(d: ProfileData, key: String, r: ReviewRow, rows: List<ReviewRow>, plain: (RowLook, Boolean, Boolean) -> RowView): RowView {
        val pid = r.pairPaymentId ?: return plain(RowLook.MONEY_IN, false, r.include)
        if (paired(d, r)) return RowView(key, r.row, RowLook.PAIRED, null, false, false, null, false, false, null, false)
        val t = Pairing.addedIn(d, pid)
        val problem = t?.let { Pairing.bankPairProblem(d, pid, r, null, rows) }
        if (t == null || problem != null) return plain(RowLook.MONEY_IN, true, held[key]?.ticked ?: true)
        val box = PairBox(pid, t.payee ?: "", t.date, -t.amount, emptyList(), 0L, null, emptyList(), 0L, null,
            canPair = !writing, hand = false, logged = true)
        return RowView(key, r.row, RowLook.PAIR_SUGGESTED, null, false, false, null, false, false, box, false)
    }

    companion object {
        /** The most rows a statement may give; more are refused as too large. */
        const val MAX_ROWS = 2_000

        private val OFX = Regex("<OFX>", RegexOption.IGNORE_CASE)

        /** The statuses whose row, left unticked, is set aside (SPEC R154): a pair only once turned down or gone. */
        private val ASIDEABLE = setOf(RowStatus.READY, RowStatus.INCOMING, RowStatus.PAIR, RowStatus.SET_ASIDE)

        /** The pairing problems a box shows and waits on: none, a category gone to give, a difference to file (SPEC R39, R119). */
        private val OPEN = setOf(null, PairProblem.CATEGORY_MISSING, PairProblem.DIFFERENCE_UNFILED)

        /** Each row's own key: its FITID, else its synthetic key, a twin's numbered after the first (SPEC R26). */
        private fun keysOf(rows: List<ReviewRow>): List<String> {
            val seen = HashMap<String, Int>()
            return rows.map { r ->
                val base = r.keys.fitid?.let { "fit:$it" } ?: r.keys.synKey
                val n = (seen[base] ?: 0) + 1
                seen[base] = n
                if (n == 1) base else "$base#$n"
            }
        }
    }
}
