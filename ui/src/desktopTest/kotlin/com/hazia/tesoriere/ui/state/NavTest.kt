package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.ui.frame.Place
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavTest {
    // SPEC:R16
    @Test
    fun `back from Settings and from a task returns to the place, and from a place leaves the app`() {
        val nav = Nav()
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
        assertFalse(nav.back(), "back on This month leaves the app")

        nav.toPlace(Place.LEDGER)
        nav.go(Screen.Settings)
        assertTrue(nav.back())
        assertEquals(Screen.AtPlace(Place.LEDGER), nav.current)

        nav.go(Screen.AddPayment)
        nav.go(Screen.Split(null))
        assertTrue(nav.back())
        assertTrue(nav.back())
        assertEquals(Screen.AtPlace(Place.LEDGER), nav.current)
        assertFalse(nav.back(), "back on a place leaves the app")
        assertEquals(listOf<Screen>(Screen.AtPlace(Place.LEDGER)), nav.stack.value)
    }

    // SPEC:R16
    @Test
    fun `a place chosen from a task replaces the whole stack`() {
        val nav = Nav()
        nav.go(Screen.ReceiptReview)
        nav.go(Screen.AtPlace(Place.PLAN))
        assertEquals(listOf<Screen>(Screen.AtPlace(Place.PLAN)), nav.stack.value)
    }

    // SPEC:R16
    @Test
    fun `first run is left for This month and cannot be come back to`() {
        val nav = Nav(Screen.FirstRun)
        nav.reset(Screen.AtPlace(Place.THIS_MONTH))
        assertFalse(nav.back())
        assertEquals(Screen.AtPlace(Place.THIS_MONTH), nav.current)
    }

    // SPEC:R16 SPEC:R33
    @Test
    fun `the back gesture is offered to the screen shown first, and a step of the review goes back as usual`() {
        val nav = Nav()
        val asked = mutableListOf<Screen>()
        nav.onSystemBack = { s -> asked += s; s == Screen.ReceiptReview }
        nav.go(Screen.ReceiptReview)
        nav.go(Screen.ReceiptStep(ReceiptStepKind.SOURCE))
        assertTrue(nav.systemBack())
        assertEquals(Screen.ReceiptReview, nav.current, "the step closes")
        assertTrue(nav.systemBack())
        assertEquals(Screen.ReceiptReview, nav.current, "the review took the gesture: it leaves through its own Close")
        assertEquals(listOf(Screen.ReceiptStep(ReceiptStepKind.SOURCE), Screen.ReceiptReview), asked)
    }

    // SPEC:R16 (code review 2026-12-07, H1)
    @Test
    fun `a panel opened over a panel of its kind replaces it, and back returns to the screen under both`() {
        val nav = Nav()
        nav.go(Screen.ReceiptReview)
        nav.panel(Screen.ReceiptStep(ReceiptStepKind.SOURCE))
        nav.panel(Screen.ReceiptStep(ReceiptStepKind.LINK, chatelaineId = "c-1"))
        assertEquals(listOf(Screen.AtPlace(Place.THIS_MONTH), Screen.ReceiptReview, Screen.ReceiptStep(ReceiptStepKind.LINK, chatelaineId = "c-1")), nav.stack.value)
        assertTrue(nav.back())
        assertEquals(Screen.ReceiptReview, nav.current)
        nav.toPlace(Place.THIS_MONTH)
        nav.go(Screen.StatementImport)
        nav.panel(Screen.StatementStep(StatementStepKind.CATEGORY, "r-1"))
        nav.panel(Screen.StatementStep(StatementStepKind.DIFFERENCE, "r-2"))
        assertEquals(listOf(Screen.AtPlace(Place.THIS_MONTH), Screen.StatementImport, Screen.StatementStep(StatementStepKind.DIFFERENCE, "r-2")), nav.stack.value)
    }
}
