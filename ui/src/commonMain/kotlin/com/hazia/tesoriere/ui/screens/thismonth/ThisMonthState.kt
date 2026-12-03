package com.hazia.tesoriere.ui.screens.thismonth

import com.hazia.tesoriere.engine.Categories
import com.hazia.tesoriere.engine.Reports
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.receipts.Refusal
import com.hazia.tesoriere.ui.state.InboxState
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.screens.ledger.LedgerLine
import com.hazia.tesoriere.ui.screens.ledger.ledgerLines
import kotlinx.datetime.LocalDate

/** A category's month as the screens show it: its name as the user typed it, spent against plan (SPEC R25, R59). */
data class CategoryLine(val id: String, val name: String, val spent: Money, val planned: Money)

/**
 * This month's receipts row (SPEC R16 Receipts on This month, R28, R29, R30, R112; the fourth set
 * of mockups): none while another Profile holds the receipt folder; Choose while no folder is
 * chosen; Choose again while the folder is gone or no longer allowed; otherwise the receipts
 * waiting, the last one's day, and the files not taken.
 */
sealed interface ReceiptsRow {
    data object Hidden : ReceiptsRow

    /** The folder not scanned yet, or the last scan made for another Profile or folder: no count (Task 15 review, L5). */
    data object NotScanned : ReceiptsRow
    data object NoFolder : ReceiptsRow

    /** The folder, named as the device names it, cannot be reached (SPEC R30). */
    data class Unreachable(val folder: String) : ReceiptsRow

    data class Counted(val waiting: Int, val last: LocalDate?, val refused: Int) : ReceiptsRow
}

/**
 * The receipts row of [d] from the last scan, [inbox]; a scan not made yet, or made for another
 * Profile or folder, counts nothing. The folder is named as the scan named it.
 */
fun receiptsRow(d: ProfileData, app: AppState?, inbox: InboxState): ReceiptsRow {
    if (app != null && !Receipts.offersFolder(app, d.profileId)) return ReceiptsRow.Hidden
    val folder = d.receiptSettings?.folder?.takeIf { app?.receiptProfileId == d.profileId } ?: return ReceiptsRow.NoFolder
    if (!inbox.scanned || inbox.profileId != d.profileId || inbox.folder != folder) return ReceiptsRow.NotScanned
    if (!inbox.reachable) return ReceiptsRow.Unreachable(inbox.folderName ?: folder)
    return ReceiptsRow.Counted(inbox.ready.size, inbox.lastDate, inbox.refused.size)
}

/** Why a file was not taken, as the `receipts-refused` mockup words it (SPEC R30). */
fun refusalText(r: Refusal, w: Strings): String = when (r) {
    is Refusal.NewerFormat -> w.needsNewerFormat(r.version)
    is Refusal.OtherCurrency -> w.inCurrency(r.file, r.profile)
    Refusal.Unreadable -> w.cannotBeRead
}

/**
 * This month (SPEC R16, mockup `this-month`): Savings with what is held in goals and how long it
 * lasts (R98), the receipts waiting and the last bank statement, the month's spent against plan,
 * and on the PC the latest entries.
 */
data class ThisMonthState(
    val month: String,
    val savings: Money?,
    val heldInGoals: Money,
    val goalCount: Int,
    val coverageDays: Int?,
    val receipts: ReceiptsRow,
    /** The month of the last bank row recorded (SPEC R26), null while none is. */
    val lastStatementMonth: String?,
    val spentTotal: Money,
    val plannedTotal: Money,
    val categories: List<CategoryLine>,
    val recent: List<LedgerLine>,
)

/** This month's state for [today]; [receipts] comes from the receipt folder (SPEC R29). */
fun thisMonthState(d: ProfileData, receipts: ReceiptsRow, today: LocalDate): ThisMonthState {
    val ym = today.ymKey()
    val names = d.categories.associate { it.id to it.name }
    val cats = Categories.month(d, ym).map { CategoryLine(it.categoryId, names.getValue(it.categoryId), it.spent, it.planned) }
    val holding = d.goals.filter { it.saved > 0 }
    return ThisMonthState(
        month = ym,
        savings = d.savings.amount,
        heldInGoals = holding.sumOf { it.saved },
        goalCount = holding.size,
        coverageDays = Reports.coverageDaysOrNull(d, today),
        receipts = receipts,
        lastStatementMonth = d.payments.filter { it.bankKeys != null }.maxOfOrNull { it.date }?.ymKey(),
        spentTotal = cats.sumOf { it.spent },
        plannedTotal = cats.sumOf { it.planned },
        categories = cats,
        recent = ledgerLines(d, ym).take(4),
    )
}
