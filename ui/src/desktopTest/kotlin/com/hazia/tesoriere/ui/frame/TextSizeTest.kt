package com.hazia.tesoriere.ui.frame

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.components.MoneyPanel
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.SpentRow
import com.hazia.tesoriere.ui.overflowingText
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.components.SettingRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.strings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TextSizeTest {
    private class Seen(val header: DpRect, val label: DpRect, val figure: DpRect)

    private fun at(scale: Float, lang: Lang = Lang.EN, check: (Seen, List<String>) -> Unit) = phoneTest {
        show(fontScale = scale, lang = lang) {
            // every word in the language under test, the longest the mockups have for each piece
            val s = strings(lang)
            val m = { c: Long -> MoneyText.format(c, lang) }
            PhoneFrame(
                s.receiptOf(1, 3) + " · " + s.closeThisReceipt, s.fromChatelaineMoreWaiting(2),
                HeaderAction(s.close, "close") {}, listOf(HeaderAction(s.later, "later") {}),
                Place.THIS_MONTH, {}, null, { PrimaryAction(s.recordRows(3, m(5100), m(4000)), true) {} },
            ) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                ) {
                    MoneyPanel(s.savings, m(482000), s.savingsLine(m(61000), 2, 52))
                    SpentRow(s.splitAcrossCategories, 9610, 8000, lang) {}
                    SettingRow(s.backupAndCopies, s.weeklyLastOn("7 Dec")) {}
                    Txt(s.closeReceiptBody(2, null, emptyList(), emptyList()))
                }
            }
        }
        check(Seen(pinned().header!!, boundsOf("place-label-REPORTS")!!, boundsOf("money-figure")!!), overflowingText())
    }

    // SPEC:R16
    @Test
    fun `at 200 percent text the header grows, nothing overflows, and the place names and figures keep their size`() {
        var normal: Seen? = null
        at(1f) { s, over -> normal = s; assertTrue(over.isEmpty(), over.toString()) }
        at(2f) { s, over ->
            assertTrue(over.isEmpty(), "clipped at 200 percent: $over")
            assertTrue(s.header.bottom - s.header.top > 117.dp, "header ${s.header.bottom - s.header.top}")
            val n = assertNotNull(normal)
            assertEquals(n.label.bottom - n.label.top, s.label.bottom - s.label.top)
            assertEquals(n.figure.bottom - n.figure.top, s.figure.bottom - s.figure.top)
        }
    }

    // SPEC:R16
    @Test
    fun `the check catches a text cut short by its box or by a line too long`() = phoneTest {
        show {
            androidx.compose.foundation.layout.Column {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.height(10.dp)) {
                    androidx.compose.foundation.text.BasicText("Spent against plan")
                }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(40.dp)) {
                    androidx.compose.foundation.text.BasicText("Backup and automatic copies", softWrap = false)
                }
            }
        }
        assertEquals(2, overflowingText().size, overflowingText().toString())
    }

    // SPEC:R16 SPEC:R07
    @Test
    fun `Italian at 200 percent text clips nothing either`() = at(2f, Lang.IT) { _, over -> assertTrue(over.isEmpty(), over.toString()) }
}
