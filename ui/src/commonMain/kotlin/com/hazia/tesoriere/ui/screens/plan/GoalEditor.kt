package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.ymKey
import com.hazia.tesoriere.model.GoalMode
import com.hazia.tesoriere.ui.components.AmountEntry
import com.hazia.tesoriere.ui.components.Field
import com.hazia.tesoriere.ui.components.Labelled
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.SaveFailedRow
import com.hazia.tesoriere.ui.components.Seg
import com.hazia.tesoriere.ui.components.TextEntry
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.state.GoalForm
import com.hazia.tesoriere.ui.state.goalMonths
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate

/** A note under an editor's fields: what saving will do. */
@Composable
internal fun FormNote(text: String) =
    Txt(text, TesoriereType.small, LocalPalette.current.secondary, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))

/**
 * A goal (SPEC R55, R56; mockups `edit-goal`, `edit-goal-amount`, `new-goal`): its name, target and
 * saved money, then the month it ends or the amount a month, each working out the other. With no
 * target there is nothing to plan by.
 */
@Composable
fun GoalEditor(form: GoalForm, today: LocalDate, phone: Boolean, lang: Lang, onForm: (GoalForm) -> Unit, onMonth: () -> Unit, on: EditorActions) {
    val s = LocalStrings.current
    val target = @Composable {
        Labelled(s.target) { AmountEntry(form.targetText, lang, { onForm(form.copy(targetText = it)) }, Modifier.fillMaxWidth().testTag("target"), plain = true) }
    }
    val saved = @Composable {
        Labelled(s.savedSoFar) { AmountEntry(form.savedText, lang, { onForm(form.copy(savedText = it)) }, Modifier.fillMaxWidth().testTag("saved"), plain = true) }
    }
    PickerFrame(s.goal, s.moneySetAsideOutOfSavings, phone, on.close, { SaveNamed(form.name, form.canSave, on) }, EDITOR_PANEL) {
        if (on.failed) SaveFailedRow()
        Labelled(s.name) { TextEntry(form.name, { onForm(form.copy(name = it)) }, password = false, tag = "name") }
        if (phone) { target(); saved() } else SideBySide(target, saved)
        if (form.hasTarget) {
            val modes = listOf(GoalMode.DATE, GoalMode.AMOUNT)
            Labelled(s.planItBy) {
                Seg(listOf(s.aDate, s.aMonthlyAmount), modes.indexOf(form.mode), Modifier.fillMaxWidth(), listOf("by-date", "by-amount"), wide = true) {
                    onForm(form.planBy(modes[it], today, lang))
                }
            }
            if (form.mode == GoalMode.DATE) Labelled(s.by) { Field(DateText.month(form.end.ymKey(), lang), Modifier.testTag("by"), onClick = onMonth) }
            else Labelled(s.eachMonth) {
                AmountEntry(form.monthlyText, lang, { onForm(form.copy(monthlyText = it)) }, Modifier.fillMaxWidth().testTag("monthly"), plain = true)
            }
            FormNote(s.goalNote(form.plan(today)?.let { (a, end) -> s.monthlyUntil(MoneyText.format(a, lang), DateText.month(end.ymKey(), lang)) }))
        } else {
            FormNote(s.noTargetNote)
            FormNote(if (form.id == null) s.savedComesOutOfSavings else s.goalNote(null))
        }
        TrashRow(on)
    }
}

/** The month a goal ends (mockup `pick-goal-month`), each with what it would ask a month; a tap picks and closes. */
@Composable
fun GoalMonthPicker(form: GoalForm, today: LocalDate, phone: Boolean, lang: Lang, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.by, if (form.name.isBlank()) null else Named.of { s.forItem(it(form.name.trim())) }, phone, onClose, width = EDITOR_PANEL) {
        goalMonths(today).forEach { m ->
            PickRow(DateText.month(m.ymKey(), lang), if (form.remaining > 0) s.aMonth(MoneyText.format(form.monthlyUntil(m, today), lang)) else null, m == form.end) { onPick(m) }
        }
    }
}
