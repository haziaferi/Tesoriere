package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/** The 1 dp rule under a row (SPEC R16 Look: rules between rows). */
@Composable
fun Modifier.ruleBelow(): Modifier {
    val c = LocalPalette.current.rule
    return drawBehind { val h = 1.dp.toPx(); drawRect(c, Offset(0f, size.height - h), size.copy(height = h)) }
}

/** The 1 dp rule over a band, such as the bottom bar or a task's strip. */
@Composable
fun Modifier.ruleAbove(): Modifier {
    val c = LocalPalette.current.rule
    return drawBehind { drawRect(c, size = size.copy(height = 1.dp.toPx())) }
}

/**
 * Two pieces on one line, the second at the end; when the text grows so that they no longer fit
 * side by side, the second goes under the first, still at the end, instead of either being cut
 * (SPEC R16 Text size).
 */
@Composable
fun Line2(start: @Composable () -> Unit, end: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Layout({ Box { start() }; Box { end() } }, modifier.fillMaxWidth()) { (s, e), c ->
        val gap = 12.dp.roundToPx()
        val w = c.maxWidth
        val endP = e.measure(c.copy(minWidth = 0, minHeight = 0))
        val room = w - endP.width - gap
        if (room >= w / 3 && s.maxIntrinsicWidth(c.maxHeight) <= room || room >= w / 2) {
            val startP = s.measure(c.copy(minWidth = 0, maxWidth = room, minHeight = 0))
            val h = maxOf(startP.height, endP.height)
            layout(w, h) { startP.place(0, 0); endP.place(w - endP.width, 0) }
        } else {
            val startP = s.measure(c.copy(minWidth = 0, minHeight = 0))
            layout(w, startP.height + endP.height) { startP.place(0, 0); endP.place(w - endP.width, startP.height) }
        }
    }
}

/** A section's head above a list: small, semibold, secondary, with an optional figure at the end. */
@Composable
fun SectionHead(text: String, end: String? = null, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Line2(
        { Txt(text, TesoriereType.section, p.secondary) },
        { if (end != null) Txt(end, TesoriereType.section, p.secondary, align = TextAlign.End) },
        modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** A row that opens something: at least 56 dp high, 12 and 16 dp of padding, a rule below. With no [onClick] it opens nothing and is no button. */
@Composable
fun TapRow(onClick: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().heightIn(min = Dims.row).ruleBelow().then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

/** A category's spent against its plan: name, `€212.40 of €300.00`, and the bar (SPEC R16 Spent against plan). */
@Composable
fun SpentRow(name: String, spent: Money, plan: Money, lang: Lang, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TapRow(onClick, modifier) { SpentFigure(name, spent, plan, lang) }

/** [SpentRow]'s figures and bar on their own, where there is nothing to open. */
@Composable
fun SpentFigure(name: String, spent: Money, plan: Money, lang: Lang, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier) {
        Line2(
            { Txt(name, TesoriereType.strong) },
            {
                // one text, so the figure and its plan wrap together at large text sizes (R16)
                val figure = buildAnnotatedString {
                    withStyle(TesoriereType.strong.toSpanStyle()) { append(MoneyText.format(spent, lang)) }
                    append(" ")
                    withStyle(TesoriereType.small.toSpanStyle().copy(color = p.secondary)) { append(strings(lang).of(MoneyText.format(plan, lang))) }
                }
                BasicText(figure, style = TesoriereType.body.copy(color = p.ink, textAlign = TextAlign.End))
            },
        )
        CategoryBar(spent, plan)
    }
}

/** A ledger entry: the payee and its signed amount, a line under it; with no [onClick] it opens nothing. */
@Composable
fun EntryRow(title: String, line: String, amount: String, modifier: Modifier = Modifier, onClick: (() -> Unit)?) {
    val p = LocalPalette.current
    TapRow(onClick, modifier) {
        Line2({ Txt(title, TesoriereType.strong) }, { Txt(amount, TesoriereType.strong, align = TextAlign.End) })
        Txt(line, TesoriereType.small, p.secondary)
    }
}

/** A settings row: its name, and its value at the end with a chevron (SPEC R16 Pieces outside the four places). */
@Composable
fun SettingRow(name: String, value: String, modifier: Modifier = Modifier, open: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.fillMaxWidth().heightIn(min = Dims.row).then(if (open) Modifier.background(p.selected) else Modifier)
            .ruleBelow().clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Line2({ Txt(name, TesoriereType.strong) }, { Txt("$value ›", TesoriereType.small, p.secondary, align = TextAlign.End) })
    }
}
