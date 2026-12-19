package com.hazia.tesoriere

import com.hazia.tesoriere.Fixture.category
import com.hazia.tesoriere.Fixture.profile
import com.hazia.tesoriere.Fixture.recurring
import com.hazia.tesoriere.engine.AccountEditing
import com.hazia.tesoriere.engine.Accounts
import com.hazia.tesoriere.engine.EndedKind
import com.hazia.tesoriere.engine.NewMonth
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.savingsAmount
import com.hazia.tesoriere.model.Account
import com.hazia.tesoriere.model.AccountType
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.DateMode
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RateType
import com.hazia.tesoriere.model.RecurringExpense
import com.hazia.tesoriere.model.StoredLabels
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Ported from Sci-Fin native/shared/src/desktopTest/kotlin/app/scifin/RecurringAuditTest.kt at
 * 2892110. The end-of-term tests run the month cycle (SPEC R70, R72) and give codes where Sci-Fin
 * gave sentences. The three that edit, delete or re-type an Account from its own side came with
 * the Accounts piece (SPEC R87, R94).
 */
class RecurringAuditTest {

    private fun monthly(
        id: String, amount: String, day: Int, due: LocalDate, first: LocalDate = LocalDate(2026, 1, day),
        linked: String? = null, endDate: LocalDate? = null, swept: String? = null,
    ) = recurring(id, amount, Cadence.MONTHLY, first, dueDate = due, endDate = endDate, linkedAccountId = linked, lastSweptMonth = swept)

    private fun world(vararg e: RecurringExpense, accounts: List<Account> = emptyList()) =
        profile(savings = "5,000.00", categories = listOf(category("c1"))).copy(recurringExpenses = e.toList(), accounts = accounts)

    /** [e] with the rows its sweep wrote for [today]'s month. */
    private fun swept(e: RecurringExpense, today: LocalDate) =
        Ids("s").let { ids -> Recurring.sweepOccurrences(world(e), e.id, today, TestClock(today)) { ids.next() }.first }

    private fun loan(id: String, balance: String, linked: String, rateType: RateType) =
        Account(id, Fixture.PROFILE, "Car loan", null, AccountType.LOAN, balance = cents(balance), linkedRecurringExpenseId = linked, rateType = rateType, interestRate = 0.05)

    // ---- an edit is a new plan --------------------------------------------------------------

    private fun semi(due: LocalDate) = recurring("phone", "20.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 15), dueDate = due, dueDate2 = LocalDate(2026, 1, 1))

    // SPEC:R60 SPEC:R61
    @Test fun `R60 a phone bill on the 1st and 15th shows 1 October and 15 September, then 1 and 15 October`() {
        // the live due date is the 15th; the 1st has passed, so its next date is in October
        assertEquals(LocalDate(2026, 10, 1) to LocalDate(2026, 9, 15), Recurring.semimonthlyFields(semi(LocalDate(2026, 9, 15))))
        // once the 15th passes, the first field still shows the 1st
        assertEquals(LocalDate(2026, 10, 1) to LocalDate(2026, 10, 15), Recurring.semimonthlyFields(semi(LocalDate(2026, 10, 1))))
    }

    // SPEC:R60
    @Test fun `R60 the two semimonthly dates 15 and 1 October write back as due 1 October and second date 15 October`() {
        val e = semi(LocalDate(2026, 10, 1))
        val (a, b) = Recurring.semimonthlyFields(e)
        val back = Recurring.withSemimonthlyFields(e, b, a)                 // order on screen does not matter
        assertEquals(LocalDate(2026, 10, 1), back.dueDate)
        assertEquals(LocalDate(2026, 10, 15), back.dueDate2)
        assertEquals(setOf(1, 15), setOf(back.firstDueDate.day, back.dueDate2!!.day))
    }

    // SPEC:R65
    @Test fun `R65 moving the 15th of a bill on the 1st and 15th to the 20th falls due on 1 and 20 November`() {
        val today = LocalDate(2026, 9, 20)
        val e = semi(LocalDate(2026, 10, 1)).copy(lastSweptMonth = "2026-09")
        val (first, _) = Recurring.semimonthlyFields(e)
        val (d, _) = editRecurring(world(e), Recurring.withSemimonthlyFields(e, first, LocalDate(2026, 10, 20)), today)
        val out = d.recurringExpenses.single()
        assertEquals(listOf(LocalDate(2026, 11, 1), LocalDate(2026, 11, 20)), Recurring.occurrenceDatesInMonth(out, 2026, 11))
    }

    // SPEC:R65 SPEC:R61
    @Test fun `R65 a fixed-date rent on the 1st moved to the 15th on 10 September 2026 falls due on 15 November`() {
        val today = LocalDate(2026, 9, 10)
        val e = monthly("rent", "900.00", 1, due = LocalDate(2026, 10, 1), swept = "2026-09")
        val (d, _) = editRecurring(world(e), e.copy(dueDate = LocalDate(2026, 10, 15)), today)
        val out = d.recurringExpenses.single()
        assertEquals(15, out.dueDateAnchorDay)
        assertEquals(listOf(LocalDate(2026, 11, 15)), Recurring.occurrenceDatesInMonth(out, 2026, 11))
        assertEquals(LocalDate(2026, 11, 15), Recurring.nextOccurrenceAfter(out, out.dueDate))
    }

    // SPEC:R65 SPEC:R60
    @Test fun `R65 switching to interval mode sets 30 days, drops the anchor, and 1 October is followed by 31 October`() {
        val today = LocalDate(2026, 9, 10)
        val e = monthly("sub", "10.00", 1, due = LocalDate(2026, 10, 1))
        val (d, _) = editRecurring(world(e), e.copy(dateMode = DateMode.INTERVAL), today)
        val out = d.recurringExpenses.single()
        assertEquals(30, out.intervalDays); assertNull(out.dueDateAnchorDay)
        assertEquals(LocalDate(2026, 10, 31), Recurring.nextOccurrenceAfter(out, LocalDate(2026, 10, 1)))
    }

    // SPEC:R65
    @Test fun `R65 a semimonthly edit of only the second date to the 28th keeps the first due date of 15 January`() {
        val today = LocalDate(2026, 9, 10)
        val e = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 15), dueDate = LocalDate(2026, 9, 15), dueDate2 = LocalDate(2026, 9, 30))
        val (d, _) = editRecurring(world(e), e.copy(dueDate2 = LocalDate(2026, 9, 28)), today)
        assertEquals(LocalDate(2026, 1, 15), d.recurringExpenses.single().firstDueDate)
        assertEquals(listOf(LocalDate(2026, 10, 15), LocalDate(2026, 10, 28)), Recurring.occurrenceDatesInMonth(d.recurringExpenses.single(), 2026, 10))
    }

    // ---- the end of a term -------------------------------------------------------------------

    // SPEC:R72
    @Test fun `R72 a payment ending 15 October 2026 is not finished on 20 October and finishes on 1 November with its closing row`() {
        val ids = Ids()
        val e = monthly("pay", "260.00", 15, due = LocalDate(2026, 10, 15), linked = "loan", endDate = LocalDate(2026, 10, 15), swept = "2026-10")
        val w = world(e, accounts = listOf(loan("loan", "120.00", "pay", RateType.FIXED)))
        val (mid, none) = NewMonth.runCatchUp(w, TestClock(LocalDate(2026, 10, 20))) { ids.next() }
        assertNull(none); assertNull(mid.recurringExpenses.single().finishedAt)
        val (d, s) = NewMonth.runCatchUp(mid, TestClock(LocalDate(2026, 11, 2))) { ids.next() }
        assertEquals(1, s!!.endedNow.size)
        assertEquals(LocalDate(2026, 11, 1), d.recurringExpenses.single().finishedAt)
        assertEquals(1, d.transactions.count { it.payee == StoredLabels.LOAN_FINISHED })
    }

    // SPEC:R72 SPEC:R70
    @Test fun `R72 a 40_00 gym fee ending 15 October 2026, opened on 20 November, sweeps 15 September and 15 October and leaves 4,920_00`() {
        val ids = Ids()
        val e = monthly("gym", "40.00", 15, due = LocalDate(2026, 9, 15), endDate = LocalDate(2026, 10, 15), swept = "2026-08")
        val (d, s) = NewMonth.runCatchUp(world(e), TestClock(LocalDate(2026, 11, 20))) { ids.next() }
        assertEquals(listOf(LocalDate(2026, 9, 15), LocalDate(2026, 10, 15)), d.transactions.filter { it.key == "rec:gym" }.map { it.date })
        assertEquals(cents("4,920.00"), d.savingsAmount)
        assertEquals(EndedKind.ENDED, s!!.endedNow.single().kind)
        assertNotNull(d.recurringExpenses.single().finishedAt)
    }

    // SPEC:R72
    @Test fun `R72 an interest-only Loan of 5,000_00 keeps its balance at the end of its term, with interestOnlyEnded and no closing row`() {
        val ids = Ids()
        val e = monthly("pay", "260.00", 15, due = LocalDate(2026, 8, 15), linked = "loan", endDate = LocalDate(2026, 8, 15), swept = "2026-08")
        val w = world(e, accounts = listOf(loan("loan", "5,000.00", "pay", RateType.INTEREST_ONLY)))
        val (d, s) = NewMonth.runCatchUp(w, TestClock(LocalDate(2026, 9, 1))) { ids.next() }
        assertEquals(EndedKind.INTEREST_ONLY_ENDED, s!!.endedNow.single().kind)
        assertEquals(cents("5,000.00"), d.accounts.single().balance)
        assertEquals(0, d.transactions.count { it.payee == StoredLabels.LOAN_FINISHED })
    }

    // ---- a confirmed difference on a Loan moves the tracked debt too ---------------------------

    // SPEC:R65
    @Test fun `R65 a swept 260_00 Loan payment edited to 300_00 leaves the Loan at 3,960_00 with a -40_00 row on 20 September`() {
        val clock = TestClock(LocalDate(2026, 9, 10)); val ids = Ids()
        val e = monthly("pay", "260.00", 20, due = LocalDate(2026, 9, 20), linked = "loan", swept = "2026-09")
        val w = swept(e, clock.today()).copy(accounts = listOf(loan("loan", "4,000.00", "pay", RateType.VARIABLE)))
        val (edited, r) = editRecurring(w, e.copy(amount = cents("300.00")), clock.today())
        val d = Recurring.applyReconcile(edited, r!!, clock) { ids.next() }
        assertEquals(cents("3,960.00"), d.accounts.single().balance)
        val row = d.transactions.single { it.key == "acct:loan" }
        assertEquals(cents("-40.00"), row.amount); assertEquals(LocalDate(2026, 9, 20), row.date)
        assertNull(row.categoryId)                                          // only the rec: row is filed under the category
    }

    // ---- linked both ways, one way at a time ---------------------------------------------------

    // SPEC:R87
    @Test fun `R87 a Loan linked to a 200_00 payment and linked again to a 250_00 one releases the first, and deleting it keeps the Loan`() {
        val clock = TestClock(LocalDate(2026, 9, 10)); val ids = Ids()
        val x = monthly("x", "200.00", 5, due = LocalDate(2026, 10, 5), linked = "loan")
        val y = monthly("y", "250.00", 20, due = LocalDate(2026, 9, 20))
        val a = loan("loan", "4,000.00", "x", RateType.FIXED)
        var d = AccountEditing.save(world(x, y, accounts = listOf(a)), a.copy(linkedRecurringExpenseId = "y"), clock) { ids.next() }
        assertNull(d.recurringExpenses.first { it.id == "x" }.linkedAccountId)
        assertEquals("loan", d.recurringExpenses.first { it.id == "y" }.linkedAccountId)
        d = Recurring.delete(d, "x", reverse = false, clock) { ids.next() }
        assertEquals(1, d.accounts.size)
    }

    // ---- the return on deletion runs in the same step from the Account's side ------------------

    // SPEC:R87 SPEC:R66
    @Test fun `R87 a Loan whose 260_00 payment swept on 10 September 2026, deleted with the return accepted, leaves Savings at 5,000_00`() {
        val clock = TestClock(LocalDate(2026, 9, 10)); val ids = Ids()
        var w = world(accounts = listOf(loan("loan", "4,000.00", "pay", RateType.FIXED)))
        w = Recurring.create(w, monthly("pay", "260.00", 20, due = LocalDate(2026, 9, 20), first = LocalDate(2026, 9, 20), linked = "loan"), clock) { ids.next() }
        assertEquals(cents("4,740.00"), w.savingsAmount)
        val d = Accounts.deleteCascade(w, "loan", clock, reverse = true) { ids.next() }
        assertTrue(d.accounts.isEmpty()); assertTrue(d.recurringExpenses.isEmpty())
        assertEquals(cents("5,000.00"), d.savingsAmount)
    }

    // SPEC:R94 SPEC:R66
    @Test fun `R94 a Loan changed to a card takes its 260_00 payment with it, the card stays and Savings is 5,000_00`() {
        val clock = TestClock(LocalDate(2026, 9, 10)); val ids = Ids()
        val a = loan("loan", "4,000.00", "pay", RateType.FIXED)
        var w = world(accounts = listOf(a))
        w = Recurring.create(w, monthly("pay", "260.00", 20, due = LocalDate(2026, 9, 20), first = LocalDate(2026, 9, 20), linked = "loan"), clock) { ids.next() }
        val draft = Accounts.retype(a, AccountType.CREDIT)
        assertTrue(Accounts.retypeNeedsCascade(w, draft))
        val d = Accounts.retypeToCreditCascade(w, draft, reverse = true, clock) { ids.next() }
        assertTrue(d.recurringExpenses.isEmpty())
        val out = d.accounts.single()
        assertEquals(AccountType.CREDIT, out.type); assertNull(out.linkedRecurringExpenseId)
        assertEquals(cents("5,000.00"), d.savingsAmount)
    }

    // SPEC:R94 SPEC:R110
    @Test fun `R94 a Loan changed to a card raised to 4,100_00 with no choice changes nothing, and with the correction chosen goes through`() {
        val clock = TestClock(LocalDate(2026, 9, 10)); val ids = Ids()
        val a = loan("loan", "4,000.00", "pay", RateType.FIXED)
        var w = world(accounts = listOf(a))
        w = Recurring.create(w, monthly("pay", "260.00", 20, due = LocalDate(2026, 9, 20), first = LocalDate(2026, 9, 20), linked = "loan"), clock) { ids.next() }
        val draft = Accounts.retype(a, AccountType.CREDIT).copy(balance = cents("4,100.00"))
        assertEquals(w, Accounts.retypeToCreditCascade(w, draft, reverse = true, clock) { ids.next() })
        val d = Accounts.retypeToCreditCascade(w, draft, reverse = true, clock, rise = AccountEditing.BalanceRise.CORRECTION) { ids.next() }
        assertTrue(d.recurringExpenses.isEmpty())
        assertEquals(AccountType.CREDIT to cents("4,100.00"), d.accounts.single().let { it.type to it.balance })
        assertEquals(cents("5,000.00"), d.savingsAmount)
    }

    // SPEC:R65
    @Test fun `R65 a twice-a-month expense with either day moved after this month's sweep keeps the other day and offers nothing back`() {
        val today = LocalDate(2026, 12, 10)
        val entered = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 1), dueDate2 = LocalDate(2026, 1, 15))
        val e = Recurring.derivePlan(entered, today).copy(lastSweptMonth = "2026-12")
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2026, 12, 15)), Recurring.occurrenceDatesInMonth(e, 2026, 12))
        // the 15th to the 20th
        val (a, none) = editRecurring(swept(e, today), e.copy(dueDate = LocalDate(2027, 1, 1), dueDate2 = LocalDate(2026, 12, 20)), today)
        assertNull(none)
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2026, 12, 20)), Recurring.occurrenceDatesInMonth(a.recurringExpenses.single(), 2026, 12))
    }

    // SPEC:R65 SPEC:R70
    @Test fun `R65 an edit keeps the month swept and the end of a term written since the form was opened`() {
        val stored = monthly("gym", "40.00", 15, due = LocalDate(2026, 12, 15), swept = "2026-12").copy(finishedAt = LocalDate(2026, 12, 1))
        val typed = stored.copy(name = "Gym", lastSweptMonth = "2026-11", finishedAt = null)
        val after = editRecurring(world(stored), typed, LocalDate(2026, 12, 10)).first.recurringExpenses.single()
        assertEquals(Triple("Gym", "2026-12", LocalDate(2026, 12, 1)), Triple(after.name, after.lastSweptMonth, after.finishedAt))
    }

    // SPEC:R65
    @Test fun `R65 a rent paid on the 1st is not offered back when its next date moves`() {
        val today = LocalDate(2026, 12, 10)
        val e = monthly("rent", "1,000.00", 1, due = LocalDate(2027, 1, 1), swept = "2026-12")
        assertNull(editRecurring(swept(e, today), e.copy(dueDate = LocalDate(2027, 1, 5)), today).second)
        // on a further date this month, the rent is due again and is asked for
        val again = editRecurring(swept(e, today), e.copy(dueDate = LocalDate(2026, 12, 20)), today).second!!
        assertEquals(cents("1,000.00") to LocalDate(2026, 12, 20), again.delta to again.occurrenceDate)
        // an end date before the date paid gives nothing back either, and a new amount alone still asks
        assertNull(editRecurring(swept(e, today), e.copy(endDate = LocalDate(2026, 11, 30)), today).second)
        assertEquals(cents("200.00"), editRecurring(swept(e, today), e.copy(amount = cents("1,200.00")), today).second!!.delta)
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 the 300_00 of a 15th moved to the 5th on the 10th is offered back once, dated the 15th`() {
        val ids = Ids(); val later = TestClock(LocalDate(2026, 12, 10))
        val draft = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 12, 1), dueDate2 = LocalDate(2026, 12, 15))
        var d = Recurring.advanceDueDates(Recurring.create(world(), draft, TestClock(LocalDate(2026, 12, 1))) { ids.next() }, later.today())
        assertEquals(cents("4,400.00"), d.savingsAmount)
        val (edited, r) = editRecurring(d, Recurring.withSemimonthlyFields(d.recurringExpenses.single(), LocalDate(2027, 1, 1), LocalDate(2027, 1, 5)), later.today())
        assertEquals(cents("-300.00") to LocalDate(2026, 12, 15), r!!.delta to r.occurrenceDate)
        d = Recurring.applyReconcile(edited, r, later) { ids.next() }
        assertEquals(cents("4,700.00"), d.savingsAmount)
        assertEquals(0L, Recurring.reversalAmount(d, d.recurringExpenses.single(), later.today()))
    }

    // SPEC:R65
    @Test fun `R65 a twice-a-month expense in its first month with a paid day moved offers nothing back`() {
        val today = LocalDate(2026, 12, 20)
        val entered = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 12, 15), dueDate2 = LocalDate(2027, 1, 1))
        val e = Recurring.derivePlan(entered, today).copy(lastSweptMonth = "2026-12")
        assertNull(editRecurring(swept(e, today), Recurring.withSemimonthlyFields(e, LocalDate(2027, 1, 1), LocalDate(2027, 1, 10)), today).second)
    }

    // SPEC:R65 SPEC:R62
    @Test fun `R65 a share moves no money for a bill already paid, nor for one the coming months set aside`() {
        val today = LocalDate(2026, 12, 10)
        // the year's bill fell due on 5 December; the next one is moved
        val paid = recurring("y", "1,200.00", Cadence.YEARLY, LocalDate(2025, 12, 5), dueDate = LocalDate(2027, 12, 5), share = "100.00", lastSweptMonth = "2026-12")
        assertNull(editRecurring(swept(paid, today), paid.copy(dueDate = LocalDate(2027, 11, 5)), today).second)
        // a rent paid on the 1st becomes yearly
        val rent = monthly("rent", "1,200.00", 1, due = LocalDate(2027, 1, 1), swept = "2026-12")
        assertNull(editRecurring(swept(rent, today), rent.copy(cadence = Cadence.YEARLY, dueDate = LocalDate(2027, 12, 1)), today).second)
        // one still to pay this month keeps its money when it becomes bimonthly on the same date
        val due = monthly("gas", "80.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12")
        assertNull(editRecurring(swept(due, today), due.copy(cadence = Cadence.BIMONTHLY), today).second)
        // a share held for a bill to come counts toward the monthly date that replaces it
        val held = recurring("i", "600.00", Cadence.YEARLY, LocalDate(2026, 6, 20), dueDate = LocalDate(2027, 6, 20), share = "50.00", lastSweptMonth = "2026-12")
        val r = editRecurring(swept(held, today), held.copy(cadence = Cadence.MONTHLY, dueDate = LocalDate(2026, 12, 20)), today).second!!
        assertEquals(cents("550.00") to LocalDate(2026, 12, 20), r.delta to r.occurrenceDate)
    }

    // SPEC:R65 SPEC:R62 SPEC:R66
    @Test fun `R65 a paid rent made bimonthly and then monthly again, or deleted, gives back nothing that was not set aside`() {
        val today = LocalDate(2026, 12, 10)
        val rent = monthly("rent", "1,200.00", 1, due = LocalDate(2027, 1, 1), swept = "2026-12").copy(createdOn = LocalDate(2026, 1, 1))
        val (two, none) = editRecurring(swept(rent, today), rent.copy(cadence = Cadence.BIMONTHLY, dueDate = LocalDate(2027, 2, 1)), today)
        assertNull(none)
        val b = two.recurringExpenses.single()
        assertEquals(cents("600.00"), b.apportionedShare)
        assertNull(editRecurring(two, b.copy(amount = cents("2,400.00")), today).second)
        assertNull(editRecurring(two, b.copy(cadence = Cadence.MONTHLY, dueDate = LocalDate(2027, 1, 1)), today).second)
        assertEquals(0L, Recurring.reversalAmount(two, b, today))
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R66 rent money returned as the rent becomes yearly does not lower what its shares give back later`() {
        val today = LocalDate(2026, 12, 10); val ids = Ids()
        val rent = monthly("rent", "1,200.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12").copy(createdOn = LocalDate(2026, 1, 1))
        val (yearly, r) = editRecurring(swept(rent, today), rent.copy(cadence = Cadence.YEARLY, dueDate = LocalDate(2027, 12, 1)), today)
        assertEquals(cents("-1,200.00") to LocalDate(2026, 12, 20), r!!.delta to r.occurrenceDate)
        var d = Recurring.applyReconcile(yearly, r, TestClock(today)) { ids.next() }
        assertEquals(0L, Recurring.reversalAmount(d, d.recurringExpenses.single(), today))
        val january = LocalDate(2027, 1, 4)
        d = Recurring.sweepOccurrences(d, "rent", january, TestClock(january)) { ids.next() }.first
        assertEquals(cents("100.00"), Recurring.reversalAmount(d, d.recurringExpenses.single(), january))
    }

    // SPEC:R65
    @Test fun `R65 an expense that never swept this month offers nothing back`() {
        val today = LocalDate(2026, 12, 10); val ids = Ids()
        val d = Recurring.create(world(), recurring("w", "100.00", Cadence.BIWEEKLY, LocalDate(2026, 12, 3)), TestClock(today)) { ids.next() }
        val e = d.recurringExpenses.single()
        assertNull(editRecurring(d, e.copy(dueDate = LocalDate(2027, 1, 20)), today).second)
        assertNull(editRecurring(d, e.copy(amount = cents("120.00")), today).second)
    }

    // ---- what the ledger holds decides, not the plan before ------------------------------------

    private val tenth = LocalDate(2026, 12, 10)

    /** The sweep rows of [d] by day, the days that net to nothing left out. */
    private fun byDay(d: ProfileData) =
        d.transactions.filter { it.key.startsWith("rec:") }.groupBy { it.date }.mapValues { (_, r) -> r.sumOf { it.amount } }.filterValues { it != 0L }

    private fun accept(r: Pair<ProfileData, Recurring.Reconcile?>, today: LocalDate) =
        Ids("a${r.first.transactions.size}").let { ids -> Recurring.applyReconcile(r.first, r.second!!, TestClock(today)) { ids.next() } }

    private fun back(d: ProfileData, day: Int) =
        Recurring.reversalAmount(d, d.recurringExpenses.single(), LocalDate(2026, 12, day))

    /** A 1,200.00 bill due [due], with a 100.00 share set aside on each 1st of [shares]. */
    private fun yearly(due: LocalDate, shares: List<LocalDate>, first: LocalDate = due): ProfileData {
        val e = recurring("y", "1,200.00", Cadence.YEARLY, first, dueDate = due, share = "100.00", lastSweptMonth = "2026-12").copy(createdOn = LocalDate(2025, 1, 1))
        return shares.fold(world(e)) { d, m -> Ids("s$m").let { ids -> Recurring.sweepOccurrences(d, "y", m, TestClock(m)) { ids.next() }.first } }
    }

    private val year = (1..12).map { LocalDate(2026, it, 1) }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 a rent moved from the 25th to the 20th carries its money there without asking, and deleted on the 22nd gives nothing back`() {
        val e = monthly("rent", "1,000.00", 25, due = LocalDate(2026, 12, 25), swept = "2026-12")
        val (d, r) = editRecurring(swept(e, tenth), e.copy(dueDate = LocalDate(2026, 12, 20)), tenth)
        assertNull(r)
        assertEquals(cents("4,000.00"), d.savingsAmount)
        assertEquals(mapOf(LocalDate(2026, 12, 20) to cents("1,000.00")), byDay(d))
        assertEquals(cents("1,000.00"), back(d, 15)); assertEquals(0L, back(d, 22))
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 a 15th and 30th made one 20th offers back the 30th's 300_00, and deleted on the 22nd gives nothing back`() {
        val e = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 15), dueDate = LocalDate(2026, 12, 15), dueDate2 = LocalDate(2026, 1, 30), lastSweptMonth = "2026-12")
        val one = editRecurring(swept(e, tenth), e.copy(cadence = Cadence.MONTHLY, dateMode = DateMode.FIXED_DATE, dueDate = LocalDate(2026, 12, 20), dueDate2 = null), tenth)
        assertEquals(cents("-300.00") to LocalDate(2026, 12, 30), one.second!!.delta to one.second!!.occurrenceDate)
        val d = accept(one, tenth)
        assertEquals(cents("4,700.00"), d.savingsAmount)
        assertEquals(mapOf(LocalDate(2026, 12, 20) to cents("300.00")), byDay(d))
        assertEquals(0L, back(d, 22))
        // declined, the money kept past the 20th is still there to give back
        assertEquals(cents("300.00"), back(one.first, 22))
    }

    // SPEC:R65
    @Test fun `R65 a return declined is neither taken again for a date that comes back nor offered again`() {
        val e = monthly("rent", "1,000.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12")
        val (declined, r) = editRecurring(swept(e, tenth), e.copy(dueDate = LocalDate(2027, 1, 5)), tenth)
        assertEquals(cents("-1,000.00"), r!!.delta)
        val stored = declined.recurringExpenses.single()
        assertNull(editRecurring(declined, stored.copy(dueDate = LocalDate(2027, 1, 7)), tenth).second)
        val (d, none) = editRecurring(declined, stored.copy(dueDate = LocalDate(2026, 12, 28)), tenth)
        assertNull(none)
        assertEquals(mapOf(LocalDate(2026, 12, 28) to cents("1,000.00")), byDay(d))
        assertEquals(cents("4,000.00"), d.savingsAmount)
    }

    // SPEC:R66 SPEC:R61
    @Test fun `R66 a yearly bill moved after it was paid gives back none of the shares that paid it`() {
        val paid = yearly(LocalDate(2027, 12, 5), year, first = LocalDate(2025, 12, 5))
        val (d, none) = editRecurring(paid, paid.recurringExpenses.single().copy(dueDate = LocalDate(2027, 11, 5)), tenth)
        assertNull(none)
        assertEquals(0L, back(d, 10))
        val e = d.recurringExpenses.single()
        // 1,200.00 over the eleven 1sts to November
        assertEquals(cents("109.10"), e.apportionedShare)
        // moved once more, and with January's share taken, only that share comes back
        val again = editRecurring(d, e.copy(dueDate = LocalDate(2027, 10, 5)), tenth).first
        assertEquals(0L, back(again, 10))
        val january = LocalDate(2027, 1, 1)
        val next = Recurring.sweepOccurrences(again, "y", january, TestClock(january)) { "jan" }.first
        assertEquals(cents("120.00"), Recurring.reversalAmount(next, next.recurringExpenses.single(), january))
    }

    // SPEC:R62 SPEC:R65
    @Test fun `R62 a yearly bill moved with its 1,200_00 already set aside asks for nothing more`() {
        val full = yearly(LocalDate(2026, 12, 20), year)
        val (d, none) = editRecurring(full, full.recurringExpenses.single().copy(dueDate = LocalDate(2026, 12, 25)), tenth)
        assertNull(none)
        assertEquals(0L, d.recurringExpenses.single().apportionedShare)
        assertEquals(cents("1,200.00"), back(d, 22)); assertEquals(0L, back(d, 26))
        // the next year starts from nothing again
        assertEquals(cents("100.00"), Recurring.advanceDueDates(d, LocalDate(2026, 12, 26)).recurringExpenses.single().apportionedShare)
        // a month short, only that month is asked for
        val short = yearly(LocalDate(2026, 12, 20), year.drop(1))
        val (_, r) = editRecurring(short, short.recurringExpenses.single().copy(dueDate = LocalDate(2026, 12, 25)), tenth)
        assertEquals(cents("100.00") to tenth, r!!.delta to r.occurrenceDate)
    }

    // SPEC:R62 SPEC:R65
    @Test fun `R62 a share worked out again counts what its bill already holds`() {
        val held = yearly(LocalDate(2027, 6, 20), year.takeLast(6))
        val e = held.recurringExpenses.single()
        // 600.00 held, 600.00 left over the six 1sts to June, or the three to March
        assertEquals(cents("100.00"), editRecurring(held, e.copy(dueDate = LocalDate(2027, 6, 25)), tenth).first.recurringExpenses.single().apportionedShare)
        val (march, none) = editRecurring(held, e.copy(dueDate = LocalDate(2027, 3, 20)), tenth)
        assertNull(none); assertEquals(cents("200.00"), march.recurringExpenses.single().apportionedShare)
        // a higher amount is left to the coming 1sts; a lower one offers back what is over
        val (more, quiet) = editRecurring(held, e.copy(amount = cents("1,800.00")), tenth)
        assertNull(quiet); assertEquals(cents("200.00"), more.recurringExpenses.single().apportionedShare)
        val less = editRecurring(held, e.copy(amount = cents("500.00")), tenth)
        assertEquals(cents("-100.00"), less.second!!.delta)
        assertEquals(cents("500.00"), back(accept(less, tenth), 10))
        // declined, it is not offered again by the next edit
        val kept = less.first
        assertNull(editRecurring(kept, kept.recurringExpenses.single().copy(dueDate = LocalDate(2027, 5, 20)), tenth).second)
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 shares held for a yearly bill pay toward the monthly dates that replace it, and come back once`() {
        val held = yearly(LocalDate(2027, 6, 20), year.takeLast(6))
        val monthly = held.recurringExpenses.single().copy(cadence = Cadence.MONTHLY, dateMode = DateMode.FIXED_DATE)
        val due = editRecurring(held, monthly.copy(dueDate = LocalDate(2026, 12, 20)), tenth)
        assertEquals(cents("600.00"), due.second!!.delta)
        val d = accept(due, tenth)
        assertEquals(cents("3,800.00"), d.savingsAmount)
        assertEquals(cents("1,200.00"), back(d, 10)); assertEquals(0L, back(d, 21))
        val later = editRecurring(held, monthly.copy(dueDate = LocalDate(2027, 1, 20)), tenth)
        assertEquals(cents("-600.00"), later.second!!.delta)
        assertEquals(cents("5,000.00"), accept(later, tenth).savingsAmount)
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 a bill made bimonthly and then moved keeps the money already taken for it`() {
        val e = monthly("gas", "80.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12")
        val (two, none) = editRecurring(swept(e, tenth), e.copy(cadence = Cadence.BIMONTHLY), tenth)
        assertNull(none)
        val (d, quiet) = editRecurring(two, two.recurringExpenses.single().copy(dueDate = LocalDate(2026, 12, 28)), tenth)
        assertNull(quiet)
        assertEquals(cents("4,920.00"), d.savingsAmount)
        assertEquals(cents("80.00"), back(d, 22)); assertEquals(0L, back(d, 29))
    }

    // SPEC:R65 SPEC:R62 SPEC:R66
    @Test fun `R65 a paid yearly bill made monthly by mistake and yearly again counts nothing as set aside`() {
        val paid = yearly(LocalDate(2027, 12, 5), year, first = LocalDate(2025, 12, 5))
        val e = paid.recurringExpenses.single()
        val (month, none) = editRecurring(paid, e.copy(cadence = Cadence.MONTHLY, dateMode = DateMode.FIXED_DATE, dueDate = LocalDate(2027, 1, 5)), tenth)
        assertNull(none)
        val (d, quiet) = editRecurring(month, month.recurringExpenses.single().copy(cadence = Cadence.YEARLY, dueDate = LocalDate(2027, 12, 5)), tenth)
        assertNull(quiet)
        assertEquals(0L, back(d, 10))
        assertEquals(cents("100.00"), d.recurringExpenses.single().apportionedShare)
        assertEquals(paid.savingsAmount, d.savingsAmount)
    }

    // SPEC:R65
    @Test fun `R65 after a difference declined, a new amount is measured against what the month took`() {
        val e = monthly("rent", "1,000.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12")
        fun then(first: String, second: String): Long? {
            val d = editRecurring(swept(e, tenth), e.copy(amount = cents(first)), tenth).first          // declined
            return editRecurring(d, d.recurringExpenses.single().copy(amount = cents(second)), tenth).second?.delta
        }
        assertNull(then("800.00", "1,000.00"))
        assertNull(then("1,200.00", "1,100.00"))
        assertEquals(cents("100.00"), then("800.00", "1,100.00"))
        assertEquals(cents("-100.00"), then("1,200.00", "900.00"))
    }

    // SPEC:R65 SPEC:R62
    @Test fun `R65 a Sci-Fin yearly bill due the 1st, its rows unmarked, counts only the shares since its last bill`() {
        val marked = yearly(LocalDate(2027, 10, 1), year, first = LocalDate(2026, 10, 1))
        val old = marked.copy(
            transactions = marked.transactions.map { it.copy(share = false) },
            recurringExpenses = marked.recurringExpenses.map { it.copy(createdOn = null) },
        )
        val (d, none) = editRecurring(old, old.recurringExpenses.single().copy(dueDate = LocalDate(2027, 10, 15)), tenth)
        assertNull(none)
        assertEquals(cents("200.00"), back(d, 10))
        assertEquals(cents("100.00"), d.recurringExpenses.single().apportionedShare)
        val again = editRecurring(d, d.recurringExpenses.single().copy(dueDate = LocalDate(2027, 10, 20)), tenth).first
        assertEquals(cents("200.00"), back(again, 10))
        assertEquals(old.savingsAmount, again.savingsAmount)
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 a new amount on the 5th and 30th is settled on each date, so a delete on the 10th gives back only the 30th's`() {
        val e = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 1, 5), dueDate = LocalDate(2026, 12, 30), dueDate2 = LocalDate(2026, 1, 30), lastSweptMonth = "2026-12")
        val more = editRecurring(swept(e, tenth), e.copy(amount = cents("350.00")), tenth)
        assertEquals(cents("100.00") to LocalDate(2026, 12, 30), more.second!!.delta to more.second!!.occurrenceDate)
        val d = accept(more, tenth)
        assertEquals(mapOf(LocalDate(2026, 12, 5) to cents("350.00"), LocalDate(2026, 12, 30) to cents("350.00")), byDay(d))
        assertEquals(cents("350.00"), back(d, 10))
    }

    /** What each category was charged by the sweeps of [d], all months together. */
    private fun byCategory(d: ProfileData) =
        d.transactions.filter { it.key.startsWith("rec:") }.groupBy { it.categoryId }.mapValues { (_, r) -> r.sumOf { it.amount } }.filterValues { it != 0L }

    private fun twoCategories(d: ProfileData) = d.copy(categories = listOf(category("c1"), category("c2")))

    // SPEC:R65 SPEC:R66
    @Test fun `R65 a Sci-Fin rent due the 1st and moved on that day comes back once`() {
        val first = LocalDate(2026, 12, 1)
        val e = monthly("rent", "1,000.00", 1, due = first, swept = "2026-12").copy(createdOn = null)
        val (d, none) = editRecurring(swept(e, first), e.copy(dueDate = LocalDate(2026, 12, 5)), first)
        assertNull(none)
        assertEquals(cents("1,000.00"), back(d, 1))
        val later = editRecurring(swept(e, first), e.copy(dueDate = LocalDate(2027, 1, 5)), first)
        assertEquals(cents("-1,000.00"), later.second!!.delta)
        assertEquals(0L, back(accept(later, first), 1))
    }

    // SPEC:R65 SPEC:R66
    @Test fun `R65 Sci-Fin shares marked on a 1st count once on that day`() {
        val first = LocalDate(2026, 12, 1)
        val marked = yearly(LocalDate(2027, 6, 20), year.takeLast(2))
        val old = marked.copy(transactions = marked.transactions.map { it.copy(share = false) }, recurringExpenses = marked.recurringExpenses.map { it.copy(createdOn = null) })
        val (d, none) = editRecurring(old, old.recurringExpenses.single().copy(dueDate = LocalDate(2027, 5, 20)), first)
        assertNull(none)
        assertEquals(cents("200.00"), back(d, 1)); assertEquals(cents("200.00"), back(d, 2))
    }

    // SPEC:R65 SPEC:R66 SPEC:R67
    @Test fun `R67 an edit of both the date and the category leaves the money taken in the category it was taken under`() {
        val e = monthly("rent", "1,000.00", 25, due = LocalDate(2026, 12, 25), swept = "2026-12")
        val (moved, none) = editRecurring(twoCategories(swept(e, tenth)), e.copy(dueDate = LocalDate(2026, 12, 28), categoryId = "c2"), tenth)
        assertNull(none)
        assertEquals(mapOf<String?, Long>("c1" to cents("1,000.00")), byCategory(moved))
        val gone = Recurring.delete(moved, "rent", reverse = true, TestClock(LocalDate(2026, 12, 26))) { "back" }
        assertEquals(emptyMap(), byCategory(gone))

        val paid = twoCategories(yearly(LocalDate(2027, 12, 5), year, first = LocalDate(2025, 12, 5)))
        val y = editRecurring(paid, paid.recurringExpenses.single().copy(dueDate = LocalDate(2027, 11, 5), categoryId = "c2"), tenth).first
        val january = LocalDate(2027, 1, 1)
        val swept = Recurring.sweepOccurrences(y, "y", january, TestClock(january)) { "jan" }.first
        assertEquals(mapOf<String?, Long>("c1" to cents("1,200.00")), byCategory(Recurring.delete(swept, "y", reverse = true, TestClock(january)) { "back" }))
    }

    // SPEC:R65
    @Test fun `R65 a return declined as a rent becomes yearly is not offered again by the next edit`() {
        val e = monthly("rent", "1,000.00", 20, due = LocalDate(2026, 12, 20), swept = "2026-12")
        val (d, r) = editRecurring(swept(e, tenth), e.copy(cadence = Cadence.YEARLY, dueDate = LocalDate(2027, 12, 1)), tenth)
        assertEquals(cents("-1,000.00"), r!!.delta)
        val y = d.recurringExpenses.single()
        assertNull(editRecurring(d, y.copy(cadence = Cadence.MONTHLY, dueDate = LocalDate(2027, 1, 5)), tenth).second)
        assertNull(editRecurring(d, y.copy(amount = cents("400.00")), tenth).second)
    }

    // SPEC:R65 SPEC:R107
    @Test fun `R65 a bimonthly bill moved after two were paid writes each on its own day`() {
        val e = recurring("b", "100.00", Cadence.BIMONTHLY, LocalDate(2026, 10, 5), dueDate = LocalDate(2027, 2, 5), share = "50.00", lastSweptMonth = "2026-12").copy(createdOn = LocalDate(2026, 8, 10))
        val w = (9..12).map { LocalDate(2026, it, 1) }.fold(world(e)) { d, m -> Recurring.sweepOccurrences(d, "b", m, TestClock(m)) { "s$m" }.first }
        val d = editRecurring(w, e.copy(dueDate = LocalDate(2027, 2, 20)), tenth).first
        val bills = d.transactions.filter { !it.share }
        assertEquals(listOf(LocalDate(2026, 10, 5) to cents("100.00"), LocalDate(2026, 12, 5) to cents("100.00")), bills.map { it.date to it.amount })
        assertEquals(0L, back(d, 10))
    }

    // SPEC:R65
    @Test fun `R65 the 26th of a 4th and 26th moved to the 29th, the 4th being next, takes its money along`() {
        val third = LocalDate(2026, 12, 3)
        val e = recurring("s", "300.00", Cadence.SEMIMONTHLY, LocalDate(2026, 10, 26), dueDate = LocalDate(2026, 12, 4), dueDate2 = LocalDate(2026, 11, 4), lastSweptMonth = "2026-12")
        val (d, none) = editRecurring(swept(e, third), Recurring.withSemimonthlyFields(e, LocalDate(2026, 12, 4), LocalDate(2026, 12, 29)), third)
        assertNull(none)
        assertEquals(mapOf(LocalDate(2026, 12, 4) to cents("300.00"), LocalDate(2026, 12, 29) to cents("300.00")), byDay(d))
    }

    // SPEC:R65 SPEC:R67
    @Test fun `R67 a lower amount with a new category returns the difference under the category it was taken under`() {
        val e = monthly("rent", "1,000.00", 25, due = LocalDate(2026, 12, 25), swept = "2026-12")
        val less = editRecurring(twoCategories(swept(e, tenth)), e.copy(amount = cents("800.00"), categoryId = "c2"), tenth)
        assertEquals(mapOf<String?, Long>("c1" to cents("800.00")), byCategory(accept(less, tenth)))
    }
}
