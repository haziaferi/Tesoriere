package com.hazia.tesoriere.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.Clock
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.pairing.PairProblem
import com.hazia.tesoriere.pairing.Pairing
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptProblem
import com.hazia.tesoriere.receipts.ReceiptReview
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.receipts.ReviewNote
import com.hazia.tesoriere.statements.ReviewRow
import kotlinx.datetime.LocalDate
import kotlin.concurrent.Volatile

/**
 * What Close or Later did: left the receipt, asked first because the review holds changes (SPEC
 * R33), or nothing, [BUSY], because a Record or Pair write runs.
 */
enum class CloseOutcome { CLOSED, ASK, BUSY }

/** R33's question on the screen: the one Close asks, or the one Later asks (mockups `receipt-close`, `receipt-later`). */
enum class Asking { CLOSE, LATER }

/** A Goal short of what Record or Pair would take, asked first as Save asks (SPEC R54, mockup `receipt-goal-short`); [paymentId] set for a pair. */
data class GoalAsk(val short: GoalShort, val paymentId: String?, val differenceCategoryId: String?)

/**
 * A group of the review's lines, under one Tesoriere category (SPEC R16 Receipt review): the line
 * indices in the order of the receipt, their subtotal, and R114's notes under it. [categoryId] is a
 * category that no longer exists when [name] is null.
 */
data class LineGroup(val categoryId: String, val name: String?, val lines: List<Int>, val total: Money, val notes: List<GroupNote>)

/** R114's notes under a group (mockup `receipt-notes`); [chatelaineId] is the category Change answers again. */
sealed interface GroupNote {
    val chatelaineId: String

    data class NamesDiffer(override val chatelaineId: String, val chatelaine: String, val category: String) : GroupNote
    data class Rename(override val chatelaineId: String, val chatelaine: String, val category: String) : GroupNote
    data class Added(override val chatelaineId: String, val name: String) : GroupNote
}

/**
 * A Chatelaine category with no link (SPEC R32, R114): its name, its lines still in no category and
 * their total; [allMoved] once each of its lines was moved by hand, so nothing is linked.
 */
data class UnlinkedAsk(val chatelaineId: String, val name: String, val lines: List<Int>, val total: Money, val allMoved: Boolean, val lineCount: Int)

/** One row of the PC's Records as: a category's name and amount, or [noCategory] the Chatelaine name of lines in none. */
data class RecordRow(val name: String?, val noCategory: Boolean, val amount: Money)

/** What closing would lose, for R33's dialog: lines moved, the source picked, the links made and the categories added. */
data class ReviewChanges(val linesMoved: Int, val source: PaymentSource?, val links: List<Pair<String, String>>, val added: List<String>)

/**
 * A payment recorded from a bank row first that meets the receipt (SPEC R114, R118), offered with
 * Pair and Not this: the bank row's text, day and amount, the categories it was filed under, the
 * difference to file (SPEC R39) and the category picked for it, and whether Pair is on.
 */
data class PairOffer(
    val paymentId: String,
    val bankText: String,
    val day: LocalDate,
    val amount: Money,
    val categories: List<String?>,
    val difference: Money,
    val differenceCategoryId: String?,
    val canPair: Boolean,
    val goalShort: GoalShort?,
)

/**
 * The bank row a waiting receipt's review pairs with, opened from the statement's Pair by hand
 * (SPEC R40; mockup `pair-waiting-review`): its text, day and amount (money out, positive); [row]
 * gives the row and its import review as they stand at Record, null once the import ended; [paired]
 * is told the review the engine gives back, naming the receipt's payment on that row.
 */
class BankPairTarget(
    val text: String,
    val day: LocalDate,
    val amount: Money,
    val row: () -> Pair<ReviewRow, List<ReviewRow>>?,
    val paired: (List<ReviewRow>) -> Unit,
)

/**
 * The bank row a review opened from Pair by hand records its receipt with (SPEC R40): its text, day
 * and amount, the difference to file (SPEC R39) and its category, and [gone] when the pair can no
 * longer be recorded (SPEC R119: the import let go, the row recorded since), Record then off.
 */
data class BankPairView(val text: String, val day: LocalDate, val amount: Money, val difference: Money, val differenceCategoryId: String?, val gone: Boolean = false)

/** Everything the review shows of the receipt open (SPEC R16 Receipt review), worked out from the review and the Profile. */
data class ReviewView(
    val position: Int,
    val count: Int,
    val review: ReceiptReview,
    /** Category names by id, the categories added in this review among them. */
    val names: Map<String, String>,
    val groups: List<LineGroup>,
    /** Notes whose group holds no line, shown after the groups. */
    val looseNotes: List<GroupNote>,
    val asks: List<UnlinkedAsk>,
    val records: List<RecordRow>,
    val problem: ReceiptProblem?,
    /** The unlinked categories with a line in no category, named in the note that keeps Record off (SPEC R32). */
    val blocking: List<String>,
    val unlinked: Set<String>,
    val pair: PairOffer?,
    val changes: ReviewChanges,
    val goalShort: GoalShort?,
    /** A Record or Pair write runs: every control of the review is off. */
    val writing: Boolean,
    /** The Chatelaine categories of this receipt whose note shows its two answers again (SPEC R114 Change). */
    val changing: Set<String> = emptySet(),
    /** Opened from Pair by hand: the bank row its Record pairs it with (SPEC R40). */
    val bankPair: BankPairView? = null,
    /** The last Record or Pair was not stored (SPEC R141). */
    val failed: Boolean = false,
) {
    val file: ReceiptFile get() = review.file
    val canRecord: Boolean get() = problem == null && !writing &&
        (bankPair == null || !bankPair.gone && (bankPair.difference == 0L || bankPair.differenceCategoryId != null))
}

/**
 * The receipt review (SPEC R16, R31-R35, R113-R115, R118, R119): the receipts waiting when it was
 * opened, [queue], one at a time. A review is a value until Record (SPEC R31, R33): the answers,
 * moves and source live here, and only [confirm] or [pair] write, through [AppModel] and the
 * repository's updateWithApp. Before each step the receipt open is checked against the Profile as
 * stored: one recorded meanwhile is skipped quietly, so the next receipt follows a Record. The app's
 * model holds this beside the way back, so an Activity recreated finds the review as it was.
 * [data] reads the app's state and the Profile as shown.
 */
class ReceiptReviewModel(
    val queue: List<ReceiptFile>,
    private val model: AppModel,
    /** Opened from the statement's Pair by hand: Record records the receipt and pairs it with this bank row in one write (SPEC R40). */
    val pairWith: BankPairTarget? = null,
    private val data: () -> Pair<AppState?, ProfileData?> = { model.state.value.let { it.app to it.profile } },
) {
    /** Where the queue is read from: the receipt shown is the first from here not recorded. */
    private var index by mutableStateOf(0)

    /**
     * What the user did on one receipt, kept by its id so none of it carries to another: the review
     * as edited, the bank rows turned down, the difference's category and the Chatelaine categories
     * being answered again.
     */
    private data class Held(
        val receiptId: String,
        val review: ReceiptReview? = null,
        val rejected: Set<String> = emptySet(),
        val differenceCategory: String? = null,
        val changing: Set<String> = emptySet(),
    )

    private var held by mutableStateOf<Held?>(null)

    /** The Chatelaine categories of the receipt shown whose answer is being given again: their note shows the two answers (SPEC R114 Change). */
    val changing: Set<String> get() = data().second?.let { resolve(it)?.third?.changing }.orEmpty()

    /** A write of Record or Pair runs: Record, Pair, Close, Later and every change are off meanwhile. */
    var writing by mutableStateOf(false)
        private set

    /** The last Record or Pair was not stored: the review says so until the next, or until the receipt is left. */
    var failed by mutableStateOf(false)
        private set

    /** R33's question shown, or null. */
    var asking by mutableStateOf<Asking?>(null)
        private set

    /** The Goal-short question shown, or null (SPEC R54). */
    var goalAsk by mutableStateOf<GoalAsk?>(null)
        private set

    /** Closed: the screens leave the review for [exitTo], or back where it was opened when null. */
    var done by mutableStateOf(false)
        private set
    var exitTo by mutableStateOf<Screen?>(null)
        private set

    /**
     * Counts the receipts left: a write's end applies only while the count is the one it started
     * under. Read on the thread the write ends on, so volatile.
     */
    @Volatile
    private var generation = 0

    /** The receipt open, the first of the queue from [index] not recorded, or null once none is left (or the review closed). */
    fun current(): ReceiptReview? = data().second?.let { resolve(it)?.second }

    /**
     * Receipt [i] (from 0) of the queue, the first from [index] not recorded, as the user left it if
     * this is the receipt [held] is for, else as it opens, with nothing held; null past the last.
     */
    private fun resolve(d: ProfileData): Triple<Int, ReceiptReview, Held>? {
        if (done) return null
        var i = index
        while (i < queue.size && Receipts.recorded(d, queue[i].receiptId)) i++
        if (i >= queue.size) return null
        val id = queue[i].receiptId
        val h = held?.takeIf { it.receiptId == id } ?: Held(id)
        return Triple(i, h.review ?: Receipts.open(d, queue[i]), h)
    }

    /**
     * [change] applied to what is held for the receipt shown, [index] brought to it; nothing while a
     * write runs.
     */
    private fun hold(change: (Held, ReceiptReview, ProfileData) -> Held) {
        if (writing) return
        val d = data().second ?: return
        val (i, r, h) = resolve(d) ?: return
        index = i
        held = change(h, r, d)
    }

    /** Line [i] moved to [categoryId] for this receipt only (SPEC R31, R114). */
    fun moveLine(i: Int, categoryId: String) = hold { h, r, _ -> h.copy(review = Receipts.moveLine(r, i, categoryId)) }

    /** Chatelaine category [chatelaineId] linked to [categoryId] (SPEC R32, R114). */
    fun link(chatelaineId: String, categoryId: String) =
        hold { h, r, _ -> h.copy(review = Receipts.link(r, chatelaineId, categoryId), changing = h.changing - chatelaineId) }

    /** Chatelaine category [chatelaineId] added as a new category, with its Chatelaine name and 0.00 planned (SPEC R114). */
    fun addAsNew(chatelaineId: String) =
        hold { h, r, d -> h.copy(review = Receipts.addAsNew(r, chatelaineId, model.newId(), d.profileId), changing = h.changing - chatelaineId) }

    /** Change under a note: the two answers shown again for [chatelaineId] (SPEC R114). */
    fun change(chatelaineId: String) = hold { h, _, _ -> h.copy(changing = h.changing + chatelaineId) }

    fun setSource(s: PaymentSource) = hold { h, r, _ -> h.copy(review = Receipts.setSource(r, s)) }

    /**
     * The receipt left waiting, and the next shown (SPEC R16): asks first when the review holds
     * changes (SPEC R33); does nothing while a write runs, which may be recording it.
     */
    fun later(): CloseOutcome {
        if (writing) return CloseOutcome.BUSY
        val r = current() ?: return CloseOutcome.CLOSED
        if (Receipts.hasChanges(r)) {
            asking = Asking.LATER
            return CloseOutcome.ASK
        }
        next()
        return CloseOutcome.CLOSED
    }

    /** Later, and lose the changes. */
    fun laterAndDiscard() {
        if (writing) return
        asking = null
        exitTo = null
        next()
    }

    /**
     * The review closed (SPEC R33): nothing is written, and the receipt stays waiting; asks first
     * when the review holds changes. [to] is where the user was going, a place or Settings from the
     * rail, or null for back where the review was opened. While a write runs it does nothing.
     */
    fun close(to: Screen? = null): CloseOutcome {
        if (writing) return CloseOutcome.BUSY
        // closed already and not yet left: the place picked on the rail stays where it goes
        if (done) return CloseOutcome.CLOSED
        val r = current()
        exitTo = to
        if (r != null && Receipts.hasChanges(r)) {
            asking = Asking.CLOSE
            return CloseOutcome.ASK
        }
        end()
        return CloseOutcome.CLOSED
    }

    /** Whether the review holds changes Close would lose (SPEC R33). */
    val hasChanges: Boolean get() = !done && current()?.let(Receipts::hasChanges) == true

    /** Close, and lose the changes. */
    fun discardAndClose() {
        if (writing) return
        asking = null
        end()
    }

    /** Stay in the review: the question goes, the changes stay, and so does the review. */
    fun stay() {
        asking = null
        goalAsk = null
        exitTo = null
    }

    /** The review ended: whatever write is still under way lands in the store, but nothing of it applies here. */
    fun end() {
        generation++
        writing = false
        failed = false
        done = true
    }

    private fun next() {
        val d = data().second
        val i = d?.let { resolve(it)?.first } ?: index
        generation++
        writing = false
        failed = false
        index = i + 1
        held = null
    }

    /** Record (SPEC R115), asking first when its Goal holds less than the total, or in pair mode than the bank amount (SPEC R54). */
    fun record() {
        val v = view() ?: return
        if (!v.canRecord) return
        if (v.goalShort != null) goalAsk = GoalAsk(v.goalShort, null, null) else confirm()
    }

    /** Pair with [paymentId] (SPEC R119), asking first when its Goal holds less than the total (SPEC R54). */
    fun askPair(paymentId: String) {
        val offer = view()?.pair?.takeIf { it.paymentId == paymentId && it.canPair } ?: return
        val diff = offer.differenceCategoryId.takeIf { offer.difference != 0L }
        if (offer.goalShort != null) goalAsk = GoalAsk(offer.goalShort, paymentId, diff) else pair(paymentId, diff)
    }

    /** Take the rest from Savings: the Record or Pair asked about goes ahead. */
    fun takeFromSavings() {
        val a = goalAsk ?: return
        goalAsk = null
        if (a.paymentId == null) confirm() else pair(a.paymentId, a.differenceCategoryId)
    }

    /**
     * Records the receipt open as one payment (SPEC R115) through the repository's updateWithApp with
     * [Receipts.confirm]; nothing while Record is off or a write runs. Once it is stored the receipt
     * counts as recorded and the next one follows.
     */
    fun confirm() {
        val (app, d) = data()
        if (app == null || d == null || writing) return
        val (i, r) = resolve(d) ?: return
        if (Receipts.problem(app, d, r) != null) return
        val t = pairWith
        if (t != null) {
            // Record records the receipt and pairs it with the bank row, in one write (SPEC R40, R115, R119)
            val (row, rows) = t.row() ?: return
            val h = held?.takeIf { it.receiptId == r.file.receiptId }
            val diff = Pairing.differencePart(r.file.totalPaid, t.amount)
            val cat = h?.differenceCategory.takeIf { diff != 0L }
            if (diff != 0L && cat == null) return
            if (pairCheck(app, d, r, t, cat).first) return
            index = i
            write { done -> model.confirmReceiptAndPairBank(r, row, rows, cat, done, t.paired) }
            return
        }
        index = i
        write { done -> model.confirmReceipt(r, done) }
    }

    /**
     * Pairs the receipt open with payment [paymentId], recorded from a bank row (SPEC R38, R119),
     * through the repository's updateWithApp with [Pairing.pairReceiptWithPayment]; nothing while
     * [Pairing.receiptPairProblem] finds a problem or a write runs.
     */
    fun pair(paymentId: String, differenceCategoryId: String?) {
        val (app, d) = data()
        if (app == null || d == null || writing) return
        val (i, r) = resolve(d) ?: return
        if (Pairing.receiptPairProblem(app, d, paymentId, r, differenceCategoryId) != null) return
        index = i
        write { done -> model.pairReceipt(paymentId, r, differenceCategoryId, done) }
    }

    /**
     * A write [start]ed with the step that ends it: the write is off for the review inside its job,
     * before [AppModel.awaitWrites] returns, and on its completion should it never start.
     */
    private fun write(start: ((Boolean) -> Unit) -> kotlinx.coroutines.Job) {
        val mine = ++generation
        writing = true
        failed = false
        start { stored -> if (mine == generation) { writing = false; failed = !stored } }
            .invokeOnCompletion { if (mine == generation) writing = false }
    }

    /** Not this: the bank row's payment is not offered again for this receipt (SPEC R118). */
    fun notThis(paymentId: String) = hold { h, _, _ -> h.copy(rejected = h.rejected + paymentId, differenceCategory = null) }

    /** The category the pair's difference is filed under (SPEC R39), for the receipt shown only. */
    fun fileDifference(categoryId: String) = hold { h, _, _ -> h.copy(differenceCategory = categoryId) }

    fun view(): ReviewView? = data().let { (app, d) -> view(app, d) }

    /** What the screen shows of the receipt open in [d], or null when none is left. */
    fun view(app: AppState?, d: ProfileData?): ReviewView? {
        if (app == null || d == null) return null
        val (i, r, h) = resolve(d) ?: return null
        val added = r.addedCategories.filter { a -> d.categories.none { it.id == a.id } }
        val base = d.copy(categories = d.categories + added)
        val names = base.categories.associate { it.id to it.name }
        val lines = r.file.lines
        // each Chatelaine category by the name on its first line, as the engine reads it
        val chatelaineNames = lines.distinctBy { it.categoryId }.associate { it.categoryId to it.categoryName.trim() }
        fun chatelaineName(id: String) = chatelaineNames[id] ?: id
        val notes = Receipts.notes(d, r)
        val unlinked = notes.filterIsInstance<ReviewNote.Unlinked>().map { it.chatelaineId }

        val grouped = LinkedHashMap<String, MutableList<Int>>()
        val loose = LinkedHashMap<String, MutableList<Int>>()
        lines.forEachIndexed { n, l ->
            val c = r.lineCategories[n]
            if (c != null) grouped.getOrPut(c) { mutableListOf() }.add(n) else loose.getOrPut(l.categoryId) { mutableListOf() }.add(n)
        }

        // R114's notes, each under the group its unmoved lines are in
        val placed = LinkedHashMap<String, MutableList<GroupNote>>()
        val unplaced = mutableListOf<GroupNote>()
        fun place(target: String?, note: GroupNote) {
            if (target != null && target in grouped) placed.getOrPut(target) { mutableListOf() }.add(note) else unplaced.add(note)
        }
        val addedIds = r.addedCategories.map { it.id }.toSet()
        for (n in notes) when (n) {
            is ReviewNote.NamesDiffer -> {
                // with each of its lines moved by hand, no group is the linked one's: the note has nothing to stand under
                val home = lines.indices.firstOrNull { lines[it].categoryId == n.chatelaineId && it !in r.moved }?.let { r.lineCategories[it] }
                if (home != null) place(home, GroupNote.NamesDiffer(n.chatelaineId, chatelaineName(n.chatelaineId), names[home] ?: ""))
            }
            is ReviewNote.RenameInChatelaine -> place(n.tesoriereCategoryId,
                GroupNote.Rename(n.chatelaineId, chatelaineName(n.chatelaineId), names[n.tesoriereCategoryId] ?: ""))
            else -> Unit
        }
        for ((cid, target) in r.newLinks) if (target in addedIds) place(target, GroupNote.Added(cid, names[target] ?: chatelaineName(cid)))

        val groups = grouped.map { (c, ls) -> LineGroup(c, names[c], ls, ls.sumOf { lines[it].pricePaid }, placed[c].orEmpty()) }
        val asks = unlinked.map { cid ->
            val ls = loose[cid].orEmpty()
            UnlinkedAsk(cid, chatelaineName(cid), ls, ls.sumOf { lines[it].pricePaid }, ls.isEmpty(), lines.count { it.categoryId == cid })
        }
        val records = groups.map { RecordRow(it.name, false, it.total) }.filter { it.amount != 0L } +
            asks.filter { !it.allMoved && it.total != 0L }.map { RecordRow(it.name, true, it.total) }
        val problem = Receipts.problem(app, d, r)
        val blocking = if (problem == ReceiptProblem.UNLINKED) asks.filter { !it.allMoved }.map { it.name } else emptyList()

        val links = r.newLinks.filter { it.value !in addedIds }.map { (cid, t) -> chatelaineName(cid) to (names[t] ?: "") }
        val changes = ReviewChanges(r.moved.size, r.source.takeIf { it != r.openedSource }, links, r.addedCategories.map { it.name })

        val t = pairWith
        var pairShort: GoalShort? = null
        val bankPair = t?.let {
            val diff = Pairing.differencePart(r.file.totalPaid, it.amount)
            val cat = h.differenceCategory.takeIf { diff != 0L }
            val (gone, short) = pairCheck(app, d, r, it, cat)
            pairShort = short
            BankPairView(it.text, it.day, it.amount, diff, cat, gone)
        }
        // in pair mode the Goal is asked about the payment as the pair records it, the bank amount
        val short = if (t != null) pairShort else if (Receipts.notice(d, r) == PaymentNotice.GOAL_SHORT)
            goalShort(base, PaymentDraft(r.file.date, r.file.totalPaid, r.source, r.file.store, Receipts.parts(r)), null) else null
        // opened to pair with a bank row, the review offers no other (SPEC R40)
        return ReviewView(i + 1, queue.size, r, names, groups, unplaced, asks, records, problem, blocking, unlinked.toSet(),
            if (t == null) pairOffer(app, d, base, r, h) else null, changes, short, writing, h.changing, bankPair, failed)
    }

    /**
     * The pair a review from Pair by hand would record, checked on a copy (SPEC R40, R119): whether it
     * can no longer be recorded (the import let go, or the pair refused for anything but a
     * difference still to file), and the Goal-short question of the payment as paired (SPEC R54).
     * The copy, its id and its clock are dropped.
     */
    private fun pairCheck(app: AppState, d: ProfileData, r: ReceiptReview, t: BankPairTarget, cat: String?): Pair<Boolean, GoalShort?> {
        val (row, rows) = t.row() ?: return true to null
        val recorded = Receipts.confirm(app, d, r, CHECK_CLOCK, CHECK_ID)
        // the receipt's own problem keeps Record off and says why: nothing about the pair to add
        if (recorded === d) return false to null
        val problem = Pairing.bankPairProblem(recorded, CHECK_ID, row, cat, rows)
        if (problem != null && problem != PairProblem.DIFFERENCE_UNFILED) return true to null
        val short = if (problem == null && Pairing.bankPairNotice(recorded, CHECK_ID, row, cat) == PaymentNotice.GOAL_SHORT)
            Pairing.bankPairDraft(recorded, CHECK_ID, row, cat)?.let { goalShort(recorded, it, CHECK_ID) } else null
        return false to short
    }

    /** The first payment from a bank row meeting the receipt, not turned down for it (SPEC R118), as the box offers it. */
    private fun pairOffer(app: AppState, d: ProfileData, base: ProfileData, r: ReceiptReview, h: Held): PairOffer? {
        val pid = Pairing.paymentCandidates(d, r.file).map { it.first }.firstOrNull { it !in h.rejected } ?: return null
        val p = d.payments.first { it.id == pid }
        val diff = Pairing.differencePart(r.file.totalPaid, p.total)
        val cat = h.differenceCategory.takeIf { diff != 0L }
        val ok = Pairing.receiptPairProblem(app, d, pid, r, cat) == null
        val short = if (ok && Pairing.receiptPairNotice(d, pid, r, cat) == PaymentNotice.GOAL_SHORT)
            Pairing.receiptPairDraft(d, pid, r, cat)?.let { goalShort(base, it, pid) } else null
        return PairOffer(pid, p.payee ?: "", p.date, p.total, p.parts.filter { !it.difference }.map { it.categoryId }.distinct(),
            diff, cat, ok && !writing, short)
    }
}

/** The id and clock a pair is checked with on a copy: what they write is dropped, so neither reaches the data. */
private const val CHECK_ID = "check-pair"

@OptIn(kotlin.time.ExperimentalTime::class)
private object CHECK_CLOCK : Clock {
    override fun today(): LocalDate = LocalDate(1970, 1, 1)
    override fun now() = kotlin.time.Instant.fromEpochMilliseconds(0)
}
