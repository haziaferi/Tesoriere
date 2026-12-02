package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.ui.frame.Place
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the app is (SPEC R16 Navigation): one of the four places, or a screen opened over one. */
sealed interface Screen {
    data class AtPlace(val place: Place) : Screen
    data object FirstRun : Screen
    data object Settings : Screen
    data object AddPayment : Screen
    data class Split(val paymentId: String?) : Screen
    data object ReceiptReview : Screen
    data object StatementImport : Screen
    data object SciFinImport : Screen
}

/**
 * The way back (SPEC R16: no Back button; the system's back gesture on Android). A place is the
 * bottom of the stack: Settings and every task open over it, back returns to it, and back on a
 * place leaves the app. Choosing a place, from anywhere, makes it the whole stack.
 */
class Nav(start: Screen = Screen.AtPlace(Place.THIS_MONTH)) {
    private val _stack = MutableStateFlow(listOf(start))
    val stack: StateFlow<List<Screen>> = _stack.asStateFlow()
    val current: Screen get() = _stack.value.last()

    /** Opens [s] over the screen shown; a place replaces the stack. */
    fun go(s: Screen) {
        if (s is Screen.AtPlace) toPlace(s.place) else _stack.value = _stack.value + s
    }

    /** One screen back; false when a place is shown, so the host leaves the app. */
    fun back(): Boolean {
        val s = _stack.value
        if (s.size <= 1) return false
        _stack.value = s.dropLast(1)
        return true
    }

    fun toPlace(p: Place) {
        _stack.value = listOf(Screen.AtPlace(p))
    }

    /** [s] alone, with nothing to go back to: first run left for This month. */
    fun reset(s: Screen) {
        _stack.value = listOf(s)
    }
}
