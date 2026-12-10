package com.hazia.tesoriere.ui.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.components.HeaderTxt
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleAbove
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * The system keyboard's height from the window's foot, set by a test; null reads the device's
 * (SPEC R16 Typing an amount). None on Windows.
 */
val LocalKeyboard: ProvidableCompositionLocal<Dp?> = staticCompositionLocalOf { null }

/** A button in a header: Close on the left on the phone; Later, Settings or Search on the right. Off while [enabled] is false. */
data class HeaderAction(val label: String, val testTag: String, val enabled: Boolean, val onClick: () -> Unit) {
    constructor(label: String, testTag: String, onClick: () -> Unit) : this(label, testTag, true, onClick)
}

fun Strings.placeName(p: Place): String = when (p) {
    Place.THIS_MONTH -> thisMonth
    Place.LEDGER -> ledger
    Place.PLAN -> plan
    Place.REPORTS -> reports
}

/**
 * One phone layout for every screen (SPEC R16): the status bar's band, the header in three rows
 * (buttons, title, its line, each always there), the content, then the bottom bar on a place
 * screen ([place] set) or a strip of the same height holding the task's own controls or totals,
 * then the screen's one action in one fixed spot (empty when [action] is null), then the gesture
 * bar's band. Nothing tappable sits in either band.
 */
@Composable
fun PhoneFrame(
    title: CharSequence,
    line: CharSequence?,
    left: HeaderAction?,
    right: List<HeaderAction>,
    place: Place?,
    onPlace: (Place) -> Unit,
    strip: (@Composable RowScope.() -> Unit)?,
    action: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    val bands = LocalSystemBands.current
    Column(Modifier.fillMaxSize().background(p.page).padding(start = bands.start, end = bands.end)) {
        Spacer(Modifier.height(bands.top))
        PhoneHeader(title, line, left, right)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        // the system keyboard, while it is up, takes the bottom band and the action sits on it; the
        // bar or strip steps aside and nothing else moves (SPEC R16 Typing an amount)
        val keyboard = LocalKeyboard.current ?: with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
        val typing = keyboard > bands.bottom
        if (!typing) { if (place != null) BottomBar(place, onPlace) else Strip(strip) }
        Box(
            Modifier.fillMaxWidth().heightIn(min = Dims.dock).testTag("dock").padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) { action?.invoke() }
        Spacer(Modifier.height(if (typing) keyboard else bands.bottom))
    }
}

@Composable
private fun PhoneHeader(title: CharSequence, line: CharSequence?, left: HeaderAction?, right: List<HeaderAction>) {
    val p = LocalPalette.current
    // 4 + 48 + 8 + 28 + 20 + 8 + the 1 dp rule = 117 dp at 100 % text (SPEC R16 Screen header)
    Column(Modifier.fillMaxWidth().testTag("header").ruleBelow().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 9.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = Dims.control), verticalAlignment = Alignment.CenterVertically) {
            if (left != null) QuietButton(left.label, left.enabled, Modifier.offset(x = (-8).dp).testTag(left.testTag), left.onClick)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                right.forEach { QuietButton(it.label, it.enabled, Modifier.testTag(it.testTag), it.onClick) }
            }
        }
        // a name too long for one line is cut in the middle, so the header keeps its height (SPEC R16
        // Screen header); the title and line end at the 16 dp margin, the buttons' row 8 dp further
        HeaderTxt(title, TesoriereType.title, modifier = Modifier.padding(top = 8.dp, end = 8.dp).heightIn(min = 28.dp), textModifier = Modifier.testTag("title"))
        HeaderTxt(line ?: "", TesoriereType.small, p.secondary, Modifier.padding(end = 8.dp).heightIn(min = 20.dp), Modifier.testTag("header-line"))
    }
}

@Composable
private fun BottomBar(selected: Place, onPlace: (Place) -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dims.strip).testTag("bar").background(p.page).ruleAbove()
            .padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Place.entries.forEach { place ->
            val on = place == selected
            Box(
                Modifier.weight(1f).heightIn(min = Dims.control).testTag("place-$place")
                    .selectable(on, role = Role.Tab) { onPlace(place) }
                    .then(if (on) Modifier.clip(TesoriereShapes.cutSmall).background(p.selected).drawBehind {
                        drawRect(p.accent, size = size.copy(height = 3.dp.toPx()))
                    } else Modifier)
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                FixedTextSize {
                    Txt(
                        s.placeName(place),
                        TesoriereType.small.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, lineHeight = TesoriereType.small.fontSize * 1.2f),
                        if (on) p.ink else p.secondary,
                        Modifier.testTag("place-label-$place"),
                        TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun Strip(content: (@Composable RowScope.() -> Unit)?) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dims.strip).testTag("strip").background(p.page).ruleAbove()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content?.invoke(this) }
}
