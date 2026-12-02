package com.hazia.tesoriere.ui.frame

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The pinned elements' sizes at 100 % text (SPEC R16): they keep their place and size on every screen. */
object Dims {
    val phoneHeader = 117.dp
    val pcHeader = 96.dp
    val dock = 80.dp
    val strip = 64.dp
    val rail = 104.dp
    /** The floor for every tap target, on phone and PC (Chatelaine's). */
    val minTarget = 40.dp
    /** The primary action's height. */
    val primaryHeight = 56.dp
    /** A row that opens something, and a settings row. */
    val row = 56.dp
    /** A secondary button, a field, a tick, a place in the bottom bar, the header's button row. */
    val control = 48.dp
    /** A place in the side rail, and the rail's monogram slot. */
    val railPlace = 56.dp
}

/** The four fixed places (SPEC R16 Navigation). */
enum class Place { THIS_MONTH, LEDGER, PLAN, REPORTS }

/**
 * The system bars' bands the app keeps clear (SPEC R16): the status bar at the top and the gesture
 * or 3-button bar at the bottom, read from the device on Android, none on Windows. [start] and
 * [end] are a navigation bar or a camera cutout at the side: none on a phone, which runs in
 * portrait (owner, 2026-12-02), but a tablet or an unfolded foldable in landscape has them.
 */
data class SystemBands(val top: Dp, val bottom: Dp, val start: Dp = 0.dp, val end: Dp = 0.dp)

val LocalSystemBands: ProvidableCompositionLocal<SystemBands> = staticCompositionLocalOf { SystemBands(0.dp, 0.dp) }

/**
 * [content] at 100 % text whatever the device's text size: the place names in the bottom bar and
 * side rail and the large headline figures keep their size (SPEC R16 Text size).
 */
@Composable
fun FixedTextSize(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, 1f), content = content)
}
