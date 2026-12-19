package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.data.DamageNotice
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.StoreProblem

/**
 * Something the user is told when the app starts (SPEC R144, R145), as a code; the start-up notice
 * words it.
 */
sealed interface StartNotice {
    /** A store SQLite could not read was moved aside and kept (SPEC R144). */
    data class MovedAside(val notice: DamageNotice) : StartNotice

    /** Notices of copies moved aside whose own file can no longer be read: [count] owed (SPEC R144). */
    data class UnreadableNotices(val count: Int) : StartNotice

    /** The snapshot before an update could not be written, for want of space: nothing was changed; free space and try again (SPEC R145). */
    data object NoSpaceForSnapshot : StartNotice

    /** The store is held by another program: not opened (SPEC R144). */
    data object StoreBusy : StartNotice

    /** The store was not opened for another reason, nothing deleted (SPEC R144, R145); [storedVersion] is its schema, when it was read. */
    data class NotOpened(val problem: StoreProblem, val storedVersion: Int? = null) : StartNotice

    /** The app is already open on this PC: one instance at a time (phase 2 plan, provisional choices). */
    data object AlreadyOpen : StartNotice
}

/**
 * What the app's host does for a start-up notice: opens the store again ([retry], which calls back
 * once it has been tried), closes the app, or lets go of a notice the user has [answered] (SPEC R144).
 */
class StartHost(val retry: (tried: () -> Unit) -> Unit, val close: () -> Unit, val answered: (StartNotice) -> Unit) {
    companion object {
        val NONE = StartHost({ it() }, {}, {})
    }
}

/** The notices the store's opening gives: each copy moved aside and still owed, then why it was not opened. */
fun startNotices(opening: StoreOpening<*>): List<StartNotice> {
    val damage = when (opening) {
        is StoreOpening.Opened<*> -> opening.damage
        is StoreOpening.NotOpened -> opening.damage
    }
    val owed = damage.notices.map { StartNotice.MovedAside(it) } +
        listOfNotNull(damage.unreadableMarkers.takeIf { it > 0 }?.let { StartNotice.UnreadableNotices(it) })
    val refused = (opening as? StoreOpening.NotOpened)?.let {
        when (it.problem) {
            StoreProblem.SNAPSHOT_FAILED -> StartNotice.NoSpaceForSnapshot
            StoreProblem.BUSY -> StartNotice.StoreBusy
            else -> StartNotice.NotOpened(it.problem, it.storedVersion)
        }
    }
    return owed + listOfNotNull(refused)
}
