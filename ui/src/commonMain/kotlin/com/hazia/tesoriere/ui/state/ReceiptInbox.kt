package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptFileFormat
import com.hazia.tesoriere.receipts.ReceiptPickup
import com.hazia.tesoriere.receipts.Refusal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/**
 * What the last scan of the receipt folder found (SPEC R29, R30, R116): the receipts [ready] to
 * review, each file [refused] by name with its reason, whether the folder could be [reachable] at
 * all, and [lastDate], the newest of the waiting receipts' days and of the days of the payments
 * holding a receipt id (owner's standing defaults, 2026-12-03).
 */
data class InboxState(
    val ready: List<ReceiptFile>,
    val refused: List<Pair<String, Refusal>>,
    val reachable: Boolean,
    val lastDate: LocalDate?,
) {
    companion object {
        /** Nothing scanned: no folder, no receipt Profile open, or before the first scan. */
        val NONE = InboxState(emptyList(), emptyList(), reachable = true, lastDate = null)
    }
}

/**
 * The receipts counted on open (SPEC R29 On open): [scan] reads the receipt folder of the open
 * Profile with [ReceiptPickup.scan] and [ReceiptFileFormat.parse], off the calling thread, and sets
 * [waiting] back on the model's scope. The model scans each time it shows the store: on each app
 * open, on return to the app (Android's resume, the desktop window's focus) and after a write, so
 * a folder just chosen or a receipt just recorded is counted. A scan never writes anything, to the
 * folder or to the store (SPEC R27, R30); a Profile other than the receipt Profile scans nothing
 * (SPEC R112).
 */
class ReceiptInbox(private val model: AppModel, private val platform: Platform) {
    private val _waiting = MutableStateFlow(InboxState.NONE)
    val waiting: StateFlow<InboxState> = _waiting.asStateFlow()

    private val started = MutableStateFlow(0)
    private var applied = 0
    private val apply = Mutex()

    /** Scans the open Profile's receipt folder; the newest scan's result is the one kept. */
    fun scan(): Job {
        val ui = model.state.value
        val d = ui.profile
        val app = ui.app
        val mine = started.updateAndGet { it + 1 }
        return model.launch {
            val s = withContext(Dispatchers.IO) { read(app, d) }
            apply.withLock {
                if (mine > applied) {
                    applied = mine
                    _waiting.value = s
                }
            }
        }
    }

    /** What the folder of [d] holds now, read only. */
    private fun read(app: AppState?, d: ProfileData?): InboxState {
        if (app == null || d == null || app.receiptProfileId != d.profileId) return InboxState.NONE
        val ref = d.receiptSettings?.folder ?: return InboxState.NONE
        val recordedLast = d.payments.filter { it.receiptId != null }.maxOfOrNull { it.date }
        val folder = try {
            platform.receiptFolder(ref)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return InboxState(emptyList(), emptyList(), reachable = false, lastDate = recordedLast)
        val found = try {
            ReceiptPickup.scan(app, d, folder, ReceiptFileFormat::parse)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // the folder went, or its permission, while it was listed
            return InboxState(emptyList(), emptyList(), reachable = false, lastDate = recordedLast)
        }
        val last = (found.ready.map { it.date } + listOfNotNull(recordedLast)).maxOrNull()
        return InboxState(found.ready, found.refused, reachable = true, lastDate = last)
    }
}
