package com.hazia.tesoriere.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.SystemBands
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.strings
import com.hazia.tesoriere.ui.theme.Accent
import com.hazia.tesoriere.ui.theme.TesoriereTheme

/** The mockups' viewports (tools/render_screens.py): the phone at 412 x 915 dp, the PC at 1280 x 800 dp. */
const val PHONE_W = 412
const val PHONE_H = 915
const val PC_W = 1280
const val PC_H = 800

/** The mockups' system bands: a 32 dp status bar and a 24 dp gesture bar. */
val MOCKUP_BANDS = SystemBands(32.dp, 24.dp)

/** A test in a window the size of the phone mockups, at density 1, so a pixel is a dp. */
@OptIn(ExperimentalTestApi::class)
fun phoneTest(block: suspend DesktopComposeUiTest.() -> Unit) = runDesktopComposeUiTest(PHONE_W, PHONE_H, block = block)

/** A test in a window the size of the PC mockups. */
@OptIn(ExperimentalTestApi::class)
fun pcTest(block: suspend DesktopComposeUiTest.() -> Unit) = runDesktopComposeUiTest(PC_W, PC_H, block = block)

/** [content] in Tesoriere's theme and words, with the device's text size at [fontScale] and the system [bands]. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.show(
    fontScale: Float = 1f,
    bands: SystemBands = MOCKUP_BANDS,
    dark: Boolean = false,
    accent: Accent = Accent.STEEL,
    lang: Lang = Lang.EN,
    content: @Composable () -> Unit,
) = setContent {
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(d.density, fontScale),
        LocalSystemBands provides bands,
        LocalStrings provides strings(lang),
    ) {
        TesoriereTheme(dark, accent, content)
    }
}

/** The pinned elements' bounds in dp; null where the screen has none. */
data class Pinned(val header: DpRect?, val bar: DpRect?, val strip: DpRect?, val dock: DpRect?, val rail: DpRect?)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.boundsOf(tag: String): DpRect? =
    onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, tag), useUnmergedTree = true)
        .fetchSemanticsNodes().firstOrNull()?.let { dp(it) }

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.dp(n: SemanticsNode): DpRect = with(density) {
    val r = n.boundsInRoot
    DpRect(r.left.toDp(), r.top.toDp(), r.right.toDp(), r.bottom.toDp())
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.pinned() = Pinned(boundsOf("header"), boundsOf("bar"), boundsOf("strip"), boundsOf("dock"), boundsOf("rail"))

/** Every clickable node narrower or shorter than [min], named by its text or tag. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.clickableUnder(min: Dp = 40.dp): List<String> =
    onAllNodes(hasClickAction()).fetchSemanticsNodes()
        .map { it to dp(it) }
        .filter { (_, r) -> r.right - r.left < min - 0.5.dp || r.bottom - r.top < min - 0.5.dp }
        .map { (n, r) -> "${label(n)} ${r.right - r.left} x ${r.bottom - r.top}" }

/** Every clickable node, with its bounds. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.clickables(): List<Pair<String, DpRect>> =
    onAllNodes(hasClickAction()).fetchSemanticsNodes().map { label(it) to dp(it) }

/**
 * Every text that is cut: a line running past its box, lines below its box, or the box itself
 * clipped by a parent. (TextLayoutResult.didOverflowWidth is not used: the paragraph is laid out
 * at the widest the constraints allow while the box shrinks to the text, so it is true for any
 * short text. Visible bounds are not used either: they are clipped by scrolling.)
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.overflowingText(): List<String> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes().mapNotNull { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val t = results.firstOrNull() ?: return@mapNotNull null
            // a line's own width: its left and right are placed in the paragraph, which may be wider than the box
            val linePast = (0 until t.lineCount).any { t.getLineRight(it) - t.getLineLeft(it) > t.size.width + 0.5f }
            // the text's own box, unclipped: a row scrolled out of view is not cut
            val clipped = n.size.height < t.size.height || n.size.width < t.size.width
            if (t.didOverflowHeight || linePast || clipped) "${label(n)} (lines past ${linePast}, height ${t.didOverflowHeight}, clipped $clipped)" else null
        }

private fun label(n: SemanticsNode): String =
    n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString { it.text }
        ?: n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
        ?: "node ${n.id}"
