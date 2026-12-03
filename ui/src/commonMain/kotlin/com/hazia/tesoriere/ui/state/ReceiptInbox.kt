package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptFileFormat
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.receipts.ReceiptPickup
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.receipts.Refusal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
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
    /** False until a scan has been made: This month then shows no count (Task 15 review, L5). */
    val scanned: Boolean = true,
    /** The Profile and the folder reference this state was made for; another reads as not scanned. */
    val profileId: String? = null,
    val folder: String? = null,
    /** [folder] as the device names it, worked out once, at the scan (Task 15 review, L6). */
    val folderName: String? = null,
) {
    companion object {
        /** Nothing to scan: no folder, or no receipt Profile open. */
        val NONE = InboxState(emptyList(), emptyList(), reachable = true, lastDate = null)

        /** Before the first scan. */
        val NOT_SCANNED = InboxState(emptyList(), emptyList(), reachable = true, lastDate = null, scanned = false)
    }
}

/**
 * The receipts counted on open (SPEC R29 On open): [scan] reads the receipt folder of the open
 * Profile with [ReceiptPickup.scan] and [ReceiptFileFormat.parse], off the calling thread, and sets
 * [waiting] back on the model's scope. The model asks for a full scan on each app open, on return
 * to the app (Android's resume, the desktop window's focus) and when the folder or the Profile
 * changes; after any other write the folder is not read again, and the receipts the write recorded
 * leave the list (Task 15 review, M1). A new scan cancels the one under way, which reads no further
 * file. A scan never writes anything, to the folder or to the store (SPEC R27, R30); a Profile
 * other than the receipt Profile scans nothing (SPEC R112).
 */
class ReceiptInbox(private val model: AppModel, private val platform: Platform) {
    private val _waiting = MutableStateFlow(InboxState.NOT_SCANNED)
    val waiting: StateFlow<InboxState> = _waiting.asStateFlow()

    private val started = MutableStateFlow(0)
    private var applied = 0
    private val apply = Mutex()
    private val current = MutableStateFlow<Job?>(null)

    /**
     * Scans the open Profile's receipt folder in full, cancelling a scan under way; the newest
     * scan's result is the one kept.
     */
    fun scan(): Job {
        val ui = model.state.value
        val d = ui.profile
        val app = ui.app
        val mine = started.updateAndGet { it + 1 }
        val job = model.launch(CoroutineStart.LAZY) {
            val s = withContext(Dispatchers.IO) { read(app, d) }
            apply.withLock {
                if (mine > applied) {
                    applied = mine
                    _waiting.value = afterWrites(s)
                }
            }
        }
        current.getAndUpdate { job }?.cancel()
        job.start()
        return job
    }

    /**
     * The store was just shown: a full scan when [full] (an open, a return to the app) or when the
     * Profile or its folder is not the one last scanned; otherwise the last scan's list without the
     * receipts recorded since, the folder left unread.
     */
    internal suspend fun shown(full: Boolean) {
        val ui = model.state.value
        val d = ui.profile
        val folder = d?.receiptSettings?.folder?.takeIf { ui.app?.receiptProfileId == d.profileId }
        val w = _waiting.value
        if (full || !w.scanned || w.profileId != d?.profileId || w.folder != folder) {
            scan()
            return
        }
        apply.withLock { _waiting.value = afterWrites(_waiting.value) }
    }

    /** [s] without the receipts the open Profile has recorded since it was made, and its last day again. */
    private fun afterWrites(s: InboxState): InboxState {
        val d = model.state.value.profile ?: return s
        if (s.profileId != d.profileId || !s.scanned) return s
        val ready = s.ready.filterNot { Receipts.recorded(d, it.receiptId) }
        val recordedLast = d.payments.filter { it.receiptId != null }.maxOfOrNull { it.date }
        return s.copy(ready = ready, lastDate = (ready.map { it.date } + listOfNotNull(recordedLast)).maxOrNull())
    }

    /** What the folder of [d] holds now, read only; cancelled, it reads no further file. */
    private suspend fun read(app: AppState?, d: ProfileData?): InboxState {
        val none = InboxState.NONE.copy(profileId = d?.profileId)
        if (app == null || d == null || app.receiptProfileId != d.profileId) return none
        val ref = d.receiptSettings?.folder ?: return none
        val ctx = coroutineContext
        val recordedLast = d.payments.filter { it.receiptId != null }.maxOfOrNull { it.date }
        val name = runCatching { platform.folderName(ref) }.getOrDefault(ref)
        val gone = InboxState(emptyList(), emptyList(), reachable = false, lastDate = recordedLast, profileId = d.profileId, folder = ref, folderName = name)
        val folder = try {
            platform.receiptFolder(ref)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return gone
        // a scan cancelled reads no further file (Task 15 review, M1)
        val watched = object : ReceiptFolder {
            override fun names(): List<String> = folder.names()
            override fun read(name: String): ByteArray? = if (ctx.isActive) folder.read(name) else null
        }
        val found = try {
            ReceiptPickup.scan(app, d, watched, ReceiptFileFormat::parse).also { ctx.ensureActive() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // the folder went, or its permission, while it was listed
            return gone
        }
        val last = (found.ready.map { it.date } + listOfNotNull(recordedLast)).maxOrNull()
        return InboxState(found.ready, found.refused, reachable = true, lastDate = last, profileId = d.profileId, folder = ref, folderName = name)
    }
}
