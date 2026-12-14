@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.hazia.tesoriere.pairing

import com.hazia.tesoriere.engine.Clock
import com.hazia.tesoriere.engine.Trash
import com.hazia.tesoriere.engine.daysTo
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.TrashItem
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptProblem
import com.hazia.tesoriere.receipts.ReceiptReview
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.statements.BankRow
import com.hazia.tesoriere.statements.ReviewRow
import com.hazia.tesoriere.statements.StatementImport
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/*
 * Tesoriere's own: Sci-Fin at 2892110 had no receipts and no pairs. A receipt and a bank row of
 * one purchase become one payment (SPEC R36-R40, R118-R120): whichever arrived first was recorded
 * as a payment, and pairing edits that payment, through Payments.edit, into the pair. Nothing is
 * paired without a call to [Pairing.pairBankWithPayment] or [Pairing.pairReceiptWithPayment]
 * (SPEC R37); a suggestion only names a payment. [Pairing.unpair] turns a pair back into the
 * receipt's payment alone, its bank row free to arrive again (SPEC R128). [Pairing.merge] makes
 * one pair of a receipt payment and a bank payment both recorded already (SPEC R129).
 */

/** The most a pair's totals may differ and still be suggested, in cents (SPEC R37). */
const val PAIR_TOLERANCE: Money = 50

/** How many days after the receipt a bank row may be dated and still be suggested (SPEC R37). */
const val PAIR_DAYS_AFTER = 3

/** How a receipt and a bank row meet R37's table. */
enum class Match { EXACT, WITH_DIFFERENCE }

/** Why a pair cannot be recorded, as a code, first match in this order (SPEC R119). */
enum class PairProblem {
    /** The payment does not exist, is a refund, or holds already what this side would bring. */
    PAYMENT_NOT_PAIRABLE,
    /** The bank row is money in (SPEC R118). */
    ROW_NOT_PAIRABLE,
    /** The bank row is recorded already (SPEC R26). */
    ROW_RECORDED,
    /** A part of the receipt's payment files under a category that does not exist, and no category that exists is given in its place (SPEC R119, R123). */
    CATEGORY_MISSING,
    /** The receipt's own review cannot be confirmed: see Receipts.problem (SPEC R115). */
    RECEIPT_PROBLEM,
    /** A difference other than zero with no category picked (SPEC R39). */
    DIFFERENCE_UNFILED,
    /** The paired payment could not be saved: a category that does not exist, a source that does not exist (SPEC R23, R54). */
    CANNOT_SAVE,
}

/**
 * A bank row paired with a receipt's payment (SPEC R119): the data after the pair, and the import
 * review to confirm from now on, the paired row naming the payment (ReviewRow.pairPaymentId).
 */
data class BankPairing(val data: ProfileData, val review: List<ReviewRow>)

/** Why a payment cannot be unpaired, as a code (SPEC R128). */
enum class UnpairProblem {
    /** The payment does not exist, or does not hold both a receipt and bank keys. */
    NOT_A_PAIR,
    /** A line's category does not exist, and no category that exists is given in its place (SPEC R128). */
    CATEGORY_MISSING,
    /** The receipt's payment alone could not be saved, its parts or its source refused (SPEC R23, R54). */
    CANNOT_SAVE,
}

/** Why two recorded payments cannot be merged into a pair, as a code, first match in this order (SPEC R129). */
enum class MergeProblem {
    /** Either payment does not exist. */
    PAYMENT_UNKNOWN,
    /** Either payment is a refund. */
    REFUND,
    /** The receipt side holds bank keys, or no receipt. */
    NOT_A_RECEIPT_PAYMENT,
    /** The bank side holds a receipt, or no bank keys. */
    NOT_A_BANK_PAYMENT,
    /** A part of the receipt payment files under a category that does not exist, and none that exists is given in its place (SPEC R119). */
    CATEGORY_MISSING,
    /** The totals differ and no category that exists is picked for the difference (SPEC R39). */
    DIFFERENCE_UNFILED,
    /** The merged payment could not be saved (SPEC R23, R54). */
    CANNOT_SAVE,
}

/**
 * The warnings a merge carries (SPEC R129): [merged], the merged payment's, as for any payment
 * edit (SPEC R54, R109), worked out once the bank payment is removed; [removed], the bank
 * payment's own, a source deleted since that its removal moves Savings or a row for (SPEC R54).
 */
data class MergeNotice(val merged: PaymentNotice?, val removed: PaymentNotice?)

object Pairing {

    // --- two payments recorded, merged into a pair (SPEC R129) ---

    /**
     * What receipt payment [receiptPaymentId] becomes when merged with bank payment [bankPaymentId]
     * (SPEC R129): as paired with that payment's bank row (SPEC R119), the bank payment's total its
     * total; null for an unknown id.
     */
    fun mergeDraft(
        d: ProfileData, receiptPaymentId: String, bankPaymentId: String, differenceCategoryId: String?, replacementCategoryId: String? = null,
    ): PaymentDraft? {
        val r = d.payments.firstOrNull { it.id == receiptPaymentId } ?: return null
        val b = d.payments.firstOrNull { it.id == bankPaymentId } ?: return null
        return receiptFirstDraft(d, r, b.total, differenceCategoryId, replacementCategoryId)
    }

    /** Why receipt payment [receiptPaymentId] and bank payment [bankPaymentId] cannot be merged, or null (SPEC R129). */
    fun mergeProblem(
        d: ProfileData, receiptPaymentId: String, bankPaymentId: String, differenceCategoryId: String?, replacementCategoryId: String? = null,
    ): MergeProblem? {
        val r = d.payments.firstOrNull { it.id == receiptPaymentId }
        val b = d.payments.firstOrNull { it.id == bankPaymentId }
        if (r == null || b == null) return MergeProblem.PAYMENT_UNKNOWN
        if (r.total <= 0 || b.total <= 0) return MergeProblem.REFUND
        if (r.bankKeys != null) return MergeProblem.NOT_A_RECEIPT_PAYMENT
        if (b.receiptId != null || b.bankKeys == null) return MergeProblem.NOT_A_BANK_PAYMENT
        val live = d.categories.mapTo(HashSet()) { it.id }
        if (r.parts.any { !it.difference && it.categoryId !in live } && replacementCategoryId !in live) return MergeProblem.CATEGORY_MISSING
        if (differencePart(r.total, b.total) != 0L && differenceCategoryId !in live) return MergeProblem.DIFFERENCE_UNFILED
        val draft = mergeDraft(d, receiptPaymentId, bankPaymentId, differenceCategoryId, replacementCategoryId) ?: return MergeProblem.PAYMENT_UNKNOWN
        // the bank payment's removal changes no category and no source's existence, so [d] answers as the data after it would
        return MergeProblem.CANNOT_SAVE.takeIf { !Payments.canSave(d, draft, receiptPaymentId, pairing = true) }
    }

    /**
     * The warnings a merge would carry (SPEC R129): the merged payment's, as for any payment edit
     * (SPEC R54, R109), worked out once the bank payment is removed, so a Goal both took from holds
     * its share again; and the bank payment's own, its source deleted since (SPEC R54). Null for an unknown id.
     */
    fun mergeNotice(
        d: ProfileData, receiptPaymentId: String, bankPaymentId: String, differenceCategoryId: String?, replacementCategoryId: String? = null,
    ): MergeNotice? {
        val draft = mergeDraft(d, receiptPaymentId, bankPaymentId, differenceCategoryId, replacementCategoryId) ?: return null
        val removed = Payments.remove(d, bankPaymentId, CHECK_CLOCK, "check")
        return MergeNotice(Payments.draftNotice(removed, draft, editing = receiptPaymentId), Payments.notice(d, bankPaymentId))
    }

    /**
     * Merges bank payment [bankPaymentId] into receipt payment [receiptPaymentId], one purchase
     * recorded twice, into one pair (SPEC R40, R129): the bank payment is removed through
     * Payments.remove, undoing once what its source moved, and is not kept in the Trash; then
     * Payments.edit gives the receipt payment the bank payment's total and the difference part,
     * keeping its parts, day, source and store, and it takes the bank payment's keys. The import's
     * keys stay as they were: the row kept once, held by the receipt payment from now on (SPEC
     * R26). The store's link is made the first time the store pairs (SPEC R120). [removeTxId] is
     * the ledger row the removal writes for a source deleted since, [editTxId] the one the edit
     * writes (SPEC R54). While [mergeProblem] finds one, [d] comes back unchanged.
     */
    fun merge(
        d: ProfileData, receiptPaymentId: String, bankPaymentId: String, differenceCategoryId: String?, clock: Clock,
        removeTxId: String, editTxId: String, replacementCategoryId: String? = null,
    ): ProfileData {
        if (mergeProblem(d, receiptPaymentId, bankPaymentId, differenceCategoryId, replacementCategoryId) != null) return d
        val receipt = d.payments.firstOrNull { it.id == receiptPaymentId } ?: return d
        val bank = d.payments.firstOrNull { it.id == bankPaymentId } ?: return d
        val keys = bank.bankKeys ?: return d
        val draft = mergeDraft(d, receiptPaymentId, bankPaymentId, differenceCategoryId, replacementCategoryId) ?: return d
        // the bank payment first: a Goal it took from holds that share again before the merged payment takes its own (SPEC R54)
        val removed = Payments.remove(d, bankPaymentId, clock, removeTxId)
        if (!Payments.canSave(removed, draft, receiptPaymentId, pairing = true)) return d
        val edited = Payments.edit(removed, receiptPaymentId, draft, clock, editTxId, pairing = true)
        // a payment logged by hand keeps the mark, so Unpair gives it back as it was logged (SPEC R153)
        val merged = edited.copy(payments = edited.payments.map {
            if (it.id == receiptPaymentId) it.copy(bankKeys = keys, byHand = it.byHand || it.receiptId == null) else it
        })
        return if (receipt.receiptId == null) merged else linkStore(merged, receipt.payee, bank.payee)
    }

    /** The clock a check removes with: what it writes is dropped, so its instant never reaches the data. */
    private object CHECK_CLOCK : Clock {
        override fun today(): LocalDate = LocalDate(1970, 1, 1)
        override fun now() = kotlin.time.Instant.fromEpochMilliseconds(0)
    }

    // --- unpairing (SPEC R128) ---

    /**
     * The parts pair [p] keeps when unpaired (SPEC R128), before a category gone is replaced: its
     * own parts less the difference part while they add up to its lines' price paid, so a part
     * moved by hand stays where it was moved, as a receipt side keeps its parts (SPEC R127); else,
     * an edit having changed their sum, one part per category its lines are filed under, adding up
     * to other than zero.
     */
    private fun unpairBaseParts(p: Payment): List<Part> {
        val own = p.parts.filter { !it.difference }
        if (p.receiptId == null) return own
        if (own.isNotEmpty() && own.sumOf { it.amount } == p.receiptLines.sumOf { it.pricePaid }) return own
        val sums = LinkedHashMap<String?, Money>()
        for (l in p.receiptLines) sums[l.categoryId] = (sums[l.categoryId] ?: 0L) + l.pricePaid
        return sums.filter { it.value != 0L }.map { (c, amount) -> Part(c, amount) }
    }

    /**
     * What pair [paymentId] becomes unpaired (SPEC R128): the receipt's payment alone, its total the
     * sum of its lines' price paid, its parts as [unpairBaseParts] keeps them, a part whose category
     * does not exist taking [replacementCategoryId] in its place (the lines keep theirs, SPEC R124),
     * its day, source and payee kept; null for a payment that is not a pair.
     */
    fun unpairDraft(d: ProfileData, paymentId: String, replacementCategoryId: String? = null): PaymentDraft? {
        val p = d.payments.firstOrNull { it.id == paymentId } ?: return null
        if (p.bankKeys == null) return null
        if (p.receiptId == null && !p.byHand) return null
        if (p.receiptId != null && p.receiptLines.isEmpty()) return null
        val live = d.categories.mapTo(HashSet()) { it.id }
        val base = unpairBaseParts(p)
        val parts = base.map { if (it.categoryId in live) it else it.copy(categoryId = replacementCategoryId) }
        // logged by hand: its own parts, less the difference, are what it was logged at (SPEC R153)
        val total = if (p.receiptId == null) base.sumOf { it.amount } else p.receiptLines.sumOf { it.pricePaid }
        return PaymentDraft(p.date, total, p.source, p.payee, parts)
    }

    /**
     * Why [paymentId] cannot be unpaired, or null (SPEC R128): not a pair; a part's category that
     * does not exist with no category that exists given in its place ([replacementCategoryId]); or
     * the receipt's payment alone refused by the payment path.
     */
    fun unpairProblem(d: ProfileData, paymentId: String, replacementCategoryId: String? = null): UnpairProblem? {
        val p = d.payments.firstOrNull { it.id == paymentId } ?: return UnpairProblem.NOT_A_PAIR
        val draft = unpairDraft(d, paymentId, replacementCategoryId) ?: return UnpairProblem.NOT_A_PAIR
        val live = d.categories.mapTo(HashSet()) { it.id }
        if (unpairBaseParts(p).any { it.categoryId !in live } && replacementCategoryId !in live) return UnpairProblem.CATEGORY_MISSING
        return UnpairProblem.CANNOT_SAVE.takeIf { !Payments.canSave(d, draft, paymentId) }
    }

    /** The warning the receipt's payment alone would carry, as for any payment edit (SPEC R54, R109); null for none. */
    fun unpairNotice(d: ProfileData, paymentId: String, replacementCategoryId: String? = null): PaymentNotice? =
        unpairDraft(d, paymentId, replacementCategoryId)?.let { Payments.draftNotice(d, it, editing = paymentId) }

    /**
     * Unpairs [paymentId] (SPEC R128): Payments.edit makes it the receipt's payment alone, and its
     * bank keys leave it and the import's keys, its row's kept keys taken out once, so its row
     * arrives as new on the next import (SPEC R26). A row with no FITID keeps its synthetic key
     * while fewer would be kept than other payments hold, in the Profile or among the payments of
     * [trash] (the Trash's items; those of this Profile are read), by StatementImport.sameRow, as
     * keys kept before each row kept its own may be: a twin in the Trash keeps its row recorded
     * (SPEC R41). The receipt id stays recorded and the store link stays (SPEC R36). [txId] is the
     * ledger row a deleted source's edit may write (SPEC R54). A line whose category does not exist
     * files its part under [replacementCategoryId] (SPEC R128). While [unpairProblem] finds one, [d]
     * comes back unchanged.
     */
    fun unpair(
        d: ProfileData, paymentId: String, clock: Clock, txId: String, trash: List<TrashItem>, replacementCategoryId: String? = null,
    ): ProfileData {
        val held = d.payments.firstOrNull { it.id == paymentId }?.bankKeys
        if (unpairProblem(d, paymentId, replacementCategoryId) != null || held == null) return d
        val draft = unpairDraft(d, paymentId, replacementCategoryId) ?: return d
        val kept = d.importState.importedKeys
        val without = StatementImport.withoutRow(kept, d.payments, held)
        val trashed = trash.filter { it.profileId == d.profileId }.flatMap { Trash.decode(it.payload)?.payments.orEmpty() }
        val twins = (d.payments + trashed).count { o -> o.id != paymentId && o.bankKeys?.let { StatementImport.sameRow(it, held) } == true }
        // the rows left carrying its synthetic key, read as the review reads them, a FITID twin's included
        val left = StatementImport.keptRows(without, d.payments).count { it.synKey == held.synKey }
        val keys = if (held.fitid == null && left < twins) kept else without
        val edited = Payments.edit(d, paymentId, draft, clock, txId)
        return edited.copy(
            payments = edited.payments.map { if (it.id == paymentId) it.copy(bankKeys = null) else it },
            importState = edited.importState.copy(importedKeys = keys),
        )
    }

    /**
     * How a receipt of [receiptTotal] on [receiptDate] meets bank row [bank] (SPEC R37), or null:
     * money out of the same amount, or within [PAIR_TOLERANCE] of it, dated the receipt's day or up
     * to [PAIR_DAYS_AFTER] days after. A row of money in never matches (SPEC R118).
     */
    fun match(receiptDate: LocalDate, receiptTotal: Money, bank: BankRow): Match? {
        if (bank.amount >= 0) return null
        val days = receiptDate.daysTo(bank.date)
        if (days < 0 || days > PAIR_DAYS_AFTER) return null
        val gap = abs(-bank.amount - receiptTotal)
        return when {
            gap == 0L -> Match.EXACT
            gap <= PAIR_TOLERANCE -> Match.WITH_DIFFERENCE
            else -> null
        }
    }

    /**
     * The rows of [rows] a receipt of [store] would be suggested with (SPEC R37, R118), best first in
     * R118's order: a row matching the store's link, then equal totals, then the closest day, then
     * the statement's order. A link ranks and never hides (SPEC R36, R120).
     */
    fun candidates(d: ProfileData, store: String, receiptDate: LocalDate, receiptTotal: Money, rows: List<BankRow>): List<Pair<BankRow, Match>> =
        rows.mapNotNull { r -> match(receiptDate, receiptTotal, r)?.let { r to it } }
            .sortedWith(compareBy({ rank(d, store, it.first.description) }, { it.second.ordinal }, { abs(receiptDate.daysTo(it.first.date)) }))

    /**
     * The payments recorded from a bank row, holding no receipt, that receipt [file] would be
     * suggested with (SPEC R118), best first: each read as its bank row, its day and its total.
     */
    fun paymentCandidates(d: ProfileData, file: ReceiptFile): List<Pair<String, Match>> =
        d.payments.withIndex().filter { bankSide(it.value) }
            .mapNotNull { (i, p) -> match(file.date, file.totalPaid, BankRow(p.date, -p.total, p.payee ?: "", p.bankKeys?.fitid))?.let { Triple(i, p, it) } }
            .sortedWith(compareBy({ rank(d, file.store, it.second.payee ?: "") }, { it.third.ordinal }, { abs(file.date.daysTo(it.second.date)) }, { it.first }))
            .map { it.second.id to it.third }

    /**
     * The receipt payments, holding no bank keys, that bank row [row] would be suggested with (SPEC
     * R118, R127), best first in R118's order: the store's link, equal totals, the closest day, the
     * payment recorded first.
     */
    fun receiptCandidates(d: ProfileData, row: BankRow): List<Pair<String, Match>> =
        d.payments.withIndex().filter { receiptSide(it.value) }
            .mapNotNull { (i, p) -> match(p.date, p.total, row)?.let { Triple(i, p, it) } }
            .sortedWith(compareBy({ rank(d, it.second.payee ?: "", row.description) }, { it.third.ordinal }, { abs(it.second.date.daysTo(row.date)) }, { it.first }))
            .map { it.second.id to it.third }

    /**
     * Which payment each row of [rows] names in the import review (SPEC R118): every option, a row
     * in [eligible] (money out, not recorded yet) and a receipt payment that [match] finds, taken in
     * R118's order (the store's link, equal totals, the closest day, the earlier row, the row listed
     * first, the payment recorded first), is named when its row and payment are free and naming it
     * still lets as many rows as possible name a payment. The result names the most pairs any
     * choice can, and among those is the best in R118's order. Indices into [rows] to payment ids.
     */
    internal fun suggest(d: ProfileData, rows: List<BankRow>, eligible: Set<Int>): Map<Int, String> {
        class Option(val row: Int, val payment: Int, val match: Match)
        val payments = d.payments
        val options = eligible.flatMap { i ->
            payments.indices.filter { receiptSide(payments[it]) }.mapNotNull { j ->
                match(payments[j].date, payments[j].total, rows[i])?.let { Option(i, j, it) }
            }
        }.sortedWith(compareBy(
            { rank(d, payments[it.payment].payee ?: "", rows[it.row].description) }, { it.match.ordinal },
            { abs(payments[it.payment].date.daysTo(rows[it.row].date)) }, { rows[it.row].date }, { it.row }, { it.payment },
        ))
        // the most pairs any choice names, then each option in R118's order, kept when its row and
        // payment are free and the rest can still reach that count
        val best = maxPairs(options.map { it.row to it.payment })
        val kept = ArrayList<Option>()
        for (o in options) {
            if (kept.any { it.row == o.row || it.payment == o.payment }) continue
            val rest = options.filter { r -> (kept + o).none { it.row == r.row || it.payment == r.payment } }
            if (kept.size + 1 + maxPairs(rest.map { it.row to it.payment }) == best) kept += o
        }
        val named = kept.associate { it.row to payments[it.payment].id }
        return named + suggestLogged(d, rows, eligible - named.keys)
    }

    /**
     * The payments logged by hand a bank row may complete (SPEC R153), indices into [d]'s payments:
     * [handSide], less those whose own row the import keeps, recorded from that row by an import
     * that put no keys on them, as Sci-Fin's (SPEC R138): each stands for that row, and is no
     * hand-logged twin's pair.
     */
    fun loggedPayments(d: ProfileData): List<Int> {
        val keptSyn = StatementImport.keptRows(d).mapNotNullTo(HashSet()) { it.synKey }
        return d.payments.indices.filter { j ->
            val p = d.payments[j]
            handSide(p) && StatementImport.keys(BankRow(p.date, -p.total, p.payee ?: "", null)).synKey !in keptSyn
        }
    }

    /**
     * Whether bank row [row] may be the row of payment [p] logged by hand (SPEC R153): equal totals to
     * the cent, the row dated the payment's day or up to [PAIR_DAYS_AFTER] days after; a row added by
     * hand at a break, from the break's earliest day on ([Payment.addedFrom], SPEC R152).
     */
    fun loggedMatch(p: Payment, row: BankRow): Boolean =
        -row.amount == p.total && row.amount < 0 && inWindow(p.addedFrom ?: p.date, p.date, row.date)

    /** Whether [day] is from [from] to [PAIR_DAYS_AFTER] days after [to]. */
    private fun inWindow(from: LocalDate, to: LocalDate, day: LocalDate): Boolean =
        from.daysTo(day) >= 0 && to.daysTo(day) <= PAIR_DAYS_AFTER

    /**
     * The payments logged by hand the rows of [eligible] left free by the receipts' payments name
     * (SPEC R153): as [loggedMatch] meets them, taken as [suggest] takes them, the row dated closest
     * to the payment first, then the earlier row, the row listed first, and the payment logged first.
     */
    private fun suggestLogged(d: ProfileData, rows: List<BankRow>, eligible: Set<Int>): Map<Int, String> {
        val payments = d.payments
        val logged = loggedPayments(d)
        val options = eligible.flatMap { i ->
            logged.mapNotNull { j -> j.takeIf { loggedMatch(payments[j], rows[i]) }?.let { i to j } }
        }.sortedWith(compareBy(
            { abs(payments[it.second].date.daysTo(rows[it.first].date)) }, { rows[it.first].date }, { it.first },
            { payments[it.second].loggedAt }, { it.second },
        ))
        return pick(options).associate { it.first to payments[it.second].id }
    }

    /** Of [options] (row, other) in their order, the most pairs any choice names, each kept when the rest can still reach that count. */
    private fun pick(options: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val best = maxPairs(options)
        val kept = ArrayList<Pair<Int, Int>>()
        for (o in options) {
            if (kept.any { it.first == o.first || it.second == o.second }) continue
            val rest = options.filter { r -> (kept + o).none { it.first == r.first || it.second == r.second } }
            if (kept.size + 1 + maxPairs(rest) == best) kept += o
        }
        return kept
    }

    // --- money in added by hand at a break, and its bank row (SPEC R152, R153) ---

    /** The Savings row of money in added by hand at a break, waiting for its bank row (Transaction.addedFrom), named [id]; or null. */
    fun addedIn(d: ProfileData, id: String): com.hazia.tesoriere.model.Transaction? =
        d.transactions.firstOrNull { it.id == id && it.addedFrom != null && it.amount > 0 }

    /**
     * The Savings rows of money in added by hand that the rows of [eligible], money in not recorded
     * yet, name (SPEC R152, R153): equal amounts to the cent, the row dated from the break's earliest
     * day to [PAIR_DAYS_AFTER] days after the added row's, the row dated closest first, then the
     * earlier row, the row listed first, the Savings row logged first. Indices into [rows] to their ids.
     */
    internal fun suggestAddedIn(d: ProfileData, rows: List<BankRow>, eligible: Set<Int>): Map<Int, String> {
        val waiting = d.transactions.withIndex().filter { (_, t) -> t.addedFrom != null && t.amount > 0 }
        if (waiting.isEmpty()) return emptyMap()
        val options = eligible.flatMap { i ->
            waiting.mapNotNull { (j, t) -> j.takeIf { rows[i].amount == t.amount && inWindow(t.addedFrom!!, t.date, rows[i].date) }?.let { i to j } }
        }.sortedWith(compareBy(
            { abs(d.transactions[it.second].date.daysTo(rows[it.first].date)) }, { rows[it.first].date }, { it.first },
            { d.transactions[it.second].loggedAt }, { it.second },
        ))
        return pick(options).associate { it.first to d.transactions[it.second].id }
    }

    /** The most pairs [edges] (row, payment) can name, each row and each payment once at most (Kuhn's matching). */
    private fun maxPairs(edges: List<Pair<Int, Int>>): Int {
        if (edges.isEmpty()) return 0
        val byRow = edges.groupBy({ it.first }, { it.second })
        val holder = HashMap<Int, Int>()
        fun augment(row: Int, seen: MutableSet<Int>): Boolean {
            for (p in byRow.getValue(row)) {
                if (!seen.add(p)) continue
                val other = holder[p]
                if (other == null || augment(other, seen)) { holder[p] = row; return true }
            }
            return false
        }
        return byRow.keys.count { augment(it, HashSet()) }
    }

    /** The difference part of a pair (SPEC R39): the bank amount less the receipt's total, negative when the bank row is below it. */
    fun differencePart(receiptTotal: Money, bankAmount: Money): Money = bankAmount - receiptTotal

    /** Whether a pair with [difference] can be recorded: nothing to file, or a category picked for it (SPEC R39). */
    fun canConfirmPair(difference: Money, differenceCategoryId: String?): Boolean = difference == 0L || differenceCategoryId != null

    // --- receipt first, then its bank row (SPEC R38 row 1) ---

    /**
     * What the receipt's payment [paymentId] becomes when paired with bank row [row] (SPEC R119);
     * null for an unknown id. A part whose category does not exist goes under
     * [replacementCategoryId] (SPEC R123, R124); its receipt lines keep theirs.
     */
    fun bankPairDraft(d: ProfileData, paymentId: String, row: ReviewRow, differenceCategoryId: String?, replacementCategoryId: String? = null): PaymentDraft? {
        val p = d.payments.firstOrNull { it.id == paymentId } ?: return null
        return receiptFirstDraft(d, p, -row.row.amount, differenceCategoryId, replacementCategoryId)
    }

    /**
     * Receipt payment [p] completed by a bank amount [bank] (SPEC R119, R129): its own parts less
     * any difference part, a part whose category does not exist under [replacementCategoryId], and
     * the difference part; its day, source and store kept, [bank] its total.
     */
    private fun receiptFirstDraft(d: ProfileData, p: Payment, bank: Money, differenceCategoryId: String?, replacementCategoryId: String?): PaymentDraft {
        val live = d.categories.mapTo(HashSet()) { it.id }
        val parts = p.parts.filter { !it.difference }.map { if (it.categoryId in live) it else it.copy(categoryId = replacementCategoryId) }
        return PaymentDraft(p.date, bank, p.source, p.payee, withDifference(parts, differencePart(p.total, bank), differenceCategoryId))
    }

    /**
     * Why receipt payment [paymentId] and bank row [row] cannot be paired, or null (SPEC R119).
     * [review] is the import review [row] is in, every row of it, so a payment holding the synthetic
     * key of [row] and of its twins there stands for one of them only (StatementImport.rowRecorded);
     * a caller outside an import passes the rows it stands for, or an empty list.
     */
    fun bankPairProblem(
        d: ProfileData, paymentId: String, row: ReviewRow, differenceCategoryId: String?, review: List<ReviewRow>,
        replacementCategoryId: String? = null,
    ): PairProblem? {
        // money in added by hand at a break meets only its own bank row of money in (SPEC R152, R153)
        if (addedIn(d, paymentId) != null) return when {
            row.row.amount <= 0 -> PairProblem.ROW_NOT_PAIRABLE
            StatementImport.rowRecorded(d, row, review) -> PairProblem.ROW_RECORDED
            else -> null
        }
        val p = d.payments.firstOrNull { it.id == paymentId }
        if (p == null || !(receiptSide(p) || handSide(p))) return PairProblem.PAYMENT_NOT_PAIRABLE
        if (row.row.amount >= 0) return PairProblem.ROW_NOT_PAIRABLE
        if (StatementImport.rowRecorded(d, row, review)) return PairProblem.ROW_RECORDED
        // a part filed under a category deleted since needs one that exists in its place (SPEC R119, R123)
        val live = d.categories.mapTo(HashSet()) { it.id }
        if (p.parts.any { !it.difference && it.categoryId !in live } && replacementCategoryId !in live) return PairProblem.CATEGORY_MISSING
        if (!canConfirmPair(differencePart(p.total, -row.row.amount), differenceCategoryId)) return PairProblem.DIFFERENCE_UNFILED
        val draft = bankPairDraft(d, paymentId, row, differenceCategoryId, replacementCategoryId) ?: return PairProblem.PAYMENT_NOT_PAIRABLE
        if (!Payments.canSave(d, draft, paymentId, pairing = true)) return PairProblem.CANNOT_SAVE
        return null
    }

    /** The warning the paired payment would carry, as for any payment edit (SPEC R54, R109); null for an unknown id. */
    fun bankPairNotice(d: ProfileData, paymentId: String, row: ReviewRow, differenceCategoryId: String?, replacementCategoryId: String? = null): PaymentNotice? =
        bankPairDraft(d, paymentId, row, differenceCategoryId, replacementCategoryId)?.let { Payments.draftNotice(d, it, editing = paymentId) }

    /**
     * Pairs receipt payment [paymentId] with bank row [row], suggested or by hand (SPEC R38, R40,
     * R119): Payments.edit gives it the bank amount as its total and the difference part, keeping
     * its day and source; it gains the row's keys, which the import keeps too (SPEC R26), and the
     * store's link the first time the store pairs (SPEC R120). [txId] is the ledger row a deleted
     * source's edit may write (SPEC R54); [review] is as for [bankPairProblem]. The result holds
     * the data and the review to confirm from now on, [row] in it naming [paymentId] as its pair,
     * so its Confirm leaves that row, and not a twin of it, to the pair (SPEC R107, R119). While
     * [bankPairProblem] finds a problem, both come back unchanged.
     */
    fun pairBankWithPayment(
        d: ProfileData, paymentId: String, row: ReviewRow, differenceCategoryId: String?, clock: Clock, txId: String,
        review: List<ReviewRow>, replacementCategoryId: String? = null,
    ): BankPairing {
        if (bankPairProblem(d, paymentId, row, differenceCategoryId, review, replacementCategoryId) != null) return BankPairing(d, review)
        if (addedIn(d, paymentId) != null) return pairAddedIn(d, paymentId, row, review)
        val before = d.payments.first { it.id == paymentId }
        val store = before.payee
        val edited = Payments.edit(d, paymentId, bankPairDraft(d, paymentId, row, differenceCategoryId, replacementCategoryId)!!, clock, txId, pairing = true)
        // the row itself in the review, else the first equal to it: it names the payment from now on
        val at = review.indexOfFirst { it === row }.takeIf { it >= 0 } ?: review.indexOf(row)
        val named = review.mapIndexed { i, r -> if (i == at) r.copy(pairPaymentId = paymentId) else r }
        val keyed = withKeys(edited, paymentId, row)
        // a payment logged by hand keeps the mark and makes no store link: it holds no receipt (SPEC R120, R153)
        if (before.receiptId == null) {
            return BankPairing(keyed.copy(payments = keyed.payments.map { if (it.id == paymentId) it.copy(byHand = true) else it }), named)
        }
        return BankPairing(linkStore(keyed, store, row.row.description), named)
    }

    /**
     * Pairs the bank row of money in [row] with the Savings row [txId] that stood for it, added by
     * hand at a break (SPEC R152, R153): the money moved already, so nothing moves; the row's keys are
     * kept by the import, so it arrives `DUPLICATE` from now on (SPEC R26), and the Savings row is
     * suggested no more. The review names [txId] on [row], so its Confirm leaves the row alone.
     */
    private fun pairAddedIn(d: ProfileData, txId: String, row: ReviewRow, review: List<ReviewRow>): BankPairing {
        val at = review.indexOfFirst { it === row }.takeIf { it >= 0 } ?: review.indexOf(row)
        val named = review.mapIndexed { i, r -> if (i == at) r.copy(pairPaymentId = txId) else r }
        val data = d.copy(
            transactions = d.transactions.map { if (it.id == txId) it.copy(addedFrom = null) else it },
            importState = d.importState.copy(importedKeys = StatementImport.withRow(d.importState.importedKeys, row.keys)),
        )
        return BankPairing(data, named)
    }

    // --- bank row first, then its receipt (SPEC R38 row 2) ---

    /**
     * What bank payment [paymentId] becomes when paired with the receipt under [review] (SPEC R119);
     * null for an unknown id. [receiptParts], when given, are the receipt side's own parts, kept by
     * a restore from the Trash in place of its lines' categories, and its total is theirs (SPEC R127).
     */
    fun receiptPairDraft(
        d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, receiptParts: List<Part>? = null,
    ): PaymentDraft? {
        val p = d.payments.firstOrNull { it.id == paymentId } ?: return null
        val f = review.file
        val parts = receiptParts ?: Receipts.parts(review)
        return PaymentDraft(f.date, p.total, pairSource(d, p, review), f.store, withDifference(parts, differencePart(receiptTotal(review, receiptParts), p.total), differenceCategoryId))
    }

    /**
     * The source of a pair whose bank row came first (SPEC R35, R119): the review's, unless the
     * store has no source kept (or its Goal or Account is gone) and the review's source was not
     * picked, Savings only because R113 opened it so: then bank payment [p]'s own, the card it was
     * charged to say.
     */
    private fun pairSource(d: ProfileData, p: Payment, review: ReceiptReview): PaymentSource =
        if (!review.sourcePicked && Receipts.keptSource(d, review.file.store) == null) p.source else review.source

    /** The receipt side's total: its own parts' when given (SPEC R127), else the receipt's. */
    private fun receiptTotal(review: ReceiptReview, receiptParts: List<Part>?): Money = receiptParts?.sumOf { it.amount } ?: review.file.totalPaid

    /**
     * Why bank payment [paymentId] and the receipt under [review] cannot be paired, or null (SPEC
     * R119); outside the receipt Profile [app] keeps, the receipt cannot be recorded (SPEC R112).
     */
    fun receiptPairProblem(
        app: AppState, d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, receiptParts: List<Part>? = null,
    ): PairProblem? =
        if (app.receiptProfileId != d.profileId) PairProblem.RECEIPT_PROBLEM
        else receiptPairProblemIn(d, paymentId, review, differenceCategoryId, receiptParts)

    /**
     * [receiptPairProblem] in [d] whether or not it is the receipt Profile: a receipt payment
     * restored from the Trash as a pair records no new receipt (SPEC R112, R127).
     */
    internal fun receiptPairProblemIn(
        d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, receiptParts: List<Part>? = null,
    ): PairProblem? {
        val p = d.payments.firstOrNull { it.id == paymentId }
        if (p == null || !bankSide(p)) return PairProblem.PAYMENT_NOT_PAIRABLE
        // the receipt's own checks, but its own total: the pair's total is the bank row's
        val rp = Receipts.recordProblem(d, review)
        if (rp != null && rp != ReceiptProblem.CANNOT_SAVE) return PairProblem.RECEIPT_PROBLEM
        if (!canConfirmPair(differencePart(receiptTotal(review, receiptParts), p.total), differenceCategoryId)) return PairProblem.DIFFERENCE_UNFILED
        val base = Receipts.withAdded(d, review)
        val draft = receiptPairDraft(d, paymentId, review, differenceCategoryId, receiptParts) ?: return PairProblem.PAYMENT_NOT_PAIRABLE
        if (!Payments.canSave(base, draft, paymentId, pairing = true)) return PairProblem.CANNOT_SAVE
        return null
    }

    /** The warning the paired payment would carry (SPEC R54, R109); null for an unknown id. */
    fun receiptPairNotice(
        d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, receiptParts: List<Part>? = null,
    ): PaymentNotice? =
        receiptPairDraft(d, paymentId, review, differenceCategoryId, receiptParts)?.let { Payments.draftNotice(Receipts.withAdded(d, review), it, editing = paymentId) }

    /**
     * Pairs bank payment [paymentId] with the receipt under [review], suggested or by hand (SPEC
     * R38, R40, R119): Payments.edit gives it the receipt's parts, day, source and store, with the
     * difference part, keeping its total and keys, its source as [pairSource] has it; then the
     * receipt is kept as its Confirm keeps it (SPEC R115), the store keeping the pair's source, and
     * the store's link made the first time the store pairs (SPEC R120). While [receiptPairProblem]
     * finds a problem, [d] comes back unchanged.
     */
    fun pairReceiptWithPayment(
        app: AppState, d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, clock: Clock, txId: String,
        receiptParts: List<Part>? = null,
    ): ProfileData =
        if (app.receiptProfileId != d.profileId) d
        else pairReceiptIn(d, paymentId, review, differenceCategoryId, clock, txId, receiptParts, inReceiptProfile = true)

    /**
     * [pairReceiptWithPayment] in [d] whether or not it is the receipt Profile, for a restore from the
     * Trash (SPEC R127); with [inReceiptProfile] false, a Profile with no receipt settings is given none (SPEC R112).
     */
    internal fun pairReceiptIn(
        d: ProfileData, paymentId: String, review: ReceiptReview, differenceCategoryId: String?, clock: Clock, txId: String,
        receiptParts: List<Part>? = null, inReceiptProfile: Boolean = false,
    ): ProfileData {
        if (receiptPairProblemIn(d, paymentId, review, differenceCategoryId, receiptParts) != null) return d
        val bankText = d.payments.first { it.id == paymentId }.payee
        val base = Receipts.withAdded(d, review)
        val draft = receiptPairDraft(d, paymentId, review, differenceCategoryId, receiptParts)!!
        val edited = Payments.edit(base, paymentId, draft, clock, txId, pairing = true)
        return linkStore(Receipts.keep(d, edited, review.copy(source = draft.source), paymentId, inReceiptProfile), review.file.store, bankText)
    }

    // --- shared ---

    /** A payment a bank row can complete: from a receipt, with no bank keys, a purchase. */
    private fun receiptSide(p: Payment) = p.receiptId != null && p.bankKeys == null && p.total > 0

    /** A payment logged by hand a bank row can complete (SPEC R153): no receipt, no bank keys, a purchase. */
    fun handSide(p: Payment) = p.receiptId == null && p.bankKeys == null && p.total > 0

    /** A payment a receipt can complete: from a bank row, with no receipt, a purchase. */
    private fun bankSide(p: Payment) = p.bankKeys != null && p.receiptId == null && p.total > 0

    /** 0 for a bank text that matches [store]'s link, 1 otherwise: a link ranks, never hides (SPEC R36, R120). */
    private fun rank(d: ProfileData, store: String, description: String): Int {
        val link = d.receiptSettings?.storeLinks?.get(store) ?: return 1
        return if (StatementImport.payeeRuleName(description) == link) 0 else 1
    }

    private fun withDifference(parts: List<Part>, difference: Money, categoryId: String?): List<Part> =
        if (difference == 0L) parts else parts + Part(categoryId, difference, difference = true)

    /** The row's keys on the payment and among the import's keys, so a later import finds it a duplicate (SPEC R26, R119). */
    private fun withKeys(d: ProfileData, paymentId: String, row: ReviewRow): ProfileData = d.copy(
        payments = d.payments.map { if (it.id == paymentId) it.copy(bankKeys = row.keys) else it },
        // the row kept once more, so twins are counted (SPEC R26)
        importState = d.importState.copy(importedKeys = StatementImport.withRow(d.importState.importedKeys, row.keys)),
    )

    /** The store's link, made the first time it pairs: the bank text's rule name (SPEC R36, R120). */
    private fun linkStore(d: ProfileData, store: String?, bankText: String?): ProfileData {
        val s = d.receiptSettings ?: return d
        if (store == null || bankText == null || store in s.storeLinks) return d
        return d.copy(receiptSettings = s.copy(storeLinks = s.storeLinks + (store to StatementImport.payeeRuleName(bankText))))
    }
}
