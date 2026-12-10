package com.hazia.tesoriere.ui.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.components.HeaderTxt
import com.hazia.tesoriere.ui.components.LocalPrimaryWidth
import com.hazia.tesoriere.ui.components.Monogram
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * One PC layout for every screen (SPEC R16): the side rail (monogram, the four places, Settings
 * in the corner), and beside it the header, 96 dp, with the title and its line on the left and
 * the screen's buttons on the right, over the content. Without [places] the rail keeps its width and
 * the monogram but shows no place and no Settings: there is nowhere to go, as on first run before a
 * Profile exists (PR D gap fixes, 5a).
 */
@Composable
fun PcFrame(
    title: CharSequence,
    line: CharSequence?,
    actions: @Composable RowScope.() -> Unit,
    place: Place?,
    onPlace: (Place) -> Unit,
    onSettings: () -> Unit,
    places: Boolean = true,
    content: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    // none on Windows; on a large Android screen, which gets this layout, the system bars' bands
    // stay clear on every side (SPEC R16)
    val bands = LocalSystemBands.current
    Row(Modifier.fillMaxSize().background(p.page).padding(start = bands.start, end = bands.end, top = bands.top, bottom = bands.bottom)) {
        Rail(place, onPlace, onSettings, places)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Dims.pcHeader).testTag("header")
                    .padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.heightIn(min = 32.dp), contentAlignment = Alignment.CenterStart) {
                        HeaderTxt(title, TesoriereType.title, textModifier = Modifier.testTag("title"))
                    }
                    HeaderTxt(line ?: "", TesoriereType.small, p.secondary, Modifier.heightIn(min = 20.dp), Modifier.testTag("header-line"))
                }
                CompositionLocalProvider(LocalPrimaryWidth provides Modifier.widthIn(min = 344.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
}

@Composable
private fun Rail(selected: Place?, onPlace: (Place) -> Unit, onSettings: () -> Unit, places: Boolean) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Column(
        Modifier.width(Dims.rail).fillMaxHeight().testTag("rail")
            .drawBehind { val w = 1.dp.toPx(); drawRect(p.rule, Offset(size.width - w, 0f), size.copy(width = w)) }
            .padding(horizontal = 8.dp, vertical = 16.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(Dims.railPlace), contentAlignment = Alignment.Center) { Monogram() }
        Spacer(Modifier.height(8.dp))
        if (!places) return@Column
        Place.entries.forEach { place ->
            val on = place == selected
            Box(
                Modifier.fillMaxWidth().heightIn(min = Dims.railPlace).testTag("place-$place")
                    .selectable(on, role = Role.Tab) { onPlace(place) }
                    .then(if (on) Modifier.clip(TesoriereShapes.cutSmall).background(p.selected).drawBehind {
                        drawRect(p.accent, size = size.copy(width = 3.dp.toPx()))
                    } else Modifier)
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                FixedTextSize {
                    Txt(
                        s.placeName(place),
                        TesoriereType.small.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, lineHeight = TesoriereType.small.fontSize * 1.2f),
                        if (on) p.ink else p.secondary, Modifier.testTag("place-label-$place"), TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("place-settings").clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) {
            FixedTextSize { Txt(s.settings, TesoriereType.small, p.secondary, align = TextAlign.Center) }
        }
    }
}
