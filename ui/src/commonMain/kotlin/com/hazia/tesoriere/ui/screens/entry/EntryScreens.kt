package com.hazia.tesoriere.ui.screens.entry

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Spent
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.DatePicker
import com.hazia.tesoriere.ui.components.GoalChoice
import com.hazia.tesoriere.ui.components.PayeePicker
import com.hazia.tesoriere.ui.components.SourcePicker
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.ledger.categoryName
import com.hazia.tesoriere.ui.state.EntryFlow
import com.hazia.tesoriere.ui.state.Picker
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.amount
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import kotlinx.datetime.LocalDate

/**
 * The picker [pick] names, for the payment [flow] holds (SPEC R16 Pickers): a pick changes the
 * payment and closes. [width] is the PC panel's.
 */
@Composable
fun EntryPicker(pick: Screen.Pick, d: ProfileData, flow: EntryFlow, today: LocalDate, phone: Boolean, lang: Lang, close: () -> Unit, newCategory: () -> Unit, width: Dp) {
    val s = LocalStrings.current
    val e = flow.entry
    when (pick.what) {
        Picker.CATEGORY -> {
            val i = pick.part
            val part = i?.let { e.parts.getOrNull(it) }
            val ym = e.date.ymKey()
            val line = if (part != null && e.payee.isNotBlank()) Named.of { s.partOf(it(e.payee), MoneyText.format(part.amount, lang)) } else null
            CategoryPicker(
                d.categories.map { CategoryChoice(it.id, it.name, Spent.of(d, it.id, ym), it.planned) },
                if (i != null) part?.categoryId else e.categoryId, line, phone, lang,
                onPick = { id ->
                    flow.entry = when {
                        i == null -> e.copy(categoryId = id)
                        part != null -> e.copy(parts = e.parts.mapIndexed { n, p -> if (n == i) p.copy(categoryId = id) else p })
                        // a new part takes what is left to file, when something is
                        else -> e.copy(parts = e.parts + Part(id, maxOf(0L, splitRemainder(e.amount() ?: 0, e.parts))))
                    }
                    close()
                },
                onNew = newCategory, onClose = close, width = width,
            )
        }
        Picker.SOURCE -> SourcePicker(
            d.savings.amount, d.goals.map { GoalChoice(it.id, it.name, it.saved) }, e.source, e.amount(), phone, lang,
            onPick = { flow.entry = e.copy(source = it); close() }, onClose = close, width = width,
        )
        Picker.DATE -> {
            val now = s.nowOn(DateText.dayLong(e.date, lang, today.year))
            DatePicker(e.date, today, if (e.payee.isNotBlank()) Named.of { s.dot(it(e.payee), now) } else now, phone, lang,
                onPick = { flow.entry = e.copy(date = it); close() }, onClose = close, width = width)
        }
        Picker.PAYEE -> PayeePicker(
            e.payee,
            { typed ->
                payeesUsed(d, typed).map { u ->
                    val last = s.lastOn(DateText.dayMonth(u.last, lang))
                    u.payee to (if (u.categoryId != null) s.dot(categoryName(d, u.categoryId, s), last) else last)
                }
            },
            phone, onUse = { flow.entry = e.copy(payee = it); close() }, onClose = close, width = width,
        )
    }
}

/**
 * Add payment, the split editor and their pickers, from the top of [stack] (SPEC R16): on the
 * phone a picker is a task screen of its own; on the PC it opens as a panel beside the screen it
 * came from, which stays in view. [place] is the place they were opened over.
 */
@Composable
fun EntryScreens(
    d: ProfileData,
    stack: List<Screen>,
    flow: EntryFlow,
    today: LocalDate,
    place: Place,
    phone: Boolean,
    lang: Lang,
    on: EntryActions,
    back: () -> Unit,
) {
    val top = stack.last()
    val pick = top as? Screen.Pick
    // the form is the last screen that is not a picker, even if pickers ever stack
    val under = stack.lastOrNull { it !is Screen.Pick } ?: top
    val width = if (under is Screen.Split) 380.dp else 420.dp
    // New category opens the category editor, which comes with phase 2's Task 17b
    val picker: @Composable (Boolean) -> Unit = { ph -> pick?.let { EntryPicker(it, d, flow, today, ph, lang, back, newCategory = {}, width) } }
    if (pick != null && phone) return picker(true)
    val panel: (@Composable () -> Unit)? = if (pick != null) ({ picker(false) }) else null
    val panelAction = pick?.what == Picker.PAYEE
    when (under) {
        Screen.AddPayment -> AddPaymentScreen(d, flow.entry, flow.editing, today, place, phone, lang, on, panel, panelAction, flow.saveFailed)
        is Screen.Split -> SplitEditorScreen(d, flow.entry, flow.editing, today, place, phone, lang, on, panel, panelAction, flow.saveFailed)
        else -> Unit
    }
}
