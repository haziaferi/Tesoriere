package com.hazia.tesoriere.android

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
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

/**
 * The Android host (SPEC R16): drawn edge to edge, with the status and navigation bars' bands
 * read from the insets and kept clear by the frames; the system's back gesture goes to the app's
 * way back, and on a place it leaves the app (SPEC R16: no Back button).
 */
class MainActivity : ComponentActivity() {
    /** The document the system's picker gives back, awaited by [AndroidPlatform.openFile]. */
    private var picked: CompletableDeferred<Uri?>? = null
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picked?.complete(uri)
        picked = null
    }
    private val opener: suspend (Array<String>) -> Uri? = { types ->
        val wait = CompletableDeferred<Uri?>()
        picked?.complete(null)
        picked = wait
        openDocument.launch(types)
        wait.await()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as TesoriereApplication
        app.platform.deviceDark.value = AndroidPlatform.isNight(resources.configuration)
        app.platform.openDocument = opener
        onBackPressedDispatcher.addCallback(this) {
            if (!app.nav.back()) finish()
        }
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
                model?.let { TesoriereApp(it, app.nav) }
            }
        }
    }

    override fun onDestroy() {
        val platform = (application as TesoriereApplication).platform
        if (platform.openDocument === opener) platform.openDocument = null
        // a picker left open when the Activity goes gives nothing
        picked?.complete(null)
        picked = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // back to the front: what changed while away, and the day, are read again
        (application as TesoriereApplication).model.value?.reload()
    }
}
