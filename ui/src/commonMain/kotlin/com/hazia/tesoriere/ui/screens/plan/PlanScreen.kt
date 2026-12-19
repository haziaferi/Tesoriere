package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.monthStart
import com.hazia.tesoriere.ui.components.CategoryBar
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.TapRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.LocalDate
import com.hazia.tesoriere.engine.ymKey

/** What Plan's buttons do: open a category, a goal or a recurring expense, add one of each, start the new month. */
data class PlanActions(
    val category: (String) -> Unit,
    val goal: (String) -> Unit,
    val recurring: (String) -> Unit,
    val addCategory: () -> Unit,
    val addGoal: () -> Unit,
    val addRecurring: () -> Unit,
    val nav: PlaceNav,
    val startMonth: () -> Unit = {},
)

/**
 * Plan (SPEC R16, mockup `plan`): categories with their plans, goals with their bars, recurring
 * expenses with their next due date; Start month as the action while a month is to be started
 * (SPEC R70). On the PC, categories on the left, goals and recurring expenses on the right; an
 * editor stands beside them as [panel], carrying the screen's one action, with the row it changes,
 * [open], marked.
 */
@Composable
fun PlanScreen(
    s: PlanState, today: LocalDate, phone: Boolean, lang: Lang, on: PlanActions, panel: (@Composable () -> Unit)? = null, open: String? = null,
) {
    val w = LocalStrings.current
    val month = DateText.month(today.ymKey(), lang)
    val start: (@Composable () -> Unit)? = s.nextMonth?.let { ym ->
        val name = monthStart(ym)?.let { DateText.monthName(it.month.ordinal + 1, lang) } ?: ym
        @Composable { PrimaryAction(w.startMonth(name), true, onClick = on.startMonth) }
    }
    if (phone) {
        PhoneFrame(w.plan, month, null, emptyList(), Place.PLAN, on.nav.onPlace, null, start) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Categories(s, lang, on)
                Goals(s, today, lang, on)
                Recurring(s, today, lang, on)
            }
        }
    } else {
        PcFrame(w.plan, month, { if (panel == null) start?.invoke() }, Place.PLAN, on.nav.onPlace, on.nav.onSettings) {
            val surface = LocalPalette.current.surface
            PcCols {
                Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) { Categories(s, lang, on, open) }
                Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) {
                    Goals(s, today, lang, on, open)
                    Recurring(s, today, lang, on, open)
                }
                panel?.invoke()
            }
        }
    }
}

/** The row whose editor is open beside the list. */
@Composable
private fun Modifier.marked(on: Boolean): Modifier = if (on) background(LocalPalette.current.selected).semantics { selected = true } else this

/** A section's head with its Add button (the mockups' `sec` with a quiet button). */
@Composable
private fun AddHead(title: String, onAdd: () -> Unit) {
    val w = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, TesoriereType.section, LocalPalette.current.secondary, Modifier.weight(1f))
        QuietButton(w.add, onClick = onAdd)
    }
}

@Composable
private fun Categories(s: PlanState, lang: Lang, on: PlanActions, open: String? = null) {
    val w = LocalStrings.current
    val p = LocalPalette.current
    AddHead(w.categories, on.addCategory)
    s.categories.forEach { c ->
        TapRow({ on.category(c.id) }, Modifier.heightIn(min = 48.dp).marked(c.id == open)) {
            Line2(
                { Txt(c.name, TesoriereType.strong) },
                {
                    val figure = buildAnnotatedString {
                        append(MoneyText.format(c.planned, lang))
                        withStyle(TesoriereType.small.toSpanStyle().copy(color = p.secondary)) { append(" " + w.perMonth) }
                        withStyle(TesoriereType.body.toSpanStyle().copy(color = p.secondary)) { append(" ›") }
                    }
                    BasicText(figure, style = TesoriereType.body.copy(color = p.ink, textAlign = TextAlign.End))
                },
            )
        }
    }
}

@Composable
private fun Goals(s: PlanState, today: LocalDate, lang: Lang, on: PlanActions, open: String? = null) {
    val w = LocalStrings.current
    val p = LocalPalette.current
    AddHead(w.goals, on.addGoal)
    s.goals.forEach { g ->
        TapRow({ on.goal(g.id) }, Modifier.marked(g.id == open)) {
            Line2(
                { Txt(g.name, TesoriereType.strong) },
                {
                    val figure = buildAnnotatedString {
                        withStyle(TesoriereType.strong.toSpanStyle()) { append(MoneyText.format(g.saved, lang)) }
                        g.target?.let { t ->
                            withStyle(TesoriereType.small.toSpanStyle().copy(color = p.secondary)) { append(" " + w.of(MoneyText.format(t, lang))) }
                        }
                    }
                    BasicText(figure, style = TesoriereType.body.copy(color = p.ink, textAlign = TextAlign.End))
                },
            )
            g.target?.let { CategoryBar(g.saved, it) }
            goalLine(g, today, w, lang)?.let { Txt(it, TesoriereType.small, p.secondary, Modifier.padding(top = 4.dp)) }
        }
    }
}

@Composable
private fun Recurring(s: PlanState, today: LocalDate, lang: Lang, on: PlanActions, open: String? = null) {
    val w = LocalStrings.current
    val p = LocalPalette.current
    AddHead(w.recurringExpenses, on.addRecurring)
    s.recurring.forEach { r ->
        TapRow({ on.recurring(r.id) }, Modifier.marked(r.id == open)) {
            Line2(
                {
                    Column {
                        Txt(r.name, TesoriereType.strong)
                        Txt(recurringLine(r, today, w, lang), TesoriereType.small, p.secondary)
                    }
                },
                { Txt(MoneyText.format(r.amount, lang), TesoriereType.body, align = TextAlign.End) },
            )
        }
    }
}
