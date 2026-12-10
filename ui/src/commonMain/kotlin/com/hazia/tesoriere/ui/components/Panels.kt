package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazia.tesoriere.ui.frame.FixedTextSize
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * A money surface (SPEC R16 Look): the raised surface with the cut corner, a small label, the
 * headline figure at its fixed size (R16 Text size) and a small line under it.
 */
@Composable
fun MoneyPanel(label: String, figure: String, line: String?, modifier: Modifier = Modifier, title: String? = null) {
    val p = LocalPalette.current
    Column(modifier.fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface).padding(16.dp)) {
        Txt(label, TesoriereType.small, p.secondary)
        if (title != null) Txt(title, TesoriereType.title)
        FixedTextSize { Txt(figure, TesoriereType.figure, modifier = Modifier.testTag("money-figure")) }
        if (line != null) Txt(line, TesoriereType.small, p.secondary)
    }
}

/** The placeholder monogram (SPEC R16 App icon): an ink square with the cut corner and a T in the page colour. */
@Composable
fun Monogram(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.size(size).clip(if (size > 48.dp) TesoriereShapes.mark else TesoriereShapes.cutSmall).background(p.ink), contentAlignment = Alignment.Center) {
        FixedTextSize { Txt("T", TesoriereType.title.copy(fontSize = (size.value / 2).sp, lineHeight = (size.value / 2).sp), p.page) }
    }
}

/**
 * A question over the screen, on the scrim (SPEC R16 Receipt review, R33): its title, the body,
 * then the way to stay as the primary action and the way to leave as a quiet button.
 */
@Composable
fun ConfirmDialog(title: String, body: String, stay: String, leave: String, onStay: () -> Unit, onLeave: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxSize().background(p.scrim)
            // the scrim takes touches so nothing under it reacts, and is no control of its own
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 400.dp).fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface)
                .border(1.dp, p.edge, TesoriereShapes.cut).semantics { dialog() }.padding(24.dp),
        ) {
            Txt(title, TesoriereType.title)
            Txt(body, modifier = Modifier.padding(top = 8.dp))
            Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryAction(stay, true, onClick = onStay)
                QuietButton(leave, onClick = onLeave)
            }
        }
    }
}

/**
 * A short prompt on the PC (SPEC R16 PC layout): a dialog over the screen it came from, sized to its
 * content: title, line, the body, then the action and Close. The Sci-Fin import's password and
 * refusals and the statement's refusal (mockups `scifin-*`, `statement-no-rows`).
 */
@Composable
fun PromptDialog(title: String, line: String, action: @Composable () -> Unit, onClose: () -> Unit, behind: @Composable () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize()) {
        behind()
        Box(
            Modifier.fillMaxSize().background(p.scrim).pointerInput(Unit) { detectTapGestures {} }.padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface)
                    .border(1.dp, p.edge, TesoriereShapes.cut).semantics { dialog() }.verticalScroll(rememberScrollState()).padding(24.dp),
            ) {
                Txt(title, TesoriereType.title)
                Txt(line, TesoriereType.small, p.secondary)
                body()
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CompositionLocalProvider(LocalPrimaryWidth provides Modifier.fillMaxWidth()) { action() }
                    QuietButton(s.close, Modifier.testTag("close"), onClose)
                }
            }
        }
    }
}
