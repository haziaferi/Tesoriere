package com.hazia.tesoriere.statements

import com.hazia.tesoriere.model.Money

/**
 * The order of one day's rows that chains their balances (SPEC R150). Each row is an edge from the
 * balance before it, its balance less its amount, to its balance; an order in which every balance
 * follows from [of]'s start is an Eulerian trail over all the edges, found by Hierholzer's walk once
 * the degrees allow one. An order with exactly one break is a trail through one added edge x→y,
 * x ≠ y, followed by a real row; the degrees leave at most four such x, y. Each end tried costs a
 * degree count, one walk for a full chain and at most 4 × [ROWS_AFTER_JUMP] walks for one break,
 * each linear in the rows; the ends tried are usually one or two, but a next day that closes on
 * itself, or that needs a break itself, offers every balance it passes, and a day with no order is
 * tried against each of them.
 */
internal object DayOrder {

    /**
     * How many rows leaving the balance a jump lands on are tried as the row that breaks, when the
     * day must also end on that balance; rows of the same amount and balance count once. It bounds
     * the work at 16 linear walks per x, y, for a day whose balance leaves one figure in more than
     * 16 different ways.
     */
    private const val ROWS_AFTER_JUMP = 16

    /**
     * The order of the day's rows, indices into [amounts] and [balances] in the file's order, as the
     * owner chose it: a full chain from [start] ending at [end]; one break ending at [end]; a full
     * chain with any end; one break with any end; null when none of these exists, and the day is
     * checked as listed. With no [start] the day may start from any balance, its first row breaking
     * nothing; with no [end] the first and second choices are skipped. At each choice the file's own
     * order is kept when it fits, and each balance's rows are taken in the file's order.
     */
    fun of(amounts: List<Money>, balances: List<Money>, start: Money?, end: Money?): List<Int>? =
        of(amounts, balances, start, listOfNotNull(end))

    /**
     * [of] with several acceptable [ends], the balances a next day can start from, tried in their
     * order at each choice. With [endFirst] false the ends only break a tie, as on the file's last
     * day with no closing line: a full chain with any end then comes before one break ending at one.
     */
    fun of(amounts: List<Money>, balances: List<Money>, start: Money?, ends: List<Money>, endFirst: Boolean = true): List<Int>? {
        if (amounts.isEmpty()) return null
        val g = Graph(amounts, balances, start, ends)
        val listed = amounts.indices.toList()
        val toEnds = if (g.ends.isEmpty()) emptyList() else listOf(true to false, true to true)
        val any = listOf(false to false, false to true)
        val choices = if (endFirst) toEnds + any else toEnds.take(1) + any.take(1) + toEnds.drop(1) + any.drop(1)
        for ((toEnd, oneBreak) in choices) {
            val es: List<Int?> = if (toEnd) g.ends else listOf(null)
            for (e in es) {
                if (g.fits(listed, oneBreak, e)) return listed
                val found = if (oneBreak) g.oneBreak(g.start, e) else g.full(g.start, e)
                if (found != null) return found.toList()
            }
        }
        return null
    }

    private class Graph(amounts: List<Money>, balances: List<Money>, start: Money?, ends: List<Money>) {
        private val ids = HashMap<Money, Int>()
        private fun id(v: Money): Int = ids.getOrPut(v) { ids.size }

        val m = amounts.size
        val tail = IntArray(m) { id(balances[it] - amounts[it]) }
        val head = IntArray(m) { id(balances[it]) }
        val start: Int? = start?.let { id(it) }
        val n = ids.size

        /** The [ends] a row reaches, as only those can end an order. */
        val ends: List<Int> = head.toHashSet().let { reached -> ends.mapNotNull { ids[it] }.filter { it in reached }.distinct() }

        /** Out less in, per balance. */
        private val degree = IntArray(n).also { d -> for (k in 0 until m) { d[tail[k]]++; d[head[k]]-- } }

        /** Each balance's leaving rows in the file's order: [outs] from [outStart][v] to [outStart][v + 1]. */
        private val outStart = IntArray(n + 1).also { o -> for (k in 0 until m) o[tail[k] + 1]++; for (v in 0 until n) o[v + 1] += o[v] }
        private val outs = IntArray(m).also { a -> val at = outStart.copyOf(); for (k in 0 until m) a[at[tail[k]]++] = k }

        /** Whether [order] has no break ([oneBreak] false) or exactly one, and ends at [e] when given. */
        fun fits(order: List<Int>, oneBreak: Boolean, e: Int?): Boolean {
            var breaks = 0
            for (j in order.indices) {
                val k = order[j]
                val before = if (j == 0) start else head[order[j - 1]]
                if (before != null && before != tail[k]) breaks++
            }
            return breaks == (if (oneBreak) 1 else 0) && (e == null || head[order.last()] == e)
        }

        /**
         * The degrees left to explain once the known [s] and [e] are taken out: +1 for a trail's
         * start, -1 for its end. Null when more than [most] units are left.
         */
        private fun rest(s: Int?, e: Int?, most: Int): Pair<List<Int>, List<Int>>? {
            val r = degree.copyOf()
            if (s != null) r[s]--
            if (e != null) r[e]++
            val plus = ArrayList<Int>()
            val minus = ArrayList<Int>()
            for (v in 0 until n) {
                val d = r[v]
                if (d > 0) repeat(d) { plus += v } else if (d < 0) repeat(-d) { minus += v }
                if (plus.size + minus.size > most) return null
            }
            return plus to minus
        }

        /** A full chain from [s] to [e]; either may be free, then the degrees say where. */
        fun full(s: Int?, e: Int?): IntArray? {
            val (plus, minus) = rest(s, e, 2) ?: return null
            val from = s ?: when (plus.size) { 1 -> plus[0]; 0 -> if (e == null) tail[0] else return null; else -> return null }
            val left = if (s == null) plus.drop(1) else plus
            if (left.isNotEmpty()) return null
            val to = e ?: when (minus.size) { 1 -> minus[0]; 0 -> from; else -> return null }
            if (e != null && minus.isNotEmpty()) return null
            return euler(tail, from, to)
        }

        /**
         * An order with exactly one break from [s] to [e], either free. The jump x→y must leave the
         * degrees a trail's: the units left after [s] and [e] are matched to the trail's free start
         * and y (+1) and its free end and x (-1). A free start and x on one balance, or y and a free
         * end, cancel out: then the rows before or after the jump close on themselves apart from the
         * rest (were they joined, a full chain would exist, tried first), so that balance is taken
         * from the rows of the part not joined to the other.
         */
        fun oneBreak(s: Int?, e: Int?): IntArray? {
            val (plus, minus) = rest(s, e, 4) ?: return null
            val tries = ArrayList<IntArray>() // s, e, x, y
            val freeS = s == null
            val freeE = e == null
            val wantPlus = if (freeS) 2 else 1
            val wantMinus = if (freeE) 2 else 1
            fun add(s1: Int, e1: Int, x: Int, y: Int) { if (x != y) tries += intArrayOf(s1, e1, x, y) }
            if (plus.size == wantPlus && minus.size == wantMinus) {
                // y and a free start take the +1s, x and a free end the -1s, each way round
                for (pi in plus.indices) for (mi in minus.indices) add(s ?: plus[1 - pi], e ?: minus[1 - mi], minus[mi], plus[pi])
            }
            val parts = Parts()
            // y and a free end on one balance: the rows after the jump close on it, apart from x's
            if (freeE && plus.size == wantPlus - 1 && minus.size == 1) {
                val x = minus[0]
                parts.apartFrom(x)?.let { y -> add(s ?: plus[0], y, x, y) }
            }
            // a free start and x on one balance: the rows before the jump close on it, apart from y's
            if (freeS && plus.size == 1 && minus.size == wantMinus - 1) {
                val y = plus[0]
                parts.apartFrom(y)?.let { s1 -> add(s1, e ?: minus[0], s1, y) }
            }
            // both: two closed parts, either first
            if (freeS && freeE && plus.isEmpty() && minus.isEmpty()) {
                parts.two()?.let { (a, b) -> add(a, b, a, b); add(b, a, b, a) }
            }
            return pick(tries)
        }

        /** The first in the file's order of the orders [tries] give. */
        private fun pick(tries: List<IntArray>): IntArray? {
            var best: IntArray? = null
            for ((s, e, x, y) in tries) for (o in jump(s, e, x, y)) if (best == null || earlier(o, best)) best = o
            return best
        }

        /**
         * The orders from [s] to [e] that jump once from [x] to [y]. The jump must be followed by a
         * row; when [y] is also the end, the walk could leave it last, so instead each row leaving
         * [y] (up to [ROWS_AFTER_JUMP]) is tried as the one that breaks, its start moved to [x].
         */
        private fun jump(s: Int, e: Int, x: Int, y: Int): List<IntArray> {
            if (y != e) {
                val o = euler(tail, s, e, x, y) ?: return emptyList()
                return listOf(o.filter { it < m }.toIntArray())
            }
            val out = ArrayList<IntArray>()
            val heads = HashSet<Int>()
            for (j in outStart[y] until outStart[y + 1]) {
                val r = outs[j]
                if (!heads.add(head[r])) continue
                if (heads.size > ROWS_AFTER_JUMP) break
                val moved = tail.copyOf().also { it[r] = x }
                euler(moved, s, e)?.let { out += it }
            }
            return out
        }

        private fun earlier(a: IntArray, b: IntArray): Boolean {
            for (i in a.indices) if (a[i] != b[i]) return a[i] < b[i]
            return false
        }

        /**
         * Hierholzer's walk from [s] over the rows with starts [tails], plus one edge [x]→[y] when
         * given, each balance's rows taken in the file's order and the added edge last, so a file
         * whose own order chains is walked as listed. Null unless the result uses every edge, chains
         * and ends at [e].
         */
        private fun euler(tails: IntArray, s: Int, e: Int, x: Int = -1, y: Int = -1): IntArray? {
            val total = if (x >= 0) m + 1 else m
            fun from(k: Int) = if (k == m) x else tails[k]
            fun to(k: Int) = if (k == m) y else head[k]
            val first = IntArray(n + 1)
            for (k in 0 until total) first[from(k) + 1]++
            for (v in 0 until n) first[v + 1] += first[v]
            val adj = IntArray(total)
            val next = first.copyOf()
            for (k in 0 until total) adj[next[from(k)]++] = k
            val ptr = first.copyOf()
            val stackV = IntArray(total + 1)
            val stackE = IntArray(total + 1)
            var top = 0
            stackV[0] = s; stackE[0] = -1; top = 1
            val path = IntArray(total)
            var k = total
            while (top > 0) {
                val v = stackV[top - 1]
                if (ptr[v] < first[v + 1]) {
                    val edge = adj[ptr[v]++]
                    stackV[top] = to(edge); stackE[top] = edge; top++
                } else {
                    top--
                    val edge = stackE[top]
                    if (edge >= 0) { if (k == 0) return null; path[--k] = edge }
                }
            }
            if (k != 0) return null
            var at = s
            for (edge in path) { if (from(edge) != at) return null; at = to(edge) }
            return if (at == e) path else null
        }

        /** The day's rows split into the parts joined by shared balances, each named by the start of its first row in the file. */
        private inner class Parts {
            private val parent = IntArray(n) { it }
            private fun find(v: Int): Int { var a = v; while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }; return a }
            private val firsts: List<Int>

            init {
                for (k in 0 until m) { val a = find(tail[k]); val b = find(head[k]); if (a != b) parent[a] = b }
                val seen = HashSet<Int>()
                firsts = (0 until m).filter { seen.add(find(tail[it])) }.map { tail[it] }
            }

            /** The one part not joined to [v], by its first row's start; null unless exactly one. */
            fun apartFrom(v: Int): Int? = firsts.filter { find(it) != find(v) }.singleOrNull()

            /** Exactly two parts, by their first rows' starts. */
            fun two(): Pair<Int, Int>? = if (firsts.size == 2) firsts[0] to firsts[1] else null
        }
    }
}
