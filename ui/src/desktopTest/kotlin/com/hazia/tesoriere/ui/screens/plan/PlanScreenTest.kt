package com.hazia.tesoriere.ui.screens.plan

import androidx.compose.ui.test.ExperimentalTestApi
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.text.Lang
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlanScreenTest {
    private val state = planState(MockupData.profile, MockupData.today).copy(nextMonth = "2027-01")
    private val on = PlanActions({}, {}, {}, {}, {}, {}, PlaceNav.NONE)

    // SPEC:R16
    @Test
    fun `Plan keeps the frame's pinned elements, its targets and its text at every size, theme and language`() =
        checkScreen(FrameKind(Place.PLAN), texts = { lang ->
            if (lang == Lang.EN) listOf("Categories", "Groceries", "€300.00", "Start January")
            else listOf("Categorie", "300,00 €", "Inizia gennaio")
        }) { phone, lang -> PlanScreen(state, MockupData.today, phone, lang, on) }

    // SPEC:R16 SPEC:R70
    @Test
    fun `with no month to start the action's spot stays and holds nothing`() = phoneTest {
        show { PlanScreen(state.copy(nextMonth = null), MockupData.today, true, Lang.EN, on) }
        val dock = boundsOf("dock")!!
        assertTrue(onAllNodes(androidx.compose.ui.test.hasText("Start", substring = true)).fetchSemanticsNodes().isEmpty())
        assertTrue(dock.bottom.value > 0)
    }
}
