package com.hazia.tesoriere.android

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import com.hazia.tesoriere.receipts.ReceiptFolder
import com.hazia.tesoriere.ui.state.FileKind
import com.hazia.tesoriere.ui.state.OpenedFile
import com.hazia.tesoriere.ui.state.Platform
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The phone, as the screens see it. The language is read each time it is asked for, so a change in
 * the system settings is followed on the next screen; the theme is set by the Activity, which the
 * system recreates when it changes.
 */
class AndroidPlatform(private val context: Context) : Platform {
    override val deviceLanguage: String
        get() = context.resources.configuration.locales[0]?.language ?: "en"

    override val deviceDark = MutableStateFlow(isNight(context.resources.configuration))

    /** Animations switched off in the system settings (SPEC R16 Motion). */
    override val reducedMotion: Boolean
        get() = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    // The system pickers need an Activity's result launchers: the receipt folder's document tree
    // comes with phase 2's Task 15, the file pickers with Tasks 14 and 17.
    override suspend fun pickFolder(): String? = null
    override fun receiptFolder(ref: String): ReceiptFolder? = null
    override suspend fun openFile(kind: FileKind): OpenedFile? = null

    companion object {
        fun isNight(c: Configuration) = (c.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
