package com.hazia.tesoriere.ui.frame

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.PHONE_H
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.clickables
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.show
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PhoneFrameTest {
    private val close = HeaderAction("Close", "close") {}
    private val later = HeaderAction("Later", "later") {}

    // SPEC:R16
    @Test
    fun `the phone header is 117 dp, the bar or strip 64 and the dock 80, with a place or a task`() {
        var atPlace: com.hazia.tesoriere.ui.Pinned? = null
        phoneTest {
            show {
                PhoneFrame("Ledger", "December 2026", null, emptyList(), Place.LEDGER, {}, null,
                    { PrimaryAction("Add payment", true) {} }) { BasicText("rows") }
            }
            atPlace = pinned()
        }
        phoneTest {
            show {
                PhoneFrame("Split the payment", "Ikea", close, emptyList(), null, {}, { BasicText("€100.00 in categories") },
                    { PrimaryAction("Save", true) {} }) { BasicText("parts") }
            }
            val task = pinned()
            val p = atPlace!!
            for (q in listOf(p, task)) {
                val h = assertNotNull(q.header)
                assertEquals(32.dp, h.top)
                assertEquals(117.dp, h.bottom - h.top)
                val d = assertNotNull(q.dock)
                assertEquals((PHONE_H - 24).dp, d.bottom)
                assertEquals(80.dp, d.bottom - d.top)
            }
            val bar = assertNotNull(p.bar)
            val strip = assertNotNull(task.strip)
            assertNull(p.strip)
            assertNull(task.bar)
            assertEquals(bar, strip)
            assertEquals(64.dp, bar.bottom - bar.top)
            assertEquals(bar.bottom, p.dock!!.top)
        }
    }

    // SPEC:R16
    @Test
    fun `the dock keeps its spot when the screen has no action`() {
        var with: com.hazia.tesoriere.ui.Pinned? = null
        phoneTest {
            show { PhoneFrame("Reports", "December 2026", null, emptyList(), Place.REPORTS, {}, null, { PrimaryAction("Go", true) {} }) {} }
            with = pinned()
        }
        phoneTest {
            show { PhoneFrame("Reports", "December 2026", null, emptyList(), Place.REPORTS, {}, null, null) {} }
            assertEquals(with, pinned())
        }
    }

    // SPEC:R16
    @Test
    fun `a 3-button bar of 48 dp lifts the dock and leaves nothing tappable in either band`() = phoneTest {
        val bands = SystemBands(32.dp, 48.dp)
        show(bands = bands) {
            PhoneFrame("Receipt 1 of 3", "From Chatelaine", close, listOf(later), Place.THIS_MONTH, {}, null,
                { PrimaryAction("Record €48.70", true) {} }) { BasicText("lines") }
        }
        assertEquals((PHONE_H - 48).dp, pinned().dock!!.bottom)
        val outside = clickables().filter { (_, r) -> r.top < 32.dp || r.bottom > (PHONE_H - 48).dp }
        assertTrue(outside.isEmpty(), outside.toString())
        assertTrue(clickables().size >= 7, clickables().toString())
    }

    // SPEC:R16
    @Test
    fun `the title keeps one place with and without a Close and a line`() {
        var bare: androidx.compose.ui.unit.DpRect? = null
        phoneTest {
            show { PhoneFrame("Plan", null, null, emptyList(), Place.PLAN, {}, null, null) {} }
            bare = boundsOf("title")
        }
        phoneTest {
            show { PhoneFrame("Plan", "December 2026", close, listOf(later), null, {}, null, null) {} }
            assertEquals(bare, boundsOf("title"))
            assertEquals(16.dp, bare!!.left)
        }
    }

    // SPEC:R16
    @Test
    fun `the mockups' bands are 32 and 24 dp`() = assertEquals(SystemBands(32.dp, 24.dp), MOCKUP_BANDS)
}
