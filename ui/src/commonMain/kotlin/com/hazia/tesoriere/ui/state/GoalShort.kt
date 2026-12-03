package com.hazia.tesoriere.ui.state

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
