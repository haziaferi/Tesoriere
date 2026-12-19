package com.hazia.tesoriere

import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Fixture.recurring
import com.hazia.tesoriere.engine.NewMonth
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.DateMode
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RecurringExpense
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Edits one after the other, on many days and for every cadence, with fixed seeds. */
class RecurringEditRunsTest {

    private fun LocalDate.days(n: Int) = plus(n, DateTimeUnit.DAY)

    private fun draft(r: Random, today: LocalDate, e: RecurringExpense): RecurringExpense {
        val cadence = Cadence.entries.random(r)
        val due = today.days(r.nextInt(0, if (cadence == Cadence.YEARLY) 400 else 45))
        val set = e.copy(
            cadence = cadence, amount = if (r.nextBoolean()) e.amount else r.nextLong(1, 400) * 100,
            dateMode = if (cadence in setOf(Cadence.MONTHLY, Cadence.BIMONTHLY, Cadence.YEARLY)) DateMode.entries.random(r) else null,
            firstDueDate = due, dueDate = due, dueDate2 = null, categoryId = if (r.nextInt(3) == 0) listOf("c1", "c2").random(r) else e.categoryId,
        )
        return if (cadence == Cadence.SEMIMONTHLY) set.copy(dueDate2 = due.days(r.nextInt(5, 14))) else set
    }

    private fun one(d: ProfileData) = d.recurringExpenses.single()

    /** What the rows hold for each day from [today] on, the days that net to nothing left out. */
    private fun ahead(d: ProfileData, today: LocalDate) = d.transactions
        .filter { it.key.startsWith("rec:") && !it.share && it.date >= today }
        .groupBy { it.date }.mapValues { (_, rows) -> rows.sumOf { it.amount } }.filterValues { it != 0L }

    /** The 1sts after [today] up to the next bill. */
    private fun firsts(e: RecurringExpense, today: LocalDate) =
        generateSequence(LocalDate(today.year, today.month.number, 1).plus(1, DateTimeUnit.MONTH)) { it.plus(1, DateTimeUnit.MONTH) }.takeWhile { it <= e.dueDate }.count()

    private fun run(seed: Int, accepts: (Random) -> Boolean, check: (ProfileData, LocalDate) -> Unit) {
        val r = Random(seed); var n = 0
        val ids = { "r${++n}" }
        var today = LocalDate(2026, r.nextInt(1, 13), r.nextInt(1, 29))
        var d = profile(savings = "100,000.00", categories = listOf(category("c1"), category("c2")))
        d = Recurring.create(d, draft(r, today, recurring("e", "${r.nextInt(1, 400)}.00", Cadence.MONTHLY, today)), TestClock(today), ids)
        // every other one as read from a Sci-Fin backup: no creation day, no share marked
        if (seed % 2 == 0) d = d.copy(recurringExpenses = d.recurringExpenses.map { it.copy(createdOn = null) })
        repeat(8) {
            if (r.nextBoolean()) {
                today = today.days(r.nextInt(1, 60))
                d = NewMonth.runCatchUp(d, TestClock(today), ids).first
            }
            val before = d.savingsAmount
            val edited = if (r.nextInt(4) == 0) one(d).copy(amount = r.nextLong(1, 400) * 100) else draft(r, today, one(d))
            val (next, offer) = Recurring.edit(d, edited, TestClock(today), ids)
            assertEquals(before, next.savingsAmount, "seed $seed: an edit moved Savings without asking")
            d = next
            if (offer != null && accepts(r)) {
                d = Recurring.applyReconcile(d, offer, TestClock(today), ids)
                assertEquals(before - offer.delta, d.savingsAmount, "seed $seed")
            }
            check(d, today)
        }
    }

    // SPEC:R62 SPEC:R65 SPEC:R66
    @Test fun `R65 with every difference accepted, the money held is what the due dates from today on need`() {
        for (seed in 1..4000) run(seed, { true }) { d, today ->
            val e = one(d)
            val held = Recurring.reversalAmount(d, e, today)
            if (e.cadence in setOf(Cadence.BIMONTHLY, Cadence.YEARLY)) {
                val left = e.amount - held
                val n = firsts(e, today)
                // a share is rounded up to the cent, so twelve may hold eleven cents over (SPEC R62)
                assertTrue(left >= -11, "seed $seed: $held held for a bill of ${e.amount}")
                assertTrue((e.apportionedShare ?: 0) * n - left.coerceAtLeast(0) in 0..n.toLong() || n == 0, "seed $seed: share ${e.apportionedShare} over $n for $left")
            } else {
                assertTrue(held <= ahead(d, today).values.sum().coerceAtLeast(0), "seed $seed")
            }
            // the same edit again has nothing left to ask
            assertNull(Recurring.edit(d, e.copy(name = "again"), TestClock(today)) { "x" }.second, "seed $seed")
        }
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 whatever is declined, a delete never gives back more than was taken`() {
        for (seed in 1..4000) run(seed, { it.nextBoolean() }) { d, today ->
            val taken = d.transactions.filter { it.key == "rec:e" }.sumOf { it.amount }
            assertEquals(cents("100,000.00") - taken, d.savingsAmount, "seed $seed")
            assertTrue(Recurring.reversalAmount(d, one(d), today) <= maxOf(taken, 0), "seed $seed")
            // no category ends up with more given back than it was charged (SPEC R67)
            for (state in listOf(d, Recurring.delete(d, "e", reverse = true, TestClock(today)) { "back${today}${d.transactions.size}" }))
                for ((id, rows) in state.transactions.filter { it.key == "rec:e" }.groupBy { it.categoryId })
                    assertTrue(rows.sumOf { it.amount } >= 0, "seed $seed: $id below zero")
        }
    }

    // SPEC:R65
    @Test fun `R65 after a change of dates accepted in full, each date from today on holds its amount`() {
        for (seed in 1..4000) {
            val r = Random(seed); var n = 0
            val ids = { "r${++n}" }
            val today = LocalDate(2026, r.nextInt(1, 13), r.nextInt(1, 29))
            var d = profile(savings = "100,000.00", categories = listOf(category("c1"), category("c2")))
            d = Recurring.create(d, draft(r, today, recurring("e", "100.00", Cadence.MONTHLY, today)), TestClock(today), ids)
            repeat(5) {
                val (next, offer) = Recurring.edit(d, draft(r, today, one(d)), TestClock(today), ids)
                val moved = one(d).dueDate != one(next).dueDate || one(d).cadence != one(next).cadence
                d = if (offer == null) next else Recurring.applyReconcile(next, offer, TestClock(today), ids)
                val e = one(d)
                if (!moved || e.cadence in setOf(Cadence.BIMONTHLY, Cadence.YEARLY)) return@repeat
                val due = Recurring.occurrenceDatesInMonth(e, today.year, today.month.number).orEmpty().filter { it >= today }
                assertEquals(due.associateWith { e.amount }, ahead(d, today), "seed $seed")
            }
        }
    }
}
