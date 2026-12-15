package com.hazia.tesoriere.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.SystemBands
import com.hazia.tesoriere.ui.state.StartHost

/**
 * The Android host (SPEC R16): drawn edge to edge, with the status and navigation bars' bands
 * read from the insets and kept clear by the frames; the system's back gesture goes to the app's
 * way back, and on a place it leaves the app (SPEC R16: no Back button).
 */
class MainActivity : ComponentActivity() {
    private val platform get() = (application as TesoriereApplication).platform

    /**
     * The system's document picker; its result goes to the platform's wait, which outlives this
     * Activity, so a pick finished after the Activity was recreated still arrives.
     */
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> platform.documents.picked(uri) }
    private val launch: (Array<String>) -> Unit = { types -> openDocument.launch(types) }

    /** The system's folder picker for the receipt folder (SPEC R28); its result goes to the platform's wait, as the document picker's does. */
    private val openTree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> platform.trees.picked(uri) }
    private val launchTree: (android.net.Uri?) -> Unit = { start -> openTree.launch(start) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as TesoriereApplication
        app.platform.deviceDark.value = AndroidPlatform.isNight(resources.configuration)
        app.platform.documents.attach(launch)
        app.platform.trees.attach(launchTree)
        onBackPressedDispatcher.addCallback(this) {
            if (!app.nav.systemBack()) finish()
        }
        // Close leaves the process up: opened again by hand, a store that was not opened is tried once more
        if (savedInstanceState == null && app.model.value?.state?.value?.storeOpen == false) app.open {}
        val host = StartHost(retry = app::open, close = ::finish, answered = app::answered)
        setContent {
            val model by app.model.collectAsState()
            val density = LocalDensity.current
            // the system bars and a camera cutout, on every side: a phone runs in portrait, but a large
            // screen in landscape has its navigation bar or cutout at the side (SPEC R16)
            val clear = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            val dir = LocalLayoutDirection.current
            val bands = with(density) {
                SystemBands(
                    clear.getTop(density).toDp(), clear.getBottom(density).toDp(),
                    clear.getLeft(density, dir).let { if (dir == LayoutDirection.Ltr) it else clear.getRight(density, dir) }.toDp(),
                    clear.getRight(density, dir).let { if (dir == LayoutDirection.Ltr) it else clear.getLeft(density, dir) }.toDp(),
                )
            }
            CompositionLocalProvider(LocalSystemBands provides bands) {
                model?.let { TesoriereApp(it, app.nav, host) }
            }
        }
    }

    override fun onDestroy() {
        // finishing, a picker left open gives nothing; recreated or reclaimed, the next Activity takes its result
        platform.documents.detach(launch, finishing = isFinishing)
        platform.trees.detach(launchTree, finishing = isFinishing)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // back to the front: what changed while away, and the day, are read again, and the
        // receipt folder scanned once they are shown (SPEC R29 On open)
        (application as TesoriereApplication).model.value?.reload()
    }
}
