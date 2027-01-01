package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.Update
import com.hazia.tesoriere.engine.CategoryEditing
import com.hazia.tesoriere.engine.Clock
import com.hazia.tesoriere.engine.GoalDraft
import com.hazia.tesoriere.engine.GoalEditing
import com.hazia.tesoriere.engine.LockState
import com.hazia.tesoriere.engine.NewMonth
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.SciFinRead
import com.hazia.tesoriere.engine.Trash
import com.hazia.tesoriere.engine.TrashPayload
import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.CopySchedule
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RecurringExpense
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.pairing.Pairing
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.Payments
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptReview
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.statements.ReviewRow
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.text.resolve
import com.hazia.tesoriere.ui.text.strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlin.concurrent.Volatile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.Writes
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.data.ProfileProblem

/** The colours in force: dark or light, and the accent (SPEC R16 Themes, R149). */
data class Look(val dark: Boolean, val accent: Accent)

/** What the user chose for the look and the language; a fresh install's choices by default (SPEC R16, R149, R07). */
data class LookChoices(
    val theme: ThemeChoice = ThemeChoice.DEVICE,
    val accent: Accent = Accent.STEEL,
    val language: LanguageChoice = LanguageChoice.DEVICE,
) {
    /** [app] with these choices, made before any Profile existed. */
    fun into(app: AppState): AppState = app.copy(lookTheme = theme, lookAccent = accent, lookLanguage = language)
}

/**
 * Everything the screens show, immutable: the open Profile (null on first run), the app's state,
 * the look and words in force, the start-up notices, and [today] from the injected clock (SPEC R20).
 * [loading] holds until the store has been read once; [storeOpen] is false when the store could
 * not be opened, so nothing is shown as if it were empty (SPEC R144, R145).
 */
data class AppUi(
    val profile: ProfileData?,
    val app: AppState?,
    val look: Look,
    val strings: Strings,
    val lang: Lang,
    val notices: List<StartNotice>,
    val choices: LookChoices,
    val storeOpen: Boolean,
    val loading: Boolean,
    val today: LocalDate,
    /** The open Profile's categories in the Trash, by id, for Spending's own bars (SPEC R124). */
    val trashed: Map<String, String> = emptyMap(),
    /** The device's own settings Settings shows the state of (SPEC R16): copies, lock, the Trash. */
    val device: DeviceState = DeviceState(),
    /** The device's language as the app reads it, for `English, as the device` (SPEC R07). */
    val deviceLang: Lang = Lang.EN,
    /**
     * The last read or write of the store failed (SPEC R141, R145): nothing was written, and the screens
     * show what is stored. The form, question or step that asked for the write says so itself.
     */
    val storeError: Boolean = false,
    /** The store opened but has not been read: there may be a Profile in it, so first run is not shown (SPEC R144). */
    val unread: Boolean = false,
)

/** The automatic copy's schedule (SPEC R18), whether the app lock is set, and the open Profile's items in the Trash. */
data class DeviceState(val copies: CopySchedule? = null, val lock: LockState = LockState.OFF, val trashItems: Int = 0)

/**
 * The app above its screens (SPEC R16): it reads the store once at start, runs the month cycle on
 * that open (SPEC R70), and writes every change through the repository, the Profile read as stored
 * and written whole in one transaction (SPEC R141). [repo] is null when the store was not opened:
 * the app still opens, with [notices] and no data. Writes run one at a time on [scope].
 */
class AppModel(
    private val repo: ProfileRepository?,
    private val clock: Clock,
    private val ids: () -> String,
    private val platform: Platform,
    private val scope: CoroutineScope,
    notices: List<StartNotice> = emptyList(),
) {
    private val writes = Mutex()
    /** Writes launched and not yet finished; one cancelled before it starts is finished too. */
    private val pending = MutableStateFlow<Set<Job>>(emptySet())

    /**
     * The payment open in Add payment or the split editor, held here beside the way back, above the
     * Activity, so a rotation or a theme or language change keeps it.
     */
    val entry = EntryFlow()

    /** The editors of Plan and Savings, held here for the same reason. */
    val editors = Editors()
    private val _state = MutableStateFlow(compose(null, null, LookChoices(), notices, loading = true))
    val state: StateFlow<AppUi> = _state.asStateFlow()

    /** The receipts counted in the receipt folder (SPEC R29): scanned on open, on return and on a folder change. */
    val receipts = ReceiptInbox(this, platform)

    private val _review = MutableStateFlow<ReceiptReviewModel?>(null)

    /**
     * The receipt review open (SPEC R16 Receipt review), held here beside the way back, above the
     * Activity, as [entry] is, so a recreated Activity finds it as it was; null when none is open.
     */
    val review: StateFlow<ReceiptReviewModel?> = _review.asStateFlow()

    /** Opens the review on [queue], the receipts waiting now by default; false, and nothing opened, when none waits. */
    fun startReview(queue: List<ReceiptFile> = receipts.waiting.value.ready): Boolean {
        if (queue.isEmpty()) return false
        _review.value?.end()
        _review.value = ReceiptReviewModel(queue, this)
        return true
    }

    /** The review let go: a write it started still lands, but nothing of it applies to a review. */
    fun endReview() {
        _review.value?.end()
        _review.value = null
    }

    /**
     * Records [r] as a payment (SPEC R115) through the repository's updateWithApp with [Receipts.confirm].
     * Here and in the writes below, [finished] runs inside the write's job as it ends, so the write is
     * over for its model before [awaitWrites] returns.
     */
    internal fun confirmReceipt(r: ReceiptReview, finished: (Boolean) -> Unit = {}): Job =
        writeThen({ repo, id -> repo.updateWithApp(id) { app, d -> app to Receipts.confirm(app, d, r, clock, ids()) } }, null, finished)

    /** Pairs [r] with bank payment [paymentId] (SPEC R38, R119) through the repository's updateWithApp with [Pairing.pairReceiptWithPayment]. */
    internal fun pairReceipt(paymentId: String, r: ReceiptReview, differenceCategoryId: String?, finished: (Boolean) -> Unit = {}): Job = writeThen({ repo, id ->
        repo.updateWithApp(id) { app, d -> app to Pairing.pairReceiptWithPayment(app, d, paymentId, r, differenceCategoryId, clock, ids()) }
    }, null, finished)

    /**
     * Opens the review of [file], a receipt waiting, from the statement's Pair by hand (SPEC R40):
     * its Record records it and pairs it with [target]'s bank row in one write.
     */
    fun startPairReview(file: ReceiptFile, target: BankPairTarget): Boolean {
        _review.value?.end()
        _review.value = ReceiptReviewModel(listOf(file), this, target)
        return true
    }

    /**
     * Records [r] (SPEC R115) and pairs its payment with bank row [row] of import review [review]
     * (SPEC R40, R119) in one updateWithApp: [Receipts.confirm], then [Pairing.pairBankWithPayment].
     * Should either be refused, nothing is written. [paired] is told the review the engine gives back.
     */
    internal fun confirmReceiptAndPairBank(
        r: ReceiptReview, row: ReviewRow, review: List<ReviewRow>, differenceCategoryId: String?, finished: (Boolean) -> Unit = {},
        paired: (List<ReviewRow>) -> Unit,
    ): Job {
        var named: List<ReviewRow>? = null
        return writeThen({ repo, id ->
            repo.updateWithApp(id) { app, d ->
                val pid = ids()
                val recorded = Receipts.confirm(app, d, r, clock, pid)
                if (recorded === d) return@updateWithApp app to d
                val p = Pairing.pairBankWithPayment(recorded, pid, row, differenceCategoryId, clock, ids(), review)
                if (p.data === recorded) app to d else { named = p.review; app to p.data }
            }
        }, { named?.let(paired) }, finished)
    }

    /**
     * Pairs bank row [row] of import review [review] with receipt payment [paymentId] (SPEC R38,
     * R40, R119) through [Pairing.pairBankWithPayment], written at once as the engine and the
     * mockups have it ("pairing records it now"); [paired] is told the review the engine gives back.
     */
    internal fun pairBankRow(
        paymentId: String, row: ReviewRow, review: List<ReviewRow>, differenceCategoryId: String?, replacementCategoryId: String?,
        finished: (Boolean) -> Unit = {}, paired: (List<ReviewRow>) -> Unit,
    ): Job {
        var named: List<ReviewRow>? = null
        return writeThen({ repo, id ->
            repo.update(id) { d ->
                val p = Pairing.pairBankWithPayment(d, paymentId, row, differenceCategoryId, clock, ids(), review, replacementCategoryId)
                if (p.data !== d) named = p.review
                p.data
            }
        }, { named?.let(paired) }, finished)
    }

    /** Records the ticked [rows] of an import review (SPEC R107) through [StatementImport.confirm]; [recorded] runs once they are stored. */
    internal fun recordStatement(
        rows: List<ReviewRow>, finished: (Boolean) -> Unit = {},
        breaks: List<com.hazia.tesoriere.statements.BalanceBreak> = emptyList(),
        statement: com.hazia.tesoriere.statements.Statement? = null, account: String? = null,
        recorded: () -> Unit,
    ): Job {
        var changed = false
        return writeThen({ repo, id -> repo.update(id) { d -> StatementImport.confirm(d, rows, clock, ids, breaks, statement, account).also { changed = it !== d } } }, {
            if (changed) recorded()
        }, finished)
    }

    private val _statement = MutableStateFlow<StatementModel?>(null)

    /**
     * The bank statement open in the import (SPEC R16 Statement import), held here beside the way
     * back, above the Activity, as [review] is; null when none is open. It is set once the file is
     * read, so the import never shows a file half read.
     */
    val statement: StateFlow<StatementModel?> = _statement.asStateFlow()

    private val _statementReading = MutableStateFlow(false)

    /** A statement is being picked or read: a second Import does nothing meanwhile. */
    val statementReading: StateFlow<Boolean> = _statementReading.asStateFlow()

    /** Counts the imports let go: a statement read after one was let go is dropped. */
    @Volatile
    private var statementGen = 0

    /**
     * The system's file picker for a bank statement (SPEC R26, R103), then the file read and its
     * review built off the main thread; [then] runs once it is ready to show, the review or the
     * refusal. It takes the place of any statement open; a read that ends after the import was let
     * go is dropped.
     */
    fun openStatement(then: () -> Unit) {
        if (!_statementReading.compareAndSet(false, true)) return
        val mine = statementGen
        scope.launch {
            try {
                val f = platform.openFile(FileKind.STATEMENT) ?: return@launch
                val m = StatementModel(f, this@AppModel)
                m.read()
                if (mine != statementGen || m.step == StatementStep.READING) return@launch
                _statement.value?.end()
                _statement.value = m
                then()
            } finally {
                _statementReading.value = false
            }
        }
    }

    /** The user answered [n]: the next notice, or the app, shows. */
    fun dismiss(n: StartNotice) = _state.update { it.copy(notices = it.notices - n) }

    /** The import let go: a write it started still lands, but nothing of it applies to an import. */
    fun endStatement() {
        statementGen++
        _statement.value?.end()
        _statement.value = null
    }

    init {
        // the open, with its month catch-up write, is counted among the writes the window's close waits for
        track { open() }
        scope.launch { platform.deviceDark.collect { _ -> _state.update { compose(it.profile, it.app, it.choices, it.notices, it.loading, it.trashed, it.device, it.storeError, it.unread) } } }
    }

    private fun compose(
        profile: ProfileData?, app: AppState?, choices: LookChoices, notices: List<StartNotice>, loading: Boolean,
        trashed: Map<String, String> = emptyMap(),
        device: DeviceState = DeviceState(),
        storeError: Boolean = false,
        unread: Boolean = false,
    ): AppUi {
        val dark = when (choices.theme) {
            ThemeChoice.DEVICE -> platform.deviceDark.value
            ThemeChoice.LIGHT -> false
            ThemeChoice.DARK -> true
        }
        val lang = resolve(choices.language, platform.deviceLanguage)
        return AppUi(profile, app, Look(dark, choices.accent), strings(lang), lang, notices, choices, repo != null, loading, clock.today(), trashed, device,
            resolve(LanguageChoice.DEVICE, platform.deviceLanguage), storeError, unread)
    }

    private fun choicesOf(app: AppState?, fallback: LookChoices) =
        app?.let { LookChoices(it.lookTheme, it.lookAccent, it.lookLanguage) } ?: fallback

    /**
     * The store as read or written shown; [full] (an open, a return to the app) scans the receipt
     * folder again (SPEC R29). [AppUi.storeError] stays as it was unless [written], a write that succeeded.
     */
    private suspend fun show(profile: ProfileData?, app: AppState?, full: Boolean = false, written: Boolean = false) {
        val r = repo
        val items = if (r != null && profile != null) r.trash().filter { it.profileId == profile.profileId } else emptyList()
        val trashed = items.flatMap { Trash.decode(it.payload)?.categories.orEmpty() }.associate { it.id to it.name }
        val device = if (r != null) DeviceState(r.copySchedule(), r.lock().state, items.size) else DeviceState()
        _state.update { compose(profile, app, choicesOf(app, it.choices), it.notices, loading = false, trashed = trashed, device = device, storeError = it.storeError && !written) }
        // a full scan on each open, on return to the app and on a folder change; after another write, the list less what it recorded
        receipts.shown(full)
    }

    /** [block] on the model's scope: the main thread in the hosts. */
    internal fun launch(start: CoroutineStart = CoroutineStart.DEFAULT, block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(start = start, block = block)

    /** The receipt folder [ref] as the device names it (SPEC R16 Chatelaine receipts setup). */
    fun folderName(ref: String): String = platform.folderName(ref)

    private val _choosing = MutableStateFlow(false)

    /**
     * The system's folder picker, then the folder picked made the open Profile's receipt folder
     * (SPEC R28, R112) through [Receipts.chooseFolder]; nothing changes when none is picked, or while
     * another Profile holds the receipt folder. One picker at a time. Once written, the folder left
     * is let go; when nothing was written, the one just picked is, unless it is the folder held.
     * Its job, the pick, the write and the release, is given back, as [ReceiptInbox.scan]'s is; null
     * when a picker is already open.
     */
    fun chooseReceiptFolder(): Job? {
        if (!_choosing.compareAndSet(false, true)) return null
        return scope.launch {
            try {
                val ref = platform.pickFolder() ?: return@launch
                val before = heldFolder()
                writeSetting { r, id -> r.updateWithApp(id) { app, d -> Receipts.chooseFolder(app, d, ref) } }.join()
                val now = heldFolder()
                when {
                    now == ref -> if (before != null && before != ref) platform.releaseFolder(before)
                    else -> platform.releaseFolder(ref)
                }
            } finally {
                _choosing.value = false
            }
        }
    }

    /**
     * Runs [block] alone among the store's reads and writes. A store that fails (disk full, busy,
     * damaged: SPEC R141, R145) rolls its transaction back; the failure is kept as [AppUi.storeError]
     * and the screens show what is stored, so it never ends the app or leaves it blank.
     */
    private suspend fun guarded(block: suspend (ProfileRepository) -> Unit) = writes.withLock {
        val r = repo ?: return@withLock _state.update { it.copy(loading = false) }
        try {
            block(r)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val read = runCatching { show(runCatching { opened(r) }.getOrElse { r.open() }, r.appState()) }.isSuccess
            _state.update { it.copy(loading = false, storeError = true, unread = !read && it.profile == null) }
        }
    }

    /**
     * The folder the receipt Profile holds as stored, whichever Profile is open (SPEC R112), read
     * alone among the store's reads and writes.
     */
    private suspend fun heldFolder(): String? {
        val r = repo ?: return null
        return writes.withLock { runCatching { r.appState()?.receiptProfileId?.let { r.load(it) }?.receiptSettings?.folder }.getOrNull() }
    }

    private suspend fun open() = guarded { r -> show(opened(r), r.appState(), full = true) }

    /**
     * The open Profile as stored. One not on the screens yet is being opened, however it came to be
     * the open one (a launch, an import on first run), so its months since the last one processed are
     * processed first (SPEC R70); one on them already is read as it is, its new month started by hand
     * ([startMonth]).
     */
    private suspend fun opened(r: ProfileRepository): ProfileData? {
        val stored = r.open() ?: return null
        if (stored.profileId == _state.value.profile?.profileId) return stored
        return (r.update(stored.profileId) { NewMonth.runCatchUp(it, clock, ids).first } as? Update.Saved)?.data ?: stored
    }

    /** Opens the Profile again after a store that could not be read; [tried] runs once it was, or was not. */
    fun openAgain(tried: () -> Unit) {
        track { open() }.invokeOnCompletion { tried() }
    }

    /** Reads the store again, and the day: after a write made elsewhere, or when the app comes back to the front. */
    fun reload() {
        track { open() }
    }

    /**
     * Runs [step] on the open Profile as stored and writes it (SPEC R141); the screens then show what
     * was written. Nothing happens on first run, with no Profile.
     */
    fun update(step: (ProfileData) -> ProfileData) {
        write { r, id -> r.update(id, step) }
    }

    /** [update], and [saved] once the step is stored: a write that fails leaves it uncalled. */
    private fun update(step: (ProfileData) -> ProfileData, saved: () -> Unit): Job = writeThen({ r, id -> r.update(id, step) }, saved)

    /** [update] for a step that changes the app's state too (SPEC R141). */
    fun updateWithApp(step: (AppState, ProfileData) -> Pair<AppState, ProfileData>) {
        write { r, id -> r.updateWithApp(id, step) }
    }

    /**
     * Records [draft] as a new payment (SPEC R21, R54); a draft the engine refuses changes nothing.
     * [saved] runs once it is stored, so the form is left only then.
     */
    fun recordPayment(draft: PaymentDraft, saved: () -> Unit = {}): Job = update({ Payments.record(it, draft, clock, ids()) }, saved)

    /** Replaces payment [id] with [draft] (SPEC R24, R54), as [recordPayment] records one. */
    fun editPayment(id: String, draft: PaymentDraft, saved: () -> Unit = {}): Job = update({ Payments.edit(it, id, draft, clock, ids()) }, saved)

    /** Savings set to [amount] (SPEC R49, R52); [saved] runs once it is stored. */
    fun setSavings(amount: Money, saved: () -> Unit): Job = update({ Writes.savingsDirectEdit(it, amount, null, clock, ids()) }, saved)

    /** Payment [id] moved to the Trash (SPEC R41, R121, R125); [saved] runs once it is stored. */
    fun trashPayment(id: String, saved: () -> Unit): Job =
        toTrash("payment", { d -> d.payments.firstOrNull { it.id == id }?.let { it.payee ?: "" } }, saved) { Trash.deletePayment(it, id, clock, ids) }

    /** Goal [id] moved to the Trash (SPEC R58), its money returned to Savings when [returnSaved], else gone with it. */
    fun trashGoal(id: String, returnSaved: Boolean, saved: () -> Unit): Job =
        toTrash("goal", { d -> d.goals.firstOrNull { it.id == id }?.name }, saved) { Trash.deleteGoal(it, id, returnSaved, clock, ids) }

    /** Recurring expense [id] moved to the Trash (SPEC R66), what it set aside for a date not passed returned to Savings when [reverse]. */
    fun trashRecurring(id: String, reverse: Boolean, saved: () -> Unit): Job =
        toTrash("recurring", { d -> d.recurringExpenses.firstOrNull { it.id == id }?.name }, saved) { Trash.deleteExpense(it, id, reverse, clock, ids) }

    /** Category [id] moved to the Trash (SPEC R123), [replacement] taking its place where something files under it. */
    fun trashCategory(id: String, replacement: String?, saved: () -> Unit): Job =
        toTrash("category", { d -> d.categories.firstOrNull { it.id == id }?.name }, saved) { Trash.deleteCategory(it, id, replacement) }

    /** A delete and its Trash item of [kind] in one write (SPEC R121, R141); [saved] only when something was deleted. */
    private fun toTrash(kind: String, name: (ProfileData) -> String?, saved: () -> Unit, step: (ProfileData) -> Pair<ProfileData, TrashPayload>?): Job = writeThen({ r, profile ->
        var after: ProfileData? = null
        val item = r.deleteToTrash(profile, kind, _state.value.profile?.let(name) ?: "") { d -> step(d)?.also { after = it.first } }
        val left = after
        // the delete has landed: what it left is shown without reading the store again, which could fail
        if (item == null || left == null) Update.Refused(ProfileProblem.NO_SUCH_PROFILE) else Update.Saved(left)
    }, saved)

    /** Category [draft] stored, new or changed (SPEC R59); [saved] is told its id. */
    fun saveCategory(draft: CategoryEditing.Draft, saved: (String) -> Unit): Job {
        val id = draft.id ?: ids()
        return update({ CategoryEditing.save(it, draft, clock) { id } }) { saved(id) }
    }

    /** Goal [draft] stored, new or changed (SPEC R52, R55), a change of its saved money moving Savings. */
    fun saveGoal(draft: GoalDraft, saved: () -> Unit): Job = update({ GoalEditing.save(it, draft, clock, ids) }, saved)

    /** Recurring expense [e] stored, made when [new] (SPEC R64) or changed (R65); [saved] is told the difference left to settle for the month, if any. */
    fun saveRecurring(e: RecurringExpense, new: Boolean, saved: (Recurring.Reconcile?) -> Unit): Job {
        var left: Recurring.Reconcile? = null
        return update({ d ->
            if (new) Recurring.create(d, e, clock, ids) else Recurring.edit(d, e, clock, ids).also { left = it.second }.first
        }) { saved(left) }
    }

    /** The month's difference an edit left, accepted (SPEC R65). */
    fun applyDifference(change: Recurring.Reconcile, saved: () -> Unit): Job = update({ Recurring.applyReconcile(it, change, clock, ids) }, saved)

    /** Returns once every write started so far is stored or refused: the window's close waits for it. */
    suspend fun awaitWrites() {
        pending.first { jobs -> jobs.none { it.isActive } }
    }

    /** [block] launched on the scope and counted among the writes until it ends, however it ends. */
    private fun track(block: suspend () -> Unit): Job {
        val job = scope.launch { block() }
        pending.update { it + job }
        job.invokeOnCompletion { pending.update { s -> s - job } }
        return job
    }

    private fun write(op: suspend (ProfileRepository, String) -> Update): Job = writeThen(op, null)

    /** A change made in Settings, or the receipt folder picked from This month, was not stored: said there until the next one, or until the screen is left. */
    var settingFailed: Boolean by mutableStateOf(false)

    /** [write] for a change made in Settings, kept as it is picked. */
    private fun writeSetting(saved: (() -> Unit)? = null, op: suspend (ProfileRepository, String) -> Update): Job {
        settingFailed = false
        return writeThen(op, saved) { stored -> settingFailed = !stored }
    }

    /** Chatelaine category [chatelaineId] linked to category [categoryId] from Settings (SPEC R34). */
    fun changeLink(chatelaineId: String, categoryId: String): Job =
        writeSetting { r, id -> r.update(id) { Receipts.changeLink(it, chatelaineId, categoryId) } }

    /**
     * [op] written alone, as [write]; [saved], when given, runs once a Saved write is shown, and
     * [finished] last, inside the job, however the write ended, told whether it was stored.
     */
    private fun writeThen(op: suspend (ProfileRepository, String) -> Update, saved: (() -> Unit)?, finished: (Boolean) -> Unit = {}): Job = track {
        var stored = false
        try {
            guarded { r ->
                val id = _state.value.profile?.profileId ?: return@guarded
                when (val u = op(r, id)) {
                    is Update.Saved -> { stored = true; landed(r, u.data); saved?.invoke() }
                    is Update.Refused -> show(opened(r), r.appState())
                }
            }
        } finally {
            finished(stored)
        }
    }

    /**
     * Shows [data], just stored. Should the store fail to be read again the write has landed all the
     * same: what was written is shown, and the form is not told it failed, which would record it twice.
     */
    private suspend fun landed(r: ProfileRepository, data: ProfileData) {
        try {
            show(data, r.appState(), written = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(profile = data, loading = false, storeError = false) }
        }
    }

    /** The new month started by hand while the app stayed open across the 1st (SPEC R70). */
    fun startMonth(saved: () -> Unit = {}): Job = update({ NewMonth.runCatchUp(it, clock, ids).first }, saved)

    /** Start empty was not stored: first run says so until the next try. */
    var startFailed: Boolean by mutableStateOf(false)
        private set

    /**
     * Start empty on first run (SPEC R16 First run, R49): the first Profile, named in the language in
     * use at that moment, with Savings unset; the look and language picked before it are kept.
     */
    fun startEmpty() {
        if (_reading.value) return
        startFailed = false
        addProfiles({ added -> startFailed = !added && _state.value.profile == null }) { r ->
            // on first run only: a second tap, or one after an import, finds a Profile and does nothing
            if (r.profiles().isNotEmpty()) return@addProfiles false
            val held = _state.value.choices
            r.createProfile(_state.value.strings.firstProfileName, ids(), look = held::into)
            true
        }
    }

    /**
     * The Profiles of a Sci-Fin backup read whole, added as new Profiles (SPEC R19, R136); nothing is
     * added while Confirm is off ([com.hazia.tesoriere.engine.SciFinImport.canConfirm]). On first run
     * the look and language picked before it are kept by the first of them, and a Profile already
     * there (a second tap) adds nothing. [done] is told whether the Profiles were added (SPEC R141).
     */
    fun addSciFin(read: SciFinRead.Ok, done: (Boolean) -> Unit = {}) {
        val first = _state.value.profile == null
        addProfiles(done) { r ->
            val held = _state.value.choices
            // the Profiles and, on first run, the look picked before them are one write
            val added = r.addSciFin(read, firstRun = first, look = held::into)
            added.isNotEmpty()
        }
    }

    /**
     * The Sci-Fin backup open in the import (SPEC R19), held here beside the way back, above the
     * Activity, as [entry] is; its password is never kept.
     */
    val sciFin = SciFinFlow()

    private val _reading = MutableStateFlow(false)

    /**
     * A Sci-Fin backup is being picked or read: first run's ways in and Settings' import row are off,
     * and no second read or Start empty begins meanwhile.
     */
    val reading: StateFlow<Boolean> = _reading.asStateFlow()

    /** The system's file picker for a Sci-Fin backup, then the file read; [then] runs once one is picked (SPEC R19). */
    fun openSciFin(then: () -> Unit) {
        if (_adding.value || !_reading.compareAndSet(false, true)) return
        scope.launch {
            try {
                val f = platform.openFile(FileKind.SCIFIN_BACKUP) ?: return@launch
                sciFin.open(f)
                then()
            } finally {
                _reading.value = false
            }
        }
    }

    /** The backup open with [password], its key derived off the main thread (SPEC R133). */
    fun trySciFinPassword(password: String) {
        scope.launch { sciFin.tryPassword(password) }
    }

    private val _adding = MutableStateFlow(false)

    /** A write that adds Profiles (Start empty, an import) is under way: the buttons that start one are off. */
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    /** A new id from the app's source, for a record made before it is written. */
    fun newId(): String = ids()

    /**
     * A write that adds Profiles, one at a time: while one is under way another is ignored. Then the
     * open Profile is shown, its missed months processed in a write of their own when it has only now
     * become the open one ([opened]), so what was added is stored as the import's review showed it
     * (SPEC R19, R70). [done] is told whether [block] added them, whatever fails after it; a store
     * that fails in [block] adds nothing (SPEC R141).
     */
    private fun addProfiles(done: (Boolean) -> Unit, block: suspend (ProfileRepository) -> Boolean) {
        if (!_adding.compareAndSet(false, true)) return
        track {
            var ok = false
            try {
                guarded { r -> ok = block(r); show(opened(r), r.appState(), written = ok) }
            } finally {
                _adding.value = false
            }
            done(ok)
        }
    }

    fun setTheme(c: ThemeChoice) = choose { it.copy(theme = c) }
    fun setAccent(a: Accent) = choose { it.copy(accent = a) }
    fun setLanguage(c: LanguageChoice) = choose { it.copy(language = c) }

    /**
     * A look or language choice, for the whole device: stored in the app state with the open
     * Profile; on first run, before there is one, held here until it is created.
     */
    private fun choose(change: (LookChoices) -> LookChoices) {
        val now = _state.value
        if (now.profile == null) {
            _state.update { compose(it.profile, it.app, change(it.choices), it.notices, it.loading, it.trashed, it.device, it.storeError, it.unread) }
            return
        }
        var stored: LookChoices? = null
        // the look stored is shown though the store could not be read after it
        writeSetting({ stored?.let { look -> _state.update { if (it.choices == look) it else compose(it.profile, it.app, look, it.notices, it.loading, it.trashed, it.device, it.storeError, it.unread) } } }) { r, id ->
            r.updateWithApp(id) { app, d ->
                val c = change(choicesOf(app, now.choices)).also { stored = it }
                app.copy(lookTheme = c.theme, lookAccent = c.accent, lookLanguage = c.language) to d
            }
        }
    }
}
