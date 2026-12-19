package com.hazia.tesoriere.android

import android.app.Application
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.clearTesoriereDamageNotice
import com.hazia.tesoriere.data.clearTesoriereUnreadableNotices
import com.hazia.tesoriere.data.openTesoriereDatabase
import com.hazia.tesoriere.engine.SystemClock
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.StartNotice
import com.hazia.tesoriere.ui.state.startNotices
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Holds the store, the app's state and the way back above the Activity (phase 2 plan, provisional
 * choices), so a rotation or a theme change keeps what is open; a process the system kills loses
 * it, and nothing is recorded before Confirm (SPEC R31). The store is opened once, off the main
 * thread, through the guard (SPEC R144, R145).
 */
class TesoriereApplication : Application() {
    // the last resort: a failure no step caught ends that step, never the app; the model reports store failures itself
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> })
    private val _model = MutableStateFlow<AppModel?>(null)

    /** The app's model once the store has been opened (or found not to open). */
    val model: StateFlow<AppModel?> = _model.asStateFlow()
    val nav = Nav()
    val platform by lazy { AndroidPlatform(this) }

    private var opening = false

    /** Lets go of a notice the user answered (SPEC R144). */
    fun answered(n: StartNotice) {
        scope.launch(Dispatchers.IO) {
            when (n) {
                is StartNotice.MovedAside -> clearTesoriereDamageNotice(this@TesoriereApplication, n.notice.keptAs)
                is StartNotice.UnreadableNotices -> clearTesoriereUnreadableNotices(this@TesoriereApplication)
                else -> Unit
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        open {}
    }

    /** Opens the store, at start and on a notice's Try again, one opening at a time; [tried] runs once it opened or not. */
    fun open(tried: () -> Unit) {
        if (opening) return
        opening = true
        scope.launch {
            try { openStore() } finally { opening = false; tried() }
        }
    }

    private suspend fun openStore() {
        val opening = kotlinx.coroutines.withContext(Dispatchers.IO) { openTesoriereDatabase(this@TesoriereApplication) }
        val ids = { UUID.randomUUID().toString() }
        val repo = (opening as? StoreOpening.Opened)?.let { ProfileRepository(it.store, SystemClock, ids) }
        _model.value = AppModel(repo, SystemClock, ids, platform, scope, startNotices(opening))
    }
}
