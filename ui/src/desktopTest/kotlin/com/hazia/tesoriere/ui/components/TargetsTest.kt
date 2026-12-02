package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import com.hazia.tesoriere.ui.clickableUnder
import com.hazia.tesoriere.ui.clickables
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TargetsTest {
    // SPEC:R16
    @Test
    fun `every clickable component is at least 40 dp both ways`() = phoneTest {
        show {
            Column {
                PrimaryAction("Save payment, €23.40", true) {}
                PrimaryAction("Record €48.70", false) {}
                SecondaryButton("Review") {}
                QuietButton("Later") {}
                QuietButton("X") {}
                Field("Savings") {}
                Seg(listOf("Steel", "Mauve"), 0) {}
                Tick(checked = true) {}
                Tick(checked = false, duplicate = true) {}
                SpentRow("Groceries", 21240, 30000, Lang.EN) {}
                EntryRow("Coop · Via Roma", "12 Dec · receipt", "−€48.70") {}
                SettingRow("Theme", "As the device") {}
            }
        }
        assertEquals(13, clickables().size, clickables().toString())
        val small = clickableUnder()
        assertTrue(small.isEmpty(), small.toString())
    }
}
