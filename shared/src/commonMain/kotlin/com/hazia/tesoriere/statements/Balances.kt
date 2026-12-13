package com.hazia.tesoriere.statements

import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * The balances a statement gives (SPEC R150): an opening and a closing line, a closing balance
 * with its day, as OFX's `LEDGERBAL`, and a balance column, one figure per row of [Statement.rows]
 * in file order, null where a row gives none.
 */
data class StatementBalances(
    val opening: Money? = null,
    val closing: Money? = null,
    val closingDay: LocalDate? = null,
    val column: List<Money?>? = null,
)

/**
 * A statement as read (SPEC R103, R150, R151): its rows in file order, its balances if it gives
 * any, the account it names (an OFX `ACCTID`, an IBAN above a CSV's header, spaces left out), and a
 * CSV's header line, which matches a later file of the same account.
 */
data class Statement(
    val rows: List<BankRow>,
    val balances: StatementBalances? = null,
    val account: String? = null,
    val header: String? = null,
)

/**
 * A bank account of the import memory (SPEC R151): its name, the header line its CSV files carry
 * when they name no account, and the closing balance and day R150 keeps from its latest statement.
 */
@Serializable
data class KeptAccount(val name: String, val header: String? = null, val closing: Money, val day: LocalDate)

/**
 * Where the balances inside a file break (SPEC R150): after [row], the file says [fileBalance]
 * while its rows make [rowsBalance]; [missing] is the money the file does not list, signed as a
 * row would be (-10.00 went out unlisted). [from] is the earliest day a missing row can be dated:
 * the day of the row before [row] in time, or, with none before it, or a break of the whole file,
 * the file's first day (SPEC R152).
 */
data class BalanceBreak(val row: BankRow, val fileBalance: Money, val rowsBalance: Money, val from: LocalDate = row.date) {
    val missing: Money get() = fileBalance - rowsBalance
}

/**
 * The difference from the account's previous statement (SPEC R150): that one ended on [day] at
 * [kept]; this one stands at [start] on that day, [difference] more (or less, negative).
 */
data class SinceLast(val account: String, val day: LocalDate, val kept: Money, val start: Money) {
    val difference: Money get() = start - kept
}

object Balances {

    /** Whether the statement gives any balance (SPEC R150); a file that gives none says so in one line. */
    fun gives(s: Statement): Boolean = s.balances.let { b ->
        b != null && (b.opening != null || b.closing != null || b.column?.any { it != null } == true)
    }

    /** The rows in the order they happened: a file listing the newest first is walked from its foot. */
    private fun chronological(rows: List<BankRow>): List<Int> =
        if (rows.size > 1 && rows.first().date > rows.last().date) rows.indices.reversed().toList() else rows.indices.toList()

    /**
     * Where the balances inside the file break (SPEC R150). With a balance column each row's balance
     * is the one before it plus its amount, the first row's before it being the opening balance or,
     * with none, its own balance less its amount; after a break the walk goes on from the file's
     * figure, so one missing row is one break. Rows of one day may be listed out of booking order
     * (by value day, say): when some order of the day's rows chains every balance, that order is
     * walked, and when one break in some order lets the rest chain, the break is that one; else the
     * day is walked as listed. With an opening and a closing balance and no column,
     * the opening plus the rows is the closing, a break shown at the newest row. A closing balance
     * alone, as OFX's `LEDGERBAL`, checks nothing inside the file.
     */
    fun breaks(s: Statement): List<BalanceBreak> {
        val b = s.balances ?: return emptyList()
        val rows = s.rows
        if (rows.isEmpty()) return emptyList()
        val order = chronological(rows)
        val column = b.column
        val out = ArrayList<BalanceBreak>()
        if (column != null && column.any { it != null }) {
            var prev: Money? = b.opening
            var k = 0
            while (k < order.size) {
                var end = k
                while (end + 1 < order.size && rows[order[end + 1]].date == rows[order[k]].date) end++
                val day = order.subList(k, end + 1)
                val before = order.getOrNull(k - 1)?.let { rows[it].date }
                // the day's rows walked in the order that chains them, or as listed
                val path = (if (day.size > 1) dayOrder(day, prev, rows, column) else null) ?: day
                for ((j, i) in path.withIndex()) {
                    val bal = column.getOrNull(i)
                    val expected = prev?.let { it + rows[i].amount }
                    // the missing row lies after the row before this one, or anywhere up to this one when none is before it
                    val from = path.getOrNull(j - 1)?.let { rows[it].date } ?: before ?: rows[i].date
                    if (bal != null && expected != null && bal != expected) out += BalanceBreak(rows[i], bal, expected, from)
                    prev = bal ?: expected
                }
                k = end + 1
            }
            val closing = b.closing
            if (closing != null && prev != null && closing != prev) out += BalanceBreak(rows[order.last()], closing, prev, rows[order.last()].date)
            return out
        }
        val opening = b.opening ?: return emptyList()
        val closing = b.closing ?: return emptyList()
        val sum = opening + rows.sumOf { it.amount }
        // the whole file breaks: the missing row may be dated any day the file covers
        if (sum != closing) out += BalanceBreak(rows[order.last()], closing, sum, rows[order.first()].date)
        return out
    }

    /**
     * An order of one day's rows [day] in which each balance is the one before it plus the row's
     * amount, from [prev] (or, with none, from any row's balance less its amount), or else one in
     * which a single row breaks and the rest chain after it; null when every row has no balance to
     * chain or neither order exists. Picked greedily: at each step a row whose balance follows.
     */
    private fun dayOrder(day: List<Int>, prev: Money?, rows: List<BankRow>, column: List<Money?>): List<Int>? {
        if (day.any { column.getOrNull(it) == null }) return null
        fun chain(left: List<Int>, start: Money, oneBreak: Boolean): List<Int>? {
            val rest = left.toMutableList()
            val path = ArrayList<Int>()
            var p = start
            var broke = !oneBreak
            while (rest.isNotEmpty()) {
                val next = rest.firstOrNull { column[it] == p + rows[it].amount }
                    ?: if (broke) return null
                    else (rest.firstOrNull { r -> chain(rest - r, column[r]!!, false) != null } ?: return null).also { broke = true }
                rest.remove(next)
                path += next
                p = column[next]!!
            }
            return path
        }
        if (prev == null) return day.map { column[it]!! - rows[it].amount }.distinct().firstNotNullOfOrNull { chain(day, it, false) }
        return chain(day, prev, false) ?: chain(day, prev, true)
    }

    /**
     * The statement's closing balance and day (SPEC R150): the newest row's balance in a column, else
     * the closing line or `LEDGERBAL`, on its own day or the newest row's.
     */
    fun closing(s: Statement): Pair<Money, LocalDate>? {
        val b = s.balances ?: return null
        val rows = s.rows
        val newestDay = rows.maxOfOrNull { it.date }
        b.closing?.let { c -> (b.closingDay ?: newestDay)?.let { return c to it } }
        val column = b.column ?: return null
        val last = chronological(rows).lastOrNull { column.getOrNull(it) != null } ?: return null
        return column[last]!! to rows[last].date
    }

    /** The account [s] belongs to (SPEC R151): the one it names, else the one kept with its header line, else null, which a CSV with balances asks. */
    fun account(d: ProfileData, s: Statement): String? =
        s.account ?: s.header?.let { h -> d.importState.accounts.firstOrNull { it.header == h }?.name }

    /** Whether the review asks which bank account the statement is (SPEC R151): a CSV that gives balances and names none known. */
    fun asks(d: ProfileData, s: Statement): Boolean = gives(s) && s.header != null && account(d, s) == null

    /**
     * The check from the account's previous statement (SPEC R150): its balance at the last day that
     * statement covered, the closing balance less its rows dated after that day, against the closing
     * balance kept; null when the account is unknown, nothing is kept for it, the statement gives no
     * closing balance, it ends before that day, or the two agree.
     */
    fun sinceLast(d: ProfileData, s: Statement, account: String?): SinceLast? {
        val name = account ?: return null
        val kept = d.importState.accounts.firstOrNull { it.name == name } ?: return null
        val (closing, day) = closing(s) ?: return null
        if (day < kept.day) return null
        val start = closing - s.rows.filter { it.date > kept.day }.sumOf { it.amount }
        return SinceLast(name, kept.day, kept.closing, start).takeIf { it.difference != 0L }
    }

    /**
     * Whether every break is accounted for (SPEC R150, R152, R154): the rows added at it, ticked, and
     * those set aside there as File incomplete with a note, make up the money it misses.
     */
    fun accounted(breaks: List<BalanceBreak>, rows: List<ReviewRow>): Boolean = breaks.all { left(it, rows) == 0L }

    /**
     * What is left to add at [br] (SPEC R152): the money it misses less the rows added there, ticked, of
     * either sign, and those set aside there as File incomplete with a note; signed as a row would be,
     * so -4.00 is money out still missing and +40.00 money in, the rows having gone past the break.
     */
    fun left(br: BalanceBreak, rows: List<ReviewRow>): Money =
        br.missing - rows.filter { it.addedAt == br.row && (it.include || it.setAside?.complete == true) }.sumOf { it.row.amount }

    /**
     * The import memory with the statement's closing balance kept for [account] (SPEC R150, R151):
     * only when its day is the latest any of the account's statements covered, so an older statement
     * imported afterwards keeps nothing; a header line is kept with an account named by the user,
     * and taken from any other account that had it, so Change re-answers the question for that
     * header line and the next file with it is matched to the account picked (gap scan 23).
     */
    fun keep(d: ProfileData, s: Statement, account: String?): ProfileData {
        val name = account ?: return d
        val header = s.header?.takeIf { s.account == null }
        // the header line moves to the account picked, even from an older statement that keeps no balance
        val list = d.importState.accounts.map {
            when {
                header == null -> it
                it.name == name -> it.copy(header = header)
                it.header == header -> it.copy(header = null)
                else -> it
            }
        }
        val moved = d.copy(importState = d.importState.copy(accounts = list))
        val (closing, day) = closing(s) ?: return moved
        val old = list.firstOrNull { it.name == name }
        if (old != null && day < old.day) return moved
        val kept = KeptAccount(name, header ?: old?.header, closing, day)
        val next = if (old == null) list + kept else list.map { if (it.name == name) kept else it }
        return d.copy(importState = d.importState.copy(accounts = next))
    }
}
