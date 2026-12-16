package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.paneTitle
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
 * headline figure at its fixed size (R16 Text size), a small line under it, and the [action] it has.
 */
@Composable
fun MoneyPanel(label: String, figure: String, line: String?, modifier: Modifier = Modifier, title: String? = null, action: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    Column(modifier.fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface).padding(16.dp)) {
        Txt(label, TesoriereType.small, p.secondary)
        if (title != null) Txt(title, TesoriereType.title)
        FixedTextSize { Txt(figure, TesoriereType.figure, modifier = Modifier.testTag("money-figure")) }
        if (line != null) Txt(line, TesoriereType.small, p.secondary)
        action?.invoke()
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

/** The least height a question's text keeps above its buttons, its title and about three lines at any text size. */
private val READING_ROOM = 120.sp

/** The questions shown, the newest last: the only one that holds the focus. */
private val questions = mutableStateListOf<Any>()

/**
 * A question over the screen, on the scrim (SPEC R16 Receipt review, R33): its title, the body,
 * then the way to stay as the primary action and the way to leave as a quiet button. [middle] is a
 * second way through, outlined between them (mockup `trash-goal`). The text scrolls when it does not
 * fit, the buttons in view; where they would leave it less than [READING_ROOM] all scrolls together.
 * The buttons wait while not [enabled], and [failed] says the last write was not stored. It takes the
 * focus and keeps it: the keyboard of the field typed into goes, and Tab stays in the question.
 */
@Composable
fun ConfirmDialog(
    title: String, body: String, stay: String, leave: String, onStay: () -> Unit, onLeave: () -> Unit,
    middle: Pair<String, () -> Unit>? = null, enabled: Boolean = true, failed: Boolean = false,
) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    val me = remember { Any() }
    DisposableEffect(me) { questions += me; onDispose { questions -= me } }
    val newest = questions.lastOrNull() === me
    // taken again once its buttons come back: a button that goes off while a write runs lets the focus go
    LaunchedEffect(newest, enabled) { if (newest) focus.requestFocus() }
    var buttons by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(p.scrim)
            // the scrim takes touches so nothing under it reacts, and is no control of its own
            .pointerInput(Unit) { detectTapGestures {} }
            // named, so TalkBack says the question and finds nothing under it
            .semantics { paneTitle = title }
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val together = maxHeight - 48.dp - buttons < with(density) { READING_ROOM.toDp() }
        Column(
            Modifier.widthIn(max = 400.dp).fillMaxWidth().clip(TesoriereShapes.cut).background(p.surface)
                .border(1.dp, p.edge, TesoriereShapes.cut).semantics { dialog() }
                .focusRequester(focus).focusProperties { onExit = { if (questions.lastOrNull() === me) cancelFocusChange() } }.focusable()
                .then(if (together) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(24.dp),
        ) {
            Column(if (together) Modifier else Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Txt(title, TesoriereType.title)
                Txt(body, modifier = Modifier.padding(top = 8.dp))
                if (failed) SaveFailedLine(Modifier.padding(top = 8.dp))
            }
            Column(Modifier.onSizeChanged { buttons = with(density) { it.height.toDp() } }.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryAction(stay, enabled, onClick = onStay)
                middle?.let { (label, act) -> SecondaryButton(label, enabled, Modifier.fillMaxWidth(), act) }
                // its label lines up with the buttons over it
                QuietButton(leave, enabled, Modifier.offset(x = (-8).dp), onLeave)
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
