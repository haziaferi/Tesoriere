package com.hazia.tesoriere.statements

import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.payments.BankKeys
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Tesoriere's own (SPEC R154): Sci-Fin left an unticked row unrecorded with nothing said. A row left
 * unticked is set aside with a reason, kept in the Profile's import memory, so it arrives set aside
 * on a later import; a difference a statement's balances show inside the file (SPEC R150) can be
 * set aside the same way, as File incomplete.
 */

/** Why a bank row, or a difference inside a file, is set aside (SPEC R154). Stored by its token. */
@Serializable
enum class SetAsideReason {
    @SerialName("own-accounts") BETWEEN_OWN_ACCOUNTS,
    @SerialName("not-mine") NOT_MINE,
    @SerialName("counted") ALREADY_COUNTED,
    @SerialName("other") OTHER,
    /** Only for a difference inside a file (SPEC R150), with a note. */
    @SerialName("file-incomplete") FILE_INCOMPLETE,
    ;

    /** Other and File incomplete need a note (SPEC R154). */
    val needsNote: Boolean get() = this == OTHER || this == FILE_INCOMPLETE
}

/** The reason a row is set aside with, and its note (SPEC R154). */
@Serializable
data class SetAside(val reason: SetAsideReason, val note: String? = null) {
    /** Whether it is a reason as R154 asks: a note given where one is needed. */
    val complete: Boolean get() = !reason.needsNote || !note.isNullOrBlank()
}

/**
 * A set-aside kept in the import memory (SPEC R154): a row's [keys], reason and note, so the row
 * arrives `SET_ASIDE` on a later import; or, with no keys, a File incomplete difference of
 * [amount], signed as a row would be (-10.00: money gone out that the file does not list; positive:
 * come in), at [day] in bank account [account], a note of what the file lacked, never matched on a
 * later import.
 */
@Serializable
data class KeptSetAside(
    val keys: BankKeys? = null,
    val reason: SetAsideReason,
    val note: String? = null,
    val account: String? = null,
    val day: LocalDate? = null,
    val amount: Money = 0,
)
