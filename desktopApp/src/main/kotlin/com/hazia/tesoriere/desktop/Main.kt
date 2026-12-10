package com.hazia.tesoriere.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.openTesoriereDatabase
import com.hazia.tesoriere.engine.SystemClock
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.StartNotice
import com.hazia.tesoriere.ui.state.startNotices
import com.hazia.tesoriere.ui.text.En
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.io.File
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Where the store lives: `%LOCALAPPDATA%\Tesoriere\tesoriere.db` (phase 2 plan, provisional choices).
 * A development run names another folder with `-Dtesoriere.dataDir=…`, so it never touches the
 * installed app's store.
 */
fun dataDir(): File = System.getProperty("tesoriere.dataDir")?.let(::File)
    ?: File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Tesoriere")

/**
 * Closing the window (PR C review, carried 2026-12-02): the window goes at once, and the process
 * ends once every save started is stored, so a payment saved just before the close is kept, or
 * after [wait] when a save never ends, so a hung store cannot keep the process (PR D review). It
 * waits on [scope] without blocking the window's thread, which the save may need to finish.
 */
fun closeAfterWrites(model: AppModel, scope: CoroutineScope, hide: () -> Unit, exit: () -> Unit, wait: Duration = 10.seconds) {
    hide()
    scope.launch {
        withTimeoutOrNull(wait) { model.awaitWrites() }
        exit()
    }
}

/** How long the window's focus stays still before the store and the receipt folder are read again. */
val FOCUS_QUIET: Duration = 300.milliseconds

/** [action] run on [scope] once calls to [run] have stopped for [quiet]: a burst of calls runs it once. */
class Debounced(private val scope: CoroutineScope, private val quiet: Duration, private val action: () -> Unit) {
    private var pending: Job? = null

    fun run() {
        pending?.cancel()
        pending = scope.launch {
            delay(quiet)
            action()
        }
    }
}

/**
 * The Windows host (SPEC R06, R16): one instance at a time, the store opened through the guard
 * (SPEC R144, R145) before the window, which opens at 1280 x 800 dp and no smaller than
 * 1024 x 700, with Windows' text size as the font scale, up to 200 %.
 */
fun main() {
    val dir = dataDir()
    val alone = SingleInstance.acquire(dir)
    val ids = { UUID.randomUUID().toString() }
    // a second instance opens no store: the first holds it
    val opening = if (alone) runBlocking { openTesoriereDatabase(File(dir, "tesoriere.db")) } else null
    val repo = (opening as? StoreOpening.Opened)?.let { ProfileRepository(it.store, SystemClock, ids) }
    val notices = opening?.let(::startNotices) ?: listOf(StartNotice.AlreadyOpen)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val platform = DesktopPlatform()
    val model = AppModel(repo, SystemClock, ids, platform, scope, notices)
    // the folder chooser speaks the app's language (SPEC R16 Chatelaine receipts setup)
    platform.language = { model.state.value.lang }
    val nav = Nav()
    val fontScale = TextScale.read()
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp))
        var open by remember { mutableStateOf(true) }
        Window(onCloseRequest = { closeAfterWrites(model, scope, { open = false }, ::exitApplication) }, state = state, title = En.appName, visible = open) {
            window.minimumSize = Dimension(1024, 700)
            platform.owner = window
            // back to the window: the store and the day are read again, so an app left open across
            // the 1st shows the new month (SPEC R70), as Android does on resume, and the receipt
            // folder is scanned once they are shown (SPEC R29 On open)
            DisposableEffect(window) {
                // a burst of focus events (a dialog closing, a click through) reads once (Task 15 review, M1)
                val again = Debounced(scope, FOCUS_QUIET, model::reload)
                val focus = object : WindowAdapter() {
                    override fun windowGainedFocus(e: WindowEvent?) = again.run()
                }
                window.addWindowFocusListener(focus)
                onDispose { window.removeWindowFocusListener(focus) }
            }
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                TesoriereApp(model, nav)
            }
        }
    }
}
