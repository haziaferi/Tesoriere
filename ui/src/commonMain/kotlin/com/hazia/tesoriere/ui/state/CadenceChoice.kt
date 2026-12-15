package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.model.Cadence
import com.hazia.tesoriere.model.DateMode
import com.hazia.tesoriere.model.RecurringExpense

/** How often a recurring expense is due, as the picker offers it (mockup `pick-cadence`): a cadence with its date mode, where it has one (SPEC R60). */
enum class CadenceChoice(val cadence: Cadence, val dateMode: DateMode?) {
    WEEK(Cadence.WEEKLY, null),
    TWO_WEEKS(Cadence.BIWEEKLY, null),
    TWO_DAYS(Cadence.SEMIMONTHLY, null),
    MONTH(Cadence.MONTHLY, DateMode.FIXED_DATE),
    DAYS_30(Cadence.MONTHLY, DateMode.INTERVAL),
    TWO_MONTHS(Cadence.BIMONTHLY, DateMode.FIXED_DATE),
    DAYS_60(Cadence.BIMONTHLY, DateMode.INTERVAL),
    YEAR(Cadence.YEARLY, DateMode.FIXED_DATE),
    DAYS_365(Cadence.YEARLY, DateMode.INTERVAL);

    companion object {
        /** An expense stored with no date mode counts in days, as the engine's chain does. */
        fun of(e: RecurringExpense): CadenceChoice = entries.first {
            it.cadence == e.cadence && (it.dateMode == null || it.dateMode == (e.dateMode ?: DateMode.INTERVAL))
        }
    }
}
