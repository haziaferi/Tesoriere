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
}
