package com.hazia.tesoriere.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The frame a screen sits in: at one of the four places, or a task's strip (Settings on the phone). */
data class FrameKind(val place: Place?)

/** The pinned elements of the bare frame of [kind], to hold a screen's against (SPEC R16). */
@OptIn(ExperimentalTestApi::class)
private fun reference(phone: Boolean, kind: FrameKind): Pinned {
    var p: Pinned? = null
    val bare: @Composable () -> Unit = {
        if (phone) PhoneFrame("x", null, null, emptyList(), kind.place, {}, null, null) {}
        else PcFrame("x", null, {}, kind.place, {}, {}) {}
    }
    if (phone) phoneTest { show(content = bare); p = pinned() } else pcTest { show(content = bare); p = pinned() }
    return p!!
}

/**
 * Every check R16 asks of a screen (phase 2 plan, Task 7's screen test): at phone and PC sizes, in
 * both themes and both languages, the pinned elements stand where the bare frame has them, no
 * clickable is under 40 dp and no text is cut; at 200 % text on the phone nothing is cut and the
 * bar and the action's spot keep their place, while a strip's text follows the text size and the
 * strip grows upwards with it, standing on the action's spot, as the header grows with the text
 * (owner's default, 2026-12-03). [texts] must show in each language. With [dockGrows], the action's
 * spot holds more than the action, such as the split editor's note, and grows upwards: its foot
 * stays, and the strip, at its own height, stands on it.
 */
@OptIn(ExperimentalTestApi::class)
fun checkScreen(
    kind: FrameKind,
    texts: (Lang) -> List<String> = { emptyList() },
    dockGrows: Boolean = false,
    screen: @Composable (phone: Boolean, lang: Lang) -> Unit,
) {
    for (phone in listOf(true, false)) {
        val ref = reference(phone, kind)
        for (dark in listOf(false, true)) for (lang in Lang.entries) {
            val run: suspend androidx.compose.ui.test.DesktopComposeUiTest.() -> Unit = {
                show(dark = dark, lang = lang) { screen(phone, lang) }
                val where = "${if (phone) "phone" else "PC"}, ${if (dark) "dark" else "light"}, $lang"
                val p = pinned()
                if (dockGrows && phone) {
                    assertEquals(ref.copy(strip = null, dock = null), p.copy(strip = null, dock = null), "pinned elements, $where")
                    assertEquals(ref.dock!!.bottom, p.dock!!.bottom, "action's spot's foot, $where")
                    assertEquals(ref.strip!!.bottom - ref.strip.top, p.strip!!.bottom - p.strip.top, "strip height, $where")
                    assertEquals(p.dock.top, p.strip.bottom, "strip on the action's spot, $where")
                } else {
                    assertEquals(ref, p, "pinned elements, $where")
                }
                val small = clickableUnder()
                assertTrue(small.isEmpty(), "under 40 dp, $where: $small")
                val cut = overflowingText()
                assertTrue(cut.isEmpty(), "cut text, $where: $cut")
                for (t in texts(lang)) {
                    assertTrue(onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "\"$t\" not shown, $where")
                }
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
    }
    for (lang in Lang.entries) phoneTest {
        val ref = reference(true, kind)
        show(fontScale = 2f, lang = lang) { screen(true, lang) }
        val cut = overflowingText()
        assertTrue(cut.isEmpty(), "cut at 200 percent, $lang: $cut")
        // R16 keeps the place names and figures at 100 %; the action's label may grow its spot, which
        // stays on the gesture band, with the bar at its own height, or the strip grown with its text,
        // right on top of it
        val p = pinned()
        val band = (p.bar ?: p.strip)!!
        val refBand = (ref.bar ?: ref.strip)!!
        assertEquals(ref.dock!!.bottom, p.dock!!.bottom, "action's spot at 200 percent, $lang")
        if (p.bar != null) assertEquals(refBand.bottom - refBand.top, band.bottom - band.top, "bar height at 200 percent, $lang")
        else assertTrue(band.bottom - band.top >= refBand.bottom - refBand.top, "strip at least its height at 200 percent, $lang")
        assertEquals(p.dock.top, band.bottom, "bar or strip on the action's spot at 200 percent, $lang")
    }
}

/**
 * The header's line holding a name cut in the middle (SPEC R16 Screen header, owner 2026-12-10):
 * one "…" in it, the line's [start] and [end] kept, the whole [full] text its content description,
 * at most [lines] lines, and its right edge at or before [right]. Returns the line shown.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.checkCutLine(full: String, start: String, end: String, right: Dp, where: String, lines: Int = 1): String {
    val node = onAllNodes(hasTestTag("header-line"), useUnmergedTree = true).fetchSemanticsNodes().single()
    val results = mutableListOf<TextLayoutResult>()
    node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
    val layout = results.single()
    val shown = layout.layoutInput.text.text
    assertEquals(1, shown.count { it == '…' }, "one cut, $where: $shown")
    assertTrue(shown.startsWith(start) && shown.endsWith(end), "start and end kept, $where: $shown")
    assertTrue(layout.lineCount <= lines, "at most $lines line(s), $where: ${layout.lineCount}, $shown")
    assertEquals(listOf(full), node.config.getOrNull(SemanticsProperties.ContentDescription), "the whole line read, $where")
    val r = dp(node).right
    assertTrue(r <= right + 0.5.dp, "line ends at $r, past $right, $where: $shown")
    return shown
}
