package com.hazia.tesoriere.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/** The ways out of a place screen: another place, from the bottom bar or the rail, and Settings (SPEC R16 Navigation). */
data class PlaceNav(val onPlace: (Place) -> Unit, val onSettings: () -> Unit) {
    companion object {
        val NONE = PlaceNav({}, {})
    }
}

/** The PC's columns under the header (mockup.css `.cols`): 32 dp apart and from the sides, 24 dp from the foot. */
@Composable
fun PcCols(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(32.dp),
    content = content,
)

/** A row that opens nothing: a name and a figure at the end, a rule below (the mockups' `row rule-b line2`). */
@Composable
fun FigureRow(name: String, figure: String, strong: Boolean = false, modifier: Modifier = Modifier) {
    val style = if (strong) TesoriereType.strong else TesoriereType.body
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
        Line2({ Txt(name, style) }, { Txt(figure, style, LocalPalette.current.ink, align = TextAlign.End) })
    }
}
