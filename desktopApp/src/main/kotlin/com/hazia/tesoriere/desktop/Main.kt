package com.hazia.tesoriere.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hazia.tesoriere.data.Integrity
import com.hazia.tesoriere.data.TesoriereDatabase
import com.hazia.tesoriere.ui.state.StartHost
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
import com.hazia.tesoriere.ui.closeApp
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
import kotlinx.coroutines.withContext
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
 * Closing the window: once every save started has ended, [leave] closes it, or asks first when
 * something typed would be lost, as a payment whose save has just failed. A save that never ends
 * closes it after [wait], so a hung store cannot keep the process. It waits on [scope] without
 * blocking the window's thread, which the save may need to finish.
 */
fun closeAfterWrites(model: AppModel, scope: CoroutineScope, leave: (() -> Unit) -> Unit, exit: () -> Unit, wait: Duration = 10.seconds) {
    scope.launch {
        if (withTimeoutOrNull(wait) { model.awaitWrites() } == null) exit() else leave(exit)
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

/** Lets go of a notice the user answered (SPEC R144): the copy it names stays beside [db]. */
fun answered(db: File, n: StartNotice) {
    when (n) {
        is StartNotice.MovedAside -> Integrity.clearNotice(db, n.notice.keptAs)
        is StartNotice.UnreadableNotices -> Integrity.clearUnreadableMarkers(db)
        else -> Unit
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
    val db = File(dir, "tesoriere.db")
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val platform = DesktopPlatform()
    fun modelOn(opening: StoreOpening<TesoriereDatabase>?) = AppModel(
        (opening as? StoreOpening.Opened)?.let { ProfileRepository(it.store, SystemClock, ids) }, SystemClock, ids, platform, scope,
        opening?.let(::startNotices) ?: listOf(StartNotice.AlreadyOpen),
    )
    var model by mutableStateOf(modelOn(if (alone) runBlocking { openTesoriereDatabase(db) } else null))
    // the folder chooser speaks the app's language (SPEC R16 Chatelaine receipts setup)
    platform.language = { model.state.value.lang }
    val nav = Nav()
    val fontScale = TextScale.read()
    // a notice's Try again opens the store again, and the app goes on with what that gave
    val retry = { tried: () -> Unit ->
        scope.launch { try { model = modelOn(withContext(Dispatchers.IO) { openTesoriereDatabase(db) }) } finally { tried() } }
        Unit
    }
    application {
        val host = remember { StartHost(retry, ::exitApplication) { answered(db, it) } }
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp))
        Window(onCloseRequest = { closeAfterWrites(model, scope, { closeApp(model, nav, it) }, ::exitApplication) }, state = state, title = En.appName) {
            window.minimumSize = Dimension(1024, 700)
            LaunchedEffect(window) { window.iconImages = windowIcons() }
            platform.owner = window
            // back to the window: the store and the day are read again, so an app left open across
            // the 1st shows the new month (SPEC R70), as Android does on resume, and the receipt
            // folder is scanned once they are shown (SPEC R29 On open)
            DisposableEffect(window, model) {
                // a burst of focus events (a dialog closing, a click through) reads once
                val again = Debounced(scope, FOCUS_QUIET, model::reload)
                val focus = object : WindowAdapter() {
                    override fun windowGainedFocus(e: WindowEvent?) = again.run()
                }
                window.addWindowFocusListener(focus)
                onDispose { window.removeWindowFocusListener(focus) }
            }
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                TesoriereApp(model, nav, host)
            }
        }
    }
}
