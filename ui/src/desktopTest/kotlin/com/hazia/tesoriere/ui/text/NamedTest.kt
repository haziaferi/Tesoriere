package com.hazia.tesoriere.ui.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.components.HeaderTxt
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A header's names cut in the middle (SPEC R16 Screen header, owner 2026-12-10): only a name the
 * user, a bank or another app gave is cut, keeping its start and end around one "…", until the
 * text fits on one line; the app's own words never are.
 */
@OptIn(ExperimentalTestApi::class)
class NamedTest {
    private val file = "movimenti-conto-corrente-ordinario-famiglia-dicembre-2026.csv"

    // SPEC:R16
    @Test
    fun `a text built with names marks where each name stands, the words around it unchanged`() {
        val n = Named.of { name -> En.statementLine(name(file), "1–14 December", 6) }
        assertEquals(En.statementLine(file, "1–14 December", 6), n.text)
        assertEquals(listOf(0 until file.length), n.names)
        // Italian's "ad" before a vowel still reads the name's first letter
        val it = Named.of { name -> It.toPairWith(name("ESSELUNGA MI 22"), "10 dic") }
        assertEquals("Da abbinare ad ESSELUNGA MI 22, 10 dic", it.text)
        assertEquals("ESSELUNGA MI 22", it.text.substring(it.names.single()))
        val two = Named.of { name -> En.dot(En.forAYear(name("Car insurance"), "€462.00"), En.inProfile(name("Main"))) }
        assertEquals("For Car insurance, €462.00 a year · in Profile “Main”", two.text)
        assertEquals(listOf("Car insurance", "Main"), two.names.map { two.text.substring(it) })
    }

    // SPEC:R16
    @Test
    fun `a name too long is cut in its middle, its start and end kept, and the fixed words untouched`() {
        val n = Named.of { name -> En.statementLine(name(file), "1–14 December", 6) }
        val shown = n.fitted { it.length <= 50 }
        assertTrue(shown.length <= 50, shown)
        assertEquals(1, shown.count { it == '…' }, shown)
        assertTrue(shown.endsWith(" · 1–14 December · 6 rows"), shown)
        val cut = shown.removeSuffix(" · 1–14 December · 6 rows")
        val (head, tail) = cut.split('…')
        assertTrue(head.length >= 3 && file.startsWith(head), cut)
        assertTrue(tail.length >= 3 && file.endsWith(tail), cut)
        // as long as it can be: one more character would not fit
        assertTrue(shown.length >= 49, shown)
    }

    // SPEC:R16
    @Test
    fun `a text that fits, or with no name, is shown whole`() {
        val n = Named.of { name -> En.statementLine(name("movimenti.csv"), "1 December", 1) }
        assertEquals(n.text, n.fitted { it.length <= 50 })
        val words = Named(En.thisMonth, emptyList())
        assertEquals(En.thisMonth, words.fitted { false })
    }

    // SPEC:R16
    @Test
    fun `of several names the longest is cut first, and each cut has its own mark`() {
        val n = Named.of { name -> En.dot(En.forAYear(name("Car insurance with theft and fire cover"), "€462.00"), En.inProfile(name("Main"))) }
        val shown = n.fitted { it.length <= 54 }
        assertTrue(shown.length <= 54, shown)
        assertTrue(shown.endsWith(", €462.00 a year · in Profile “Main”"), shown)
        assertEquals(1, shown.count { it == '…' }, shown)
        val both = Named.of { name -> En.dot(name("A very long first name of a bank row"), name("A second long name given by another app")) }
        val cut = both.fitted { it.length <= 40 }
        assertTrue(cut.length <= 40, cut)
        assertEquals(2, cut.count { it == '…' }, cut)
        assertTrue(cut.startsWith("A v") && cut.contains(" · A s") && cut.endsWith("app"), cut)
    }

    // SPEC:R16 SPEC:R07
    @Test
    fun `when even the shortest cut does not fit, the text is shown whole, to wrap as the text size asks`() {
        val n = Named.of { name -> En.statementLine(name(file), "1–14 December", 6) }
        assertEquals(n.text, n.fitted { it.length <= 20 })
    }

    // SPEC:R16
    @Test
    fun `on screen the cut is measured at the width and text size, and the whole text stays for a screen reader`() {
        val n = Named.of { name -> En.statementLine(name(file), "1–14 December", 6) }
        for (scale in listOf(1f, 1.3f)) phoneTest {
            show(fontScale = scale) { Box(Modifier.width(300.dp)) { HeaderTxt(n, TesoriereType.small, modifier = Modifier.testTag("t")) } }
            val node = onNodeWithTag("t").fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val layout = results.single()
            val shown = layout.layoutInput.text.text
            assertEquals(1, layout.lineCount, "$scale: $shown")
            assertTrue('…' in shown && shown.endsWith(" · 1–14 December · 6 rows"), "$scale: $shown")
            assertEquals(listOf(n.text), node.config.getOrNull(SemanticsProperties.ContentDescription), "$scale")
        }
        phoneTest {
            val short = Named.of { name -> En.statementLine(name("movimenti.csv"), "1 December", 1) }
            show { Box(Modifier.width(300.dp)) { HeaderTxt(short, TesoriereType.small, modifier = Modifier.testTag("t")) } }
            val node = onNodeWithTag("t").fetchSemanticsNode()
            assertEquals(short.text, node.config[SemanticsProperties.Text].single().text)
            assertNull(node.config.getOrNull(SemanticsProperties.ContentDescription))
        }
    }
}
