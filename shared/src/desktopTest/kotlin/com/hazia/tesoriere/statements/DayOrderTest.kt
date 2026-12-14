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
}
