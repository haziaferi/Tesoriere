package com.hazia.tesoriere.ui.screens.statement

import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.Savings
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.RowView
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.state.settled
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

/**
 * The statement tests' made-up data (SPEC R26, R37-R40, R118, R119): the mockups' December
 * statement and its three receipts, in a store whose Profile p-1 is the receipt Profile, with
 * Savings at 1,000.00 and four categories. Every store, line and figure is invented.
 */
object StatementFixture {
    val today = LocalDate(2026, 12, 14)
    private fun day(n: Int) = LocalDate(2026, 12, n)

    val categories = listOf(
        Fixture.category("groceries", "Groceries", "300.00"), Fixture.category("household", "Household", "80.00"),
        Fixture.category("health", "Health", "40.00"), Fixture.category("transport", "Transport", "60.00"),
    )

    /** The mockups' statement: the three receipts' rows, ATM's and a transfer in. */
    const val CSV = """Date,Description,Amount
14/12/2026,COOP VIA ROMA 0412,-48.70
10/12/2026,ESSELUNGA MI 22,-38.20
09/12/2026,FARMACIA CENTRALE,-12.00
07/12/2026,ATM MILANO,-39.00
05/12/2026,BONIFICO DA M. ROSSI,40.00
"""

    fun statement(text: String = CSV, name: String = "movimenti-dicembre.csv") = OpenedFile(name, text.encodeToByteArray())

    /** Coop of 12 December: Groceries 43.35 and Household 5.35, 48.70 in all. */
    val coop: ReceiptFile = receipt(
        "rc-coop", "Coop · Via Roma", day(12),
        line("Milk", "1.29", "ch-groc", "Groceries"), line("Parmesan", "42.06", "ch-groc", "Groceries"),
        line("Bin bags", "5.35", "ch-home", "Household"),
    )

    /** Esselunga of 9 December, 38.60, all Groceries: its row is 38.20. */
    val esselunga: ReceiptFile = receipt("rc-esse", "Esselunga", day(9), line("Bread", "10.00", "ch-groc", "Groceries"), line("Oil", "28.60", "ch-groc", "Groceries"))

    /** Farmacia Centrale of 9 December, 12.00 of Health. */
    val farmacia: ReceiptFile = receipt("rc-farm", "Farmacia Centrale", day(9), line("Plasters", "4.50", "ch-health", "Health"), line("Ibuprofen", "7.50", "ch-health", "Health"))

    /** [f] recorded as its own payment [id] (SPEC R115), as its review's Record does. */
    fun recorded(f: ReceiptFile, id: String): (com.hazia.tesoriere.model.AppState, ProfileData, TestClock) -> ProfileData =
        { app, d, clock -> Receipts.confirm(app, d, Receipts.open(d, f), clock, id) }

    /**
     * A fresh store with p-1 as the receipt Profile, the categories and Savings at 1,000.00, [seed]
     * applied, and the app's model open on it.
     */
    fun withModel(
        seed: List<(com.hazia.tesoriere.model.AppState, ProfileData, TestClock) -> ProfileData> = emptyList(),
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
        failing: () -> Boolean = { false },
        block: suspend CoroutineScope.(AppModel, ProfileRepository) -> Unit,
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val (repo, clock) = freshStore(today)
            repo.createProfile("Main", "p-1")
            repo.updateWithApp("p-1") { app, d ->
                Receipts.chooseFolder(app, d.copy(categories = categories, savings = Savings("p-1", cents("1,000.00"))), "no-such-folder")
            }
            for (s in seed) repo.updateWithApp("p-1") { app, d -> app to s(app, d, clock) }
            var n = 0
            val model = AppModel(repo, clock, { if (failing()) error("disk full") else "m-${++n}" }, TestPlatform(), scope)
            model.settled { it.profile != null }
            scope.block(model, repo)
        } finally {
            scope.cancel()
        }
    }

    /** The statement read, as the app reads it before it shows the review. */
    suspend fun AppModel.read(file: OpenedFile = statement(), waiting: List<ReceiptFile> = emptyList()): StatementModel =
        StatementModel(file, this, waiting = { waiting }).also { it.read() }

    /** The key of the row whose text starts with [text]. */
    fun StatementModel.key(text: String): String = view()!!.rows.first { it.row.description.startsWith(text) }.key

    fun StatementModel.row(text: String): RowView = view()!!.rows.first { it.row.description.startsWith(text) }
}
