package com.hazia.tesoriere.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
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
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as TesoriereApplication
        app.platform.deviceDark.value = AndroidPlatform.isNight(resources.configuration)
        onBackPressedDispatcher.addCallback(this) {
            if (!app.nav.back()) finish()
        }
        setContent {
            val model by app.model.collectAsState()
            val density = LocalDensity.current
            val top = WindowInsets.statusBars.getTop(density)
            val bottom = WindowInsets.navigationBars.getBottom(density)
            val bands = with(density) { SystemBands(top.toDp(), bottom.toDp()) }
            CompositionLocalProvider(LocalSystemBands provides bands) {
                model?.let { TesoriereApp(it, app.nav) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // back to the front: what changed while away, and the day, are read again
        (application as TesoriereApplication).model.value?.reload()
    }
}
