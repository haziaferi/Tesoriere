package com.hazia.tesoriere.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.BackupCrypto
import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinRead
import com.hazia.tesoriere.engine.SciFinRefusal
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/** Where the import of a Sci-Fin backup stands (SPEC R19, R133, R134). */
sealed interface SciFinStep {
    /** Encrypted: its password is asked (SPEC R133). */
    data object NeedsPassword : SciFinStep

    /** The password given does not open it, [tries] times running; nothing was imported (SPEC R133). */
    data class WrongPassword(val tries: Int) : SciFinStep

    /** Refused whole (SPEC R134): nothing was imported. */
    data class Refused(val problem: SciFinRead.Refused) : SciFinStep

    /** Read whole: its Profiles' counts and the categories still to give (SPEC R19, R137, R139). */
    data class Review(val read: SciFinRead.Ok) : SciFinStep
}

/** The step [text] reads as, opened with [password] (SPEC R133, R134), over [SciFinImport.read]. */
fun sciFinStep(text: String, password: String?): SciFinStep = when (val r = SciFinImport.read(text, password)) {
    is SciFinRead.Ok -> SciFinStep.Review(r)
    is SciFinRead.Refused -> when (r.reason) {
        SciFinRefusal.PASSWORD_NEEDED -> SciFinStep.NeedsPassword
        SciFinRefusal.WRONG_PASSWORD -> SciFinStep.WrongPassword(1)
        else -> SciFinStep.Refused(r)
    }
}

/**
 * A recurring expense (SPEC R137) or a card with payoff rows to file (SPEC R139) that asks for a
 * category in the review: its Profile, its name, its figure (the expense's amount, or what the
 * card's rows to file paid), its cadence for an expense, and the category given, null for none.
 */
data class SciFinAsk(
    val card: Boolean,
    val id: String,
    val profileId: String,
    val profileName: String,
    val name: String,
    val figure: Money,
    val cadence: Cadence?,
    val categoryId: String?,
)

/** An id no file's category holds, to find which cards ask for a category and what their rows paid. */
private const val PROBE = "\u0000tesoriere-probe"

/**
 * The cards of [read] with payoff rows to file (SPEC R139), by id, and what those rows paid: the
 * probe runs the engine over the whole file once per card, so it is worked out once per file read.
 */
fun sciFinCardFigures(read: SciFinRead.Ok): Map<String, Money> = read.profiles.flatMap { p ->
    p.accounts.mapNotNull { a ->
        // a card asks when the engine would file rows under a payoff category for it (SPEC R139)
        val probed = SciFinImport.addCategoryForCard(read, a.id, "probe", PROBE)
        // the engine gives [read] itself back when the card asks nothing
        if (probed === read) return@mapNotNull null
        val filed = probed.profiles.first { it.profileId == p.profileId }.transactions.filter { it.categoryId == PROBE }
        a.id to filed.sumOf { abs(it.amount) }
    }
}.toMap()

/**
 * What [read] asks a category for: each recurring expense, then each card with payoff rows to file
 * (SPEC R137, R139), whose figures [cards] gives when already worked out for the file.
 */
fun sciFinAsks(read: SciFinRead.Ok, cards: Map<String, Money> = sciFinCardFigures(read)): List<SciFinAsk> {
    val expenses = read.profiles.flatMap { p ->
        p.recurringExpenses.map { e ->
            SciFinAsk(false, e.id, p.profileId, p.profile.name, e.name, e.amount, e.cadence, e.categoryId.takeIf { c -> p.categories.any { it.id == c } })
        }
    }
    val asking = read.profiles.flatMap { p ->
        p.accounts.mapNotNull { a ->
            val figure = cards[a.id] ?: return@mapNotNull null
            SciFinAsk(true, a.id, p.profileId, p.profile.name, a.name, figure, null, a.payoffCategoryId.takeIf { c -> p.categories.any { it.id == c } })
        }
    }
    return expenses + asking
}

/**
 * The import open, from the file picked to Confirm (SPEC R19): the file's [name] and [text], the
 * [step] it stands at, and for an encrypted file the export day written outside its envelope, which
 * shows before any password is given.
 */
class SciFinFlow {
    var name: String by mutableStateOf("")
        private set
    var step: SciFinStep? by mutableStateOf(null)
        private set
    var envelopeExportedAt: LocalDate? by mutableStateOf(null)
        private set

    /** The file is being read or its password tried: Open stays off meanwhile. */
    var busy: Boolean by mutableStateOf(false)
        private set
    private var text = ""

    /**
     * Counts the files opened and let go: a read or a password try applies its result only while the
     * count is the one it started under, so one that ends after Close or another file is dropped. A
     * key half derived cannot be stopped; its result is let go.
     */
    private var generation = 0

    /** Whether a file is open: with none, no import screen shows. */
    val started: Boolean get() = step != null

    /** Stands for the file open, another one for each file, so two opened in turn are told apart; null with none. */
    var opened: Any? by mutableStateOf(null)
        private set

    /**
     * [file] read as text (UTF-8, or Windows-1252) and its first step, worked out off the calling
     * thread; a file over [com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES] is no backup.
     * It takes the place of any file open, and of a password still being tried.
     */
    suspend fun open(file: OpenedFile) {
        val mine = ++generation
        busy = true
        try {
            val (t, day, first) = withContext(Dispatchers.Default) {
                if (file.tooLarge) Triple("", null, SciFinStep.Refused(SciFinRead.Refused(SciFinRefusal.NOT_A_BACKUP)))
                else decodeText(file.bytes).let { t -> Triple(t, BackupCrypto.locked(t)?.exportedAt, sciFinStep(t, null)) }
            }
            if (mine != generation) return
            name = file.name
            text = t
            envelopeExportedAt = day
            cards = null
            opened = Any()
            step = first
        } finally {
            if (mine == generation) busy = false
        }
    }

    /**
     * The file opened with [password], its key derived off the calling thread (the file sets how
     * hard, SPEC R133); a wrong one again counts the tries.
     */
    suspend fun tryPassword(password: String) {
        if (busy || step == null) return
        val mine = generation
        busy = true
        try {
            val t = text
            val next = withContext(Dispatchers.Default) { sciFinStep(t, password) }
            if (mine != generation) return
            val before = step
            cards = null
            step = if (next is SciFinStep.WrongPassword && before is SciFinStep.WrongPassword) SciFinStep.WrongPassword(before.tries + 1) else next
        } finally {
            if (mine == generation) busy = false
        }
    }

    /** The file and what was read of it let go: after Close, and once imported; a read or try under way is dropped. */
    fun clear() {
        generation++
        busy = false
        name = ""
        text = ""
        envelopeExportedAt = null
        cards = null
        opened = null
        step = null
    }

    /** The file read whole, while the review is open. */
    val read: SciFinRead.Ok? get() = (step as? SciFinStep.Review)?.read

    /** Whether Confirm is on (SPEC R137, R139). */
    val canConfirm: Boolean get() = read?.let(SciFinImport::canConfirm) == true

    private var asksOf: SciFinRead.Ok? = null
    private var asksCache: List<SciFinAsk> = emptyList()

    /** The cards' figures, probed once per file read: a category given changes neither which cards ask nor what they paid. */
    private var cards: Map<String, Money>? = null

    /** What asks a category, worked out once per read, the cards' probe once per file. */
    fun asks(): List<SciFinAsk> {
        val r = read ?: return emptyList()
        if (r !== asksOf) {
            val c = cards ?: sciFinCardFigures(r).also { cards = it }
            asksCache = sciFinAsks(r, c)
            asksOf = r
        }
        return asksCache
    }

    /** The names of what still waits for a category, for the note under the review. */
    fun waiting(): List<String> = asks().filter { it.categoryId == null }.map { it.name }

    /** [ask] given category [categoryId] of its own Profile (SPEC R137, R139). */
    fun pick(ask: SciFinAsk, categoryId: String) {
        val r = read ?: return
        step = SciFinStep.Review(if (ask.card) SciFinImport.setCardCategory(r, ask.id, categoryId) else SciFinImport.setExpenseCategory(r, ask.id, categoryId))
    }

    /** A category named [name] created as [newId] in [ask]'s Profile as it arrives, and given to it (SPEC R137, R139). */
    fun create(ask: SciFinAsk, name: String, newId: String) {
        val r = read ?: return
        step = SciFinStep.Review(if (ask.card) SciFinImport.addCategoryForCard(r, ask.id, name, newId) else SciFinImport.addCategoryForExpense(r, ask.id, name, newId))
    }
}
