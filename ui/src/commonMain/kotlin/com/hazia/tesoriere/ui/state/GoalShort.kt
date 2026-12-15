package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.engine.SystemClock
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments

/** A Goal short of the payment (SPEC R54): its name, what it holds and gives, and the rest Savings pays. */
data class GoalShort(val goal: String, val holds: Money, val fromSavings: Money)

/** The question Save asks first when the source Goal holds less than the payment (SPEC R54), or null. */
fun goalShort(d: ProfileData, draft: PaymentDraft, editing: String?): GoalShort? {
    if (Payments.draftNotice(d, draft, editing) != PaymentNotice.GOAL_SHORT) return null
    val id = (draft.source as PaymentSource.Goal).id
    val rest = Payments.fromSavings(d, draft, editing)
    return GoalShort(d.goals.first { it.id == id }.name, draft.total - rest, rest)
}

/**
 * A payment whose Goal, or else its Account, was deleted since, with what changing or removing it
 * moves in Savings (SPEC R54): a Goal's money goes to Savings in its place, an Account's goes nowhere.
 */
data class SourceGone(val goal: Boolean, val toSavings: Money)

/** What to say before payment [id] is replaced by [draft], or removed when it is null; null when its source is there, or none of its money moves. */
fun sourceGone(d: ProfileData, id: String, draft: PaymentDraft?): SourceGone? {
    val notice = Payments.notice(d, id) ?: return null
    val old = d.payments.first { it.id == id }
    if (draft != null && draft.total == old.total && draft.source == old.source) return null
    if (notice == PaymentNotice.SOURCE_ACCOUNT_DELETED) return SourceGone(goal = false, toSavings = 0)
    val after = if (draft == null) Payments.remove(d, id, SystemClock, "check") else Payments.edit(d, id, draft, SystemClock, "check")
    // what a Goal the payment moves to falls short of is the next question's (goalShort), so it is not taken off here
    val short = draft?.let { goalShort(d, it, id) }?.fromSavings ?: 0
    return ((after.savings.amount ?: 0) - (d.savings.amount ?: 0) + short).takeIf { it != 0L }?.let { SourceGone(goal = true, toSavings = it) }
}
