package com.hazia.tesoriere.statements

import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.Money
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * The order of one day's rows (SPEC R150): checked against every permutation on small random days,
 * and timed on a day of 2,000 rows. The figures are made up.
 */
class DayOrderTest {

    /** The breaks of [order]: a row whose balance is not the one before it plus its amount; with no [start] the first row has none before it. */
    private fun breaksOf(order: List<Int>, amounts: List<Money>, balances: List<Money>, start: Money?): Int {
        var prev = start
        var n = 0
        for (i in order) {
            if (prev != null && prev + amounts[i] != balances[i]) n++
            prev = balances[i]
        }
        return n
    }

    /**
     * Which of the owner's choices [order] is: 1 a full chain ending at [end], 2 one break ending at
     * it, 3 a full chain with any end, 4 one break with any end, 5 none of these.
     */
    private fun rank(order: List<Int>, amounts: List<Money>, balances: List<Money>, start: Money?, end: Money?): Int {
        val b = breaksOf(order, amounts, balances, start)
        val atEnd = end != null && balances[order.last()] == end
        return when {
            b == 0 && atEnd -> 1
            b == 1 && atEnd -> 2
            b == 0 -> 3
            b == 1 -> 4
            else -> 5
        }
    }

    private fun bestByBruteForce(amounts: List<Money>, balances: List<Money>, start: Money?, end: Money?): Int {
        val n = amounts.size
        val used = BooleanArray(n)
        val order = ArrayList<Int>(n)
        var best = 5
        fun go() {
            if (order.size == n) { best = minOf(best, rank(order, amounts, balances, start, end)); return }
            for (i in 0 until n) if (!used[i]) {
                used[i] = true; order += i
                go()
                order.removeAt(order.size - 1); used[i] = false
            }
        }
        go()
        return best
    }

    // SPEC:R150
    @Test
    fun `on 4,000 random days of up to 7 rows the order found is the best any permutation gives, and the listed one when it is as good`() {
        val rng = Random(7)
        val steps = listOf(-20L, -10L, -5L, 5L, 10L, 20L, -50L, 50L)
        val seen = IntArray(6)
        repeat(4000) { trial ->
            val n = rng.nextInt(1, 8)
            var b = 100L
            val rows = ArrayList<Pair<Money, Money>>()
            repeat(n) { val a = steps[rng.nextInt(steps.size)]; b += a; rows += a to b }
            val trueEnd = b
            rows.shuffle(rng)
            // a missing row: one dropped, the others' balances kept
            if (rows.size > 1 && rng.nextBoolean()) rows.removeAt(rng.nextInt(rows.size))
            // a wrong balance now and then
            if (rng.nextInt(5) == 0) { val i = rng.nextInt(rows.size); rows[i] = rows[i].first to rows[i].second + listOf(-5L, 5L)[rng.nextInt(2)] }
            val start: Money? = if (rng.nextInt(4) == 0) null else 100L
            val end: Money? = when (rng.nextInt(3)) { 0 -> trueEnd; 1 -> null; else -> 100L + 5L * rng.nextInt(-4, 5) }
            val amounts = rows.map { it.first }
            val balances = rows.map { it.second }
            val best = bestByBruteForce(amounts, balances, start, end)
            seen[best]++
            val found = DayOrder.of(amounts, balances, start, end)
            val what = "trial $trial: rows $rows from $start to $end"
            if (best == 5) {
                assertNull(found, what)
            } else {
                requireNotNull(found) { "$what: none found, best $best" }
                assertEquals(amounts.indices.toList(), found.sorted(), "$what: not a permutation, $found")
                assertEquals(best, rank(found, amounts, balances, start, end), "$what: $found")
                if (rank(amounts.indices.toList(), amounts, balances, start, end) == best) assertEquals(amounts.indices.toList(), found, what)
                assertEquals(found, DayOrder.of(amounts, balances, start, end), "$what: not deterministic")
            }
        }
        // every choice is met often enough to mean something
        println("days by best choice 1..5: ${seen.drop(1)}")
        for (r in 1..5) assertTrue(seen[r] >= 100, "choice $r met ${seen[r]} times: ${seen.toList()}")
    }

    private val fifth = LocalDate(2026, 3, 5)

    /** A day of [n] rows of single amounts whose balance keeps passing the same figures, shuffled; the true order's end and amounts with it. */
    private fun bigDay(n: Int, seed: Int): Triple<List<Pair<Money, Money>>, Money, Random> {
        val rng = Random(seed)
        var b = cents("1000.00")
        val rows = ArrayList<Pair<Money, Money>>()
        repeat(n) {
            // a walk held between 950.00 and 1,050.00, so the balance passes each figure many times
            val up = if (b <= cents("950.00")) true else if (b >= cents("1050.00")) false else rng.nextBoolean()
            val a = (if (up) 1 else -1) * listOf(cents("5.00"), cents("10.00"), cents("20.00"))[rng.nextInt(3)]
            b += a
            rows += a to b
        }
        return Triple(rows, b, rng)
    }

    private fun statement(day: List<Pair<Money, Money>>, next: Pair<Money, Money>? = null): Statement {
        val rows = day.mapIndexed { i, (a, _) -> BankRow(fifth, a, "RIGA $i", null) } +
            listOfNotNull(next?.let { BankRow(LocalDate(2026, 3, 6), it.first, "ATM MILANO", null) })
        val column: List<Money?> = day.map { it.second } + listOfNotNull(next?.second)
        return Statement(rows, StatementBalances(opening = cents("1000.00"), column = column))
    }

    // SPEC:R150
    @Test
    fun `a day of 2,000 rows listed out of order checks clean, and with one row left out breaks once by its amount, each in little time`() {
        val (rows, end, rng) = bigDay(2000, 11)
        val shuffled = rows.shuffled(rng)
        var mark = TimeSource.Monotonic.markNow()
        val clean = statement(shuffled)
        assertTrue(Balances.breaks(clean).isEmpty())
        assertEquals(end to fifth, Balances.closing(clean))
        val fullTook = mark.elapsedNow()
        assertTrue(fullTook < Duration.parse("5s"), "full chain took $fullTook")

        // the row at 1,000 left out of the file, and the next day's row starting where the true order ends
        val missing = rows[1000]
        val gap = (rows.subList(0, 1000) + rows.subList(1001, rows.size)).shuffled(rng)
        mark = TimeSource.Monotonic.markNow()
        val b = Balances.breaks(statement(gap, -cents("1.00") to end - cents("1.00"))).single()
        val oneTook = mark.elapsedNow()
        assertTrue(oneTook < Duration.parse("5s"), "one break took $oneTook")
        assertEquals(missing.first, b.missing)
        assertTrue(b.row.description.startsWith("RIGA "))
        println("2,000 rows: full chain $fullTook, one break $oneTook")
    }

    // SPEC:R150
    @Test
    fun `on the file's last day with no closing line, 2,000 rows with one left out break once by its amount, ending at the last row listed`() {
        for (seed in 1..6) {
            val (rows, end, rng) = bigDay(2000, seed)
            val missing = rows[1000]
            // the bank's latest row listed last, the others in any order, and no row after the day
            val gap = (rows.subList(0, 1000) + rows.subList(1001, rows.size - 1)).shuffled(rng) + rows.last()
            val mark = TimeSource.Monotonic.markNow()
            val s = statement(gap)
            val b = Balances.breaks(s).single()
            val took = mark.elapsedNow()
            assertTrue(took < Duration.parse("5s"), "seed $seed took $took")
            assertEquals(missing.first, b.missing, "seed $seed")
            assertEquals(end to fifth, Balances.closing(s), "seed $seed")
        }
    }

    /** One day's rows of a file: its day of March, amount and balance. */
    private data class Line(val day: Int, val amount: Money, val balance: Money)

    /** The fewest breaks any order of each day's rows gives, walked as [Balances.breaks] walks, the closing line's included. */
    private fun fewestBreaks(lines: List<Line>, opening: Money?, closing: Money?): Int {
        val days = lines.indices.groupBy { lines[it].day }.toSortedMap().values.toList()
        var best = Int.MAX_VALUE
        fun go(d: Int, prev: Money?, acc: Int) {
            if (acc >= best) return
            if (d == days.size) {
                best = minOf(best, acc + if (closing != null && prev != null && prev != closing) 1 else 0)
                return
            }
            val day = days[d]
            val used = BooleanArray(day.size)
            fun perm(k: Int, p: Money?, n: Int) {
                if (n >= best) return
                if (k == day.size) { go(d + 1, p, n); return }
                for (j in day.indices) if (!used[j]) {
                    val l = lines[day[j]]
                    used[j] = true
                    perm(k + 1, l.balance, n + if (p != null && p + l.amount != l.balance) 1 else 0)
                    used[j] = false
                }
            }
            perm(0, prev, acc)
        }
        go(0, opening, 0)
        return best
    }

    // SPEC:R150
    @Test
    fun `on 3,000 random files of 2 or 3 days of up to 4 rows from seed 17, the walk never shows more or fewer breaks than the fewest any order of each day gives`() {
        // where a day ends is worked out from where the next day can start, not by trying every order of both, so this is
        // not proven for every file; of 100,000 files from seeds 1 to 10, none shows a break more than the fewest
        assertEquals(0, moreBreaksThanFewest(17, 3000), "files with more breaks than the fewest")
    }

    /** Of [trials] random files from [seed], how many the walk shows with more breaks than [fewestBreaks]. */
    private fun moreBreaksThanFewest(seed: Int, trials: Int): Int {
        val rng = Random(seed)
        val steps = listOf(-20L, -10L, -5L, 5L, 10L, 20L)
        var worse = 0
        repeat(trials) { trial ->
            var b = 100L
            val lines = ArrayList<Line>()
            for (d in 1..rng.nextInt(2, 4)) {
                val day = ArrayList<Line>()
                repeat(rng.nextInt(1, 5)) { val a = steps[rng.nextInt(steps.size)]; b += a; day += Line(d, a, b) }
                day.shuffle(rng)
                lines += day
            }
            // a missing row now and then, the others' balances kept
            if (lines.size > 2 && rng.nextBoolean()) lines.removeAt(rng.nextInt(lines.size))
            val opening: Money? = if (rng.nextBoolean()) 100L else null
            val closing: Money? = if (rng.nextInt(3) == 0) b else null
            val s = Statement(lines.map { BankRow(LocalDate(2026, 3, it.day), it.amount, "RIGA", null) },
                StatementBalances(opening = opening, closing = closing, column = lines.map { it.balance }))
            val got = Balances.breaks(s).size
            val best = fewestBreaks(lines, opening, closing)
            assertTrue(got >= best, "trial $trial: $got below the brute force's $best")
            assertEquals(got, Balances.breaks(s).size, "trial $trial: not deterministic")
            if (got > best) {
                worse++
                println("more breaks than needed, trial $trial: $lines from $opening to $closing: $got, fewest $best")
            }
        }
        println("seed $seed: files with more breaks than the fewest: $worse of $trials")
        return worse
    }
}
