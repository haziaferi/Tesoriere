package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.Goals
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.TextEntry
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.state.CadenceChoice
import com.hazia.tesoriere.ui.state.EditorStepKind
import com.hazia.tesoriere.ui.state.RecurringForm
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/** `15 December`, with the year from a year away. */
internal fun dueDay(d: LocalDate, today: LocalDate, s: Strings, lang: Lang): String =
    DateText.dayMonth(d, lang).let { if (Goals.calendarMonthsUntil(today, d) < 12) it else s.dayAndYear(it, d.year) }

/**
 * What saving would set, under the form: the share a 2-month or yearly expense sets aside, what two
 * days a month come to, and the next two due dates. Null while what it names is not filled in.
 */
fun recurringNote(form: RecurringForm, d: ProfileData, today: LocalDate, s: Strings, lang: Lang): String? {
    val e = form.preview(d.profileId, today)
    val share = e.apportionedShare
    if (with(Recurring) { e.cadence.apportioned }) {
        val category = d.categories.firstOrNull { it.id == form.categoryId }?.name
        return if (share == null || form.amount == null || category == null) null else s.setsAside(MoneyText.format(share, lang), category)
    }
    val then = Recurring.nextOccurrenceAfter(e, e.dueDate)
    val end = e.endDate
    if (end != null && then > end) return null
    val next = dueDay(e.dueDate, today, s, lang)
    val after = dueDay(then, today, s, lang)
    if (form.choice != CadenceChoice.TWO_DAYS) return s.dueThen(next, after)
    return form.amount?.let { s.twiceAMonthNote(MoneyText.format(it * 2, lang), next, after) }
}

/**
 * A recurring expense (SPEC R60, R64, R65, R67; mockups `edit-recurring`, `edit-recurring-twice`,
 * `new-recurring`): its name, amount, cadence, next due date and category, each but the first two
 * picked; due twice a month, the two days stand where the date does.
 */
@Composable
fun RecurringEditor(
    form: RecurringForm, d: ProfileData, today: LocalDate, phone: Boolean, lang: Lang, onForm: (RecurringForm) -> Unit, onPick: (EditorStepKind) -> Unit, on: EditorActions,
) {
    val s = LocalStrings.current
    val twice = form.choice == CadenceChoice.TWO_DAYS
    val amount = @Composable {
        Labelled(if (twice) s.amountEachTime else s.amount) {
            AmountEntry(form.amountText, lang, { onForm(form.copy(amountText = it)) }, Modifier.fillMaxWidth().testTag("amount"), plain = true)
        }
    }
    val every = @Composable { Labelled(s.every) { Field(s.cadenceValue(form.choice), Modifier.testTag("every")) { onPick(EditorStepKind.CADENCE) } } }
    val due = @Composable {
        Labelled(s.nextDue) { Field(s.dayAndYear(DateText.dayMonth(form.due, lang), form.due.year), Modifier.testTag("due")) { onPick(EditorStepKind.DUE) } }
    }
    val days = @Composable {
        SideBySide(
            { Labelled(s.firstDay) { Field(s.dayNumber(form.days.first), Modifier.testTag("first-day")) { onPick(EditorStepKind.FIRST_DAY) } } },
            { Labelled(s.secondDay) { Field(s.dayNumber(form.days.second), Modifier.testTag("second-day")) { onPick(EditorStepKind.SECOND_DAY) } } },
        )
    }
    PickerFrame(s.recurringExpense, s.knownInAdvance, phone, on.close, { SaveNamed(form.name, form.canSave(d), on) }, EDITOR_PANEL) {
        if (on.failed) SaveFailedRow()
        Labelled(s.name) { TextEntry(form.name, { onForm(form.copy(name = it)) }, password = false, tag = "name") }
        when {
            twice -> { amount(); every(); days() }
            phone -> { amount(); every(); due() }
            else -> { SideBySide(amount, due); every() }
        }
        Labelled(s.category) {
            Field(d.categories.firstOrNull { it.id == form.categoryId }?.name ?: "", Modifier.testTag("category")) { onPick(EditorStepKind.CATEGORY) }
        }
        recurringNote(form, d, today, s, lang)?.let { FormNote(it) }
        TrashRow(on)
    }
}

/** How often an expense is due (SPEC R60, mockup `pick-cadence`); a tap picks and closes. */
@Composable
fun CadencePicker(form: RecurringForm, phone: Boolean, onPick: (CadenceChoice) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.every, if (form.name.isBlank()) null else Named.of { s.howOften(it(form.name.trim())) }, phone, onClose, width = EDITOR_PANEL) {
        CadenceChoice.entries.forEach { c -> PickRow(s.cadenceOption(c), null, c == form.choice) { onPick(c) } }
    }
}

/**
 * One of the two days of an expense due twice a month (mockups `pick-due-day`, `pick-due-day-first`):
 * the days 1 to 31 in the date picker's grid, the other day struck through and not to be picked.
 */
@Composable
fun DueDayPicker(form: RecurringForm, first: Boolean, phone: Boolean, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val day = if (first) form.days.first else form.days.second
    val taken = if (first) form.days.second else form.days.first
    PickerFrame(if (first) s.firstDay else s.secondDay, if (form.name.isBlank()) null else Named.of { s.ofEveryMonthFor(it(form.name.trim())) }, phone, onClose, width = EDITOR_PANEL) {
        FormNote(s.tapADay(taken, takenIsFirst = !first))
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..31).chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { n ->
                        val on = n == day
                        Box(
                            Modifier.weight(1f).heightIn(min = 44.dp)
                                .then(if (n == taken) Modifier else Modifier.testTag("day-$n").semantics { selected = on }.clickable(role = Role.Button) { onPick(n) })
                                .clip(TesoriereShapes.control).then(if (on) Modifier.background(p.ink) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (n == taken) Txt("$n", TesoriereType.body.copy(fontWeight = FontWeight.Normal, textDecoration = TextDecoration.LineThrough), p.secondary)
                            else Txt("$n", TesoriereType.strong, if (on) p.page else p.ink)
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        FormNote(s.shortMonthNote)
    }
}
