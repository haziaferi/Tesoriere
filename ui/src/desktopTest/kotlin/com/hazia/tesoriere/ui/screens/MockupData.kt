@file:OptIn(ExperimentalTime::class)

package com.hazia.tesoriere.ui.screens

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.GoalMode
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.Transaction
import com.hazia.tesoriere.payments.BankKeys
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentSource
import kotlinx.datetime.LocalDate
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The mockups' sample Profile (design/mockups/make_mockups.py), made up: Savings 4,820.00, the six
 * categories with December's spent against plan, two goals, three recurring expenses, and the
 * ledger's entries of December 2026, read on 12 December.
 */
object MockupData {
    val today = LocalDate(2026, 12, 12)
    private val at = Instant.parse("2026-12-12T10:00:00Z")

    private fun day(n: Int) = LocalDate(2026, 12, n)

    fun pay(id: String, date: LocalDate, total: String, payee: String, vararg parts: Part, receipt: String? = null, bank: Boolean = false) =
        Payment(id, Fixture.PROFILE, date, at, cents(total), PaymentSource.Savings, payee, parts.toList(),
            receiptId = receipt, bankKeys = if (bank) BankKeys(null, "syn:$id") else null)

    val categories = listOf(
        Fixture.category("groceries", "Groceries", "300.00"), Fixture.category("household", "Household", "80.00"),
        Fixture.category("eating", "Eating out", "50.00"), Fixture.category("transport", "Transport", "60.00"),
        Fixture.category("health", "Health", "40.00"), Fixture.category("gifts", "Gifts", "30.00"),
    )

    /** December's payments: spent 212.40, 96.10, 58.50, 41.00, 12.00 and 0.00 against plan, 420.00 of 560.00 in all. */
    val payments = listOf(
        pay("coop", day(12), "48.70", "Coop · Via Roma", Part("groceries", cents("43.35")), Part("household", cents("5.35")), receipt = "r-1"),
        pay("ikea", day(11), "90.75", "Ikea San Giuliano", Part("household", cents("70.75")), Part(null, cents("20.00"))),
        pay("gino", day(10), "42.00", "Trattoria Da Gino", Part("eating", cents("42.00"))),
        pay("esse", day(9), "38.20", "Esselunga", Part("groceries", cents("38.60")), Part("groceries", cents("-0.40"), difference = true), receipt = "r-2", bank = true),
        pay("bar", day(8), "16.50", "Bar Centrale", Part("eating", cents("16.50"))),
        pay("atm", day(7), "41.00", "ATM Milano", Part("transport", cents("41.00"))),
        pay("farm", day(6), "12.00", "Farmacia Centrale", Part("health", cents("12.00"))),
        pay("market", day(2), "130.85", "Mercato", Part("groceries", cents("130.85"))),
        pay("brico", day(1), "20.00", "Brico", Part("household", cents("20.00"))),
    )

    /**
     * September to November, 8,435.00 out of Savings in all: with Savings at 4,820.00 over those
     * 91 days, Savings covers about 52 days (SPEC R98), as the mockups say.
     */
    val earlier = listOf(
        pay("sep", LocalDate(2026, 9, 1), "2,811.66", "Studio Rossi", Part(null, cents("2,811.66"))),
        pay("oct", LocalDate(2026, 10, 1), "2,811.67", "Studio Rossi", Part(null, cents("2,811.67"))),
        pay("nov", LocalDate(2026, 11, 1), "2,811.67", "Studio Rossi", Part(null, cents("2,811.67"))),
    )

    val profile: ProfileData = Fixture.profile(
        savings = "4,820.00",
        categories = categories,
        goals = listOf(
            Fixture.goal("holiday", "Holiday", saved = "400.00", target = "1,200.00").copy(targetDate = LocalDate(2027, 8, 1), mode = GoalMode.DATE),
            Fixture.goal("laptop", "New laptop", saved = "210.00", target = "900.00").copy(monthly = cents("60.00"), mode = GoalMode.AMOUNT),
        ),
    ).copy(
        payments = payments + earlier,
        recurringExpenses = listOf(
            Fixture.recurring("rent", "650.00", Cadence.MONTHLY, LocalDate(2026, 1, 1), LocalDate(2027, 1, 1), name = "Rent", categoryId = "household"),
            Fixture.recurring("phone", "12.00", Cadence.MONTHLY, LocalDate(2026, 1, 18), day(18), name = "Phone", categoryId = "household"),
            Fixture.recurring("car", "462.00", Cadence.YEARLY, LocalDate(2026, 3, 3), LocalDate(2027, 3, 3), name = "Car insurance",
                categoryId = "transport", share = "38.50"),
        ),
        transactions = listOf(
            Transaction("acme", Fixture.PROFILE, day(5), at, "Acme Srl", cents("1,850.00"), "savings", "Savings", isIncome = true),
            Transaction("to-holiday", Fixture.PROFILE, day(12), at, null, cents("100.00"), "goal:holiday", "Holiday"),
        ),
    ).let { it.copy(settings = it.settings.copy(lastMonthProcessed = "2026-12")) }
}
