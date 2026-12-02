package com.hazia.tesoriere.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.AppUi
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereTheme

/** Below this width the phone's layout is used, at or above it the PC's (SPEC R16: phone and Windows). */
val PHONE_MAX_WIDTH = 600.dp

/**
 * The whole app (SPEC R16): the theme and words in force, then the screen on top of [nav]'s stack,
 * in the phone's layout or the PC's by the window's width. While the store is read, and when it
 * could not be opened, only the page shows: how the start-up notices read is the second set of
 * mockups' (phase 2 plan, Task 5). With no Profile the app is on first run (Task 13).
 */
@Composable
fun TesoriereApp(model: AppModel, nav: Nav) {
    val ui by model.state.collectAsState()
    val stack by nav.stack.collectAsState()
    TesoriereTheme(ui.look.dark, ui.look.accent) {
        CompositionLocalProvider(LocalStrings provides ui.strings) {
            BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.page)) {
                val phone = maxWidth < PHONE_MAX_WIDTH
                val d = ui.profile
                if (!ui.loading && ui.storeOpen && d != null) Screens(ui, d, stack.last(), phone, model, nav)
            }
        }
    }
}

@Composable
private fun Screens(ui: AppUi, d: ProfileData, screen: Screen, phone: Boolean, model: AppModel, nav: Nav) {
    when (screen) {
        // the screens fill in with phase 2's tasks: the four places and Settings in PR C, the task
        // screens in PRs D and E
        else -> Unit
    }
}
