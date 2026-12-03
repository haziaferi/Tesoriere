package com.hazia.tesoriere.ui.screens.scifin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.engine.BackupCrypto
import com.hazia.tesoriere.engine.SciFinImport
import com.hazia.tesoriere.engine.SciFinRead
import com.hazia.tesoriere.engine.SciFinRefusal
import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.decodeText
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

/** What [read] asks a category for: each recurring expense, then each card with payoff rows to file (SPEC R137, R139). */
fun sciFinAsks(read: SciFinRead.Ok): List<SciFinAsk> {
    val expenses = read.profiles.flatMap { p ->
        p.recurringExpenses.map { e ->
            SciFinAsk(false, e.id, p.profileId, p.profile.name, e.name, e.amount, e.cadence, e.categoryId.takeIf { c -> p.categories.any { it.id == c } })
        }
    }
    val cards = read.profiles.flatMap { p ->
        p.accounts.mapNotNull { a ->
            // a card asks when the engine would file rows under a payoff category for it (SPEC R139)
            val probed = SciFinImport.addCategoryForCard(read, a.id, "probe", PROBE)
            if (probed == read) return@mapNotNull null
            val filed = probed.profiles.first { it.profileId == p.profileId }.transactions.filter { it.categoryId == PROBE }
            SciFinAsk(true, a.id, p.profileId, p.profile.name, a.name, filed.sumOf { abs(it.amount) }, null,
                a.payoffCategoryId.takeIf { c -> p.categories.any { it.id == c } })
        }
    }
    return expenses + cards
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
    private var text = ""

    /** [file] read as text (UTF-8, or Windows-1252) and its first step. */
    fun open(file: OpenedFile) {
        name = file.name
        text = decodeText(file.bytes)
        envelopeExportedAt = BackupCrypto.locked(text)?.exportedAt
        step = sciFinStep(text, null)
    }

    /** The file opened with [password]; a wrong one again counts the tries (SPEC R133). */
    fun tryPassword(password: String) {
        val next = sciFinStep(text, password)
        val before = step
        step = if (next is SciFinStep.WrongPassword && before is SciFinStep.WrongPassword) SciFinStep.WrongPassword(before.tries + 1) else next
    }

    /** The file read whole, while the review is open. */
    val read: SciFinRead.Ok? get() = (step as? SciFinStep.Review)?.read

    /** Whether Confirm is on (SPEC R137, R139). */
    val canConfirm: Boolean get() = read?.let(SciFinImport::canConfirm) == true

    fun asks(): List<SciFinAsk> = read?.let(::sciFinAsks).orEmpty()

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
