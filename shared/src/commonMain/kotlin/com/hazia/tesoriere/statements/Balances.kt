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
 * Which break a row added by hand or a File incomplete belongs to (SPEC R150, R152, R154): the
 * place in the file, [Statement.rows]' index, of the row it follows, and whether it is the closing
 * line's, which can fall on the same row as the row's own. Two equal rows are two places, so the
 * break after each is its own.
 */
data class BreakId(val index: Int, val closingLine: Boolean = false)

/**
 * Where the balances inside a file break (SPEC R150): after [row], the file's row at [index], the
 * file says [fileBalance] while its rows make [rowsBalance]; [missing] is the money the file does
 * not list, signed as a row would be (-10.00 went out unlisted). [from] is the earliest day a
 * missing row can be dated: the day of the row before [row] in time, or, with none before it, or a
 * break of the whole file, the file's first day (SPEC R152). [closingLine] marks the break of the
 * closing line against the rows, shown at the newest row.
 */
data class BalanceBreak(
    val row: BankRow, val index: Int, val fileBalance: Money, val rowsBalance: Money, val from: LocalDate = row.date,
    val closingLine: Boolean = false,
) {
    val missing: Money get() = fileBalance - rowsBalance
    val id: BreakId get() = BreakId(index, closingLine)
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
     * (by value day, say): the day is walked in the order [DayOrder] finds, ending where the next
     * day can start, or at the closing balance on the last day, when it can; else as listed. A
     * closing line that disagrees breaks at the last row walked. With an opening and a closing
     * balance and no column, the opening plus the rows is the closing, a break shown at the newest
     * row. A closing balance alone, as OFX's `LEDGERBAL`, checks nothing inside the file.
     */
    fun breaks(s: Statement): List<BalanceBreak> {
        val b = s.balances ?: return emptyList()
        val rows = s.rows
        if (rows.isEmpty()) return emptyList()
        val order = chronological(rows)
        val column = b.column
        if (column != null && column.any { it != null }) {
            val w = walk(rows, column, b.opening, b.closing)
            val closing = b.closing
            if (closing != null && w.end != null && closing != w.end) {
                val last = w.path.last()
                return w.breaks + BalanceBreak(rows[last], last, closing, w.end, rows[last].date, closingLine = true)
            }
            return w.breaks
        }
        val opening = b.opening ?: return emptyList()
        val closing = b.closing ?: return emptyList()
        val sum = opening + rows.sumOf { it.amount }
        // the whole file breaks: the missing row may be dated any day the file covers
        return if (sum != closing) listOf(BalanceBreak(rows[order.last()], order.last(), closing, sum, rows[order.first()].date, closingLine = true)) else emptyList()
    }

    /** A balance column walked: the rows in the order walked, the breaks on the way and the balance it ends at. */
    private class Walk(val path: List<Int>, val breaks: List<BalanceBreak>, val end: Money?)

    /**
     * The walk [breaks] and [closing] share (SPEC R150): day by day in time, each day's rows in the
     * order [DayOrder] finds, ending where the next day can start or, on the last day, at [closing]
     * or, with none, at the newest row's balance among orders as good, or as listed, from [opening]
     * or, with none, the first row's balance.
     */
    private fun walk(rows: List<BankRow>, column: List<Money?>, opening: Money?, closing: Money?): Walk {
        val order = chronological(rows)
        val days = ArrayList<List<Int>>()
        var k = 0
        while (k < order.size) {
            var end = k
            while (end + 1 < order.size && rows[order[end + 1]].date == rows[order[k]].date) end++
            days += order.subList(k, end + 1)
            k = end + 1
        }
        // where each day should end, worked back from the last: the closing line, else the newest row's balance as
        // a tie-break only, and before that where the next day can start
        val ends = arrayOfNulls<List<Money>>(days.size)
        ends[days.size - 1] = closing?.let { listOf(it) } ?: listOfNotNull(column.getOrNull(days.last().last()))
        for (d in days.size - 2 downTo 0) ends[d] = startsOf(days[d + 1], rows, column, ends[d + 1]!!, d + 2 < days.size || closing != null)
        val path = ArrayList<Int>(order.size)
        val out = ArrayList<BalanceBreak>()
        var prev: Money? = opening
        for ((d, day) in days.withIndex()) {
            val before = path.lastOrNull()?.let { rows[it].date }
            val endFirst = d + 1 < days.size || closing != null
            val dayPath = (if (day.size > 1) dayOrder(day, prev, ends[d]!!, endFirst, rows, column) else null) ?: day
            for ((j, i) in dayPath.withIndex()) {
                val bal = column.getOrNull(i)
                val expected = prev?.let { it + rows[i].amount }
                // the missing row lies after the row before this one, or anywhere up to this one when none is before it
                val from = dayPath.getOrNull(j - 1)?.let { rows[it].date } ?: before ?: rows[i].date
                if (bal != null && expected != null && bal != expected) out += BalanceBreak(rows[i], i, bal, expected, from)
                prev = bal ?: expected
            }
            path += dayPath
        }
        return Walk(path, out, prev)
    }

    /**
     * Where [day] can start, the best first, given where it should end itself, [ends], which bind it
     * when [hard] and only break a tie when not. Its one row's balance less its amount. With more
     * rows joined by their balances, the starts of a full chain to one of [ends]: when the balances
     * close on themselves, each of [ends] the rows pass, any of their balances too when not [hard];
     * else the one balance more rows leave than reach, when the one more reach than leave is among
     * [ends] or not [hard]. With none such the day needs a break: of the balances not joined to one
     * of [ends], then of those joined, first the ones more of its rows leave than reach, then every
     * other, each in the file's order. A day with a row of no balance is walked as listed, so it
     * starts where its first row does.
     */
    private fun startsOf(day: List<Int>, rows: List<BankRow>, column: List<Money?>, ends: List<Money>, hard: Boolean): List<Money> {
        fun before(i: Int) = column.getOrNull(i)?.let { it - rows[i].amount }
        if (day.size == 1 || day.any { column.getOrNull(it) == null }) return listOfNotNull(before(day.first()))
        val degree = HashMap<Money, Int>()
        val part = HashMap<Money, Money>()
        fun find(v: Money): Money { var a = v; while (part.getValue(a) != a) { val g = part.getValue(part.getValue(a)); part[a] = g; a = g }; return a }
        for (i in day) {
            val (a, b) = before(i)!! to column[i]!!
            degree.merge(a, 1, Int::plus)
            degree.merge(b, -1, Int::plus)
            part.getOrPut(a) { a }; part.getOrPut(b) { b }
            val (ra, rb) = find(a) to find(b)
            if (ra != rb) part[ra] = rb
        }
        val balances = day.sorted().flatMap { listOf(before(it)!!, column[it]!!) }.distinct()
        val joined = balances.all { find(it) == find(balances[0]) }
        val uneven = degree.filterValues { it != 0 }
        val good = when {
            !joined -> emptyList()
            uneven.isEmpty() -> ends.filter { it in degree } + (if (hard) emptyList() else balances)
            uneven.size == 2 && uneven.values.sorted() == listOf(-1, 1) ->
                uneven.entries.filter { it.value == 1 }.map { it.key }.takeIf { !hard || uneven.entries.first { it.value == -1 }.key in ends }.orEmpty()
            else -> emptyList()
        }
        val endParts = ends.filter { it in part }.map { find(it) }.toSet()
        val leaving = balances.filter { degree.getValue(it) > 0 }
        return good.ifEmpty { (leaving + balances).distinct().sortedBy { find(it) in endParts } }.distinct()
    }

    /**
     * The order of one day's rows [day] from [prev] to one of [ends], either unknown, as [DayOrder.of]
     * finds it, [endFirst] as there; null when a row has no balance to chain or no order chains all
     * but one row.
     */
    private fun dayOrder(day: List<Int>, prev: Money?, ends: List<Money>, endFirst: Boolean, rows: List<BankRow>, column: List<Money?>): List<Int>? {
        if (day.any { column.getOrNull(it) == null }) return null
        return DayOrder.of(day.map { rows[it].amount }, day.map { column[it]!! }, prev, ends, endFirst)?.map { day[it] }
    }

    /**
     * The statement's closing balance and day (SPEC R150): the closing line or `LEDGERBAL`, on its
     * own day or the newest row's, else in a column the balance of the last row [breaks] walks.
     */
    fun closing(s: Statement): Pair<Money, LocalDate>? {
        val b = s.balances ?: return null
        val rows = s.rows
        val newestDay = rows.maxOfOrNull { it.date }
        b.closing?.let { c -> (b.closingDay ?: newestDay)?.let { return c to it } }
        val column = b.column ?: return null
        if (column.all { it == null }) return null
        val last = walk(rows, column, b.opening, null).path.lastOrNull { column.getOrNull(it) != null } ?: return null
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
    fun sinceLast(d: ProfileData, s: Statement, account: String?): SinceLast? = sinceLast(d, s, account, closing(s))

    /** [sinceLast] from the statement's [closing] balance and day, worked out once when it was read, so the file is not walked again. */
    fun sinceLast(d: ProfileData, s: Statement, account: String?, closing: Pair<Money, LocalDate>?): SinceLast? {
        val name = account ?: return null
        val kept = d.importState.accounts.firstOrNull { it.name == name } ?: return null
        val (closing, day) = closing ?: return null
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
        br.missing - rows.filter { it.addedAt == br.id && (it.include || it.setAside?.complete == true) }.sumOf { it.row.amount }

    /**
     * The import memory with the statement's closing balance kept for [account] (SPEC R150, R151):
     * only when its day is the latest any of the account's statements covered, so an older statement
     * imported afterwards keeps nothing; a header line is kept with an account named by the user,
     * and taken from any other account that had it, so Change re-answers the question for that
     * header line and the next file with it is matched to the account picked.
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
