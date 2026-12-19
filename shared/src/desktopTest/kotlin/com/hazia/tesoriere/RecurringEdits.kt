package com.hazia.tesoriere

import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.RecurringExpense
import kotlinx.datetime.LocalDate

/** [Recurring.edit] on [today]. */
fun editRecurring(d: ProfileData, edited: RecurringExpense, today: LocalDate): Pair<ProfileData, Recurring.Reconcile?> =
    Recurring.edit(d, edited, TestClock(today)) { "edit${++written}" }

private var written = 0
