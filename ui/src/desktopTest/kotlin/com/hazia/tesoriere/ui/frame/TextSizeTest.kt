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
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TextSizeTest {
    private class Seen(val header: DpRect, val label: DpRect, val figure: DpRect)

    private fun at(scale: Float, lang: Lang = Lang.EN, check: (Seen, List<String>) -> Unit) = phoneTest {
        show(fontScale = scale, lang = lang) {
            PhoneFrame(
                "Receipt 1 of 3 from a store with a long name", "From Chatelaine · 2 more waiting",
                HeaderAction("Close", "close") {}, listOf(HeaderAction("Later", "later") {}),
                Place.THIS_MONTH, {}, null, { PrimaryAction("Record 3 rows: €51.00 out, €40.00 in", true) {} },
            ) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                ) {
                    MoneyPanel("Savings", "€4,820.00", "€610.00 held in 2 goals · covers about 52 days")
                    SpentRow("Household and cleaning products", 9610, 8000, Lang.EN) {}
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
