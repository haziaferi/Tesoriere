package com.hazia.tesoriere.ui.state

import kotlinx.coroutines.CompletableDeferred

/**
 * A system picker driven by whichever Activity is in front, its result awaited by the platform,
 * which outlives the Activity (PR D review, M1). Each Activity [attach]es the launcher it registered
 * and gives its result to [picked]; the system may recreate the Activity while its picker is open,
 * and the result then reaches the new one, so an Activity going for a configuration change leaves
 * the wait open. All on the main thread.
 */
class PickerBridge<I, T> {
    private var launcher: ((I) -> Unit)? = null
    private var pending: CompletableDeferred<T?>? = null

    /** [launch] opens the picker from the Activity now in front. */
    fun attach(launch: (I) -> Unit) {
        launcher = launch
    }

    /**
     * The Activity whose launcher is [launch] goes: for good, a pick still open gives nothing; for a
     * configuration change, the new Activity takes the result.
     */
    fun detach(launch: (I) -> Unit, changingConfigurations: Boolean) {
        if (launcher === launch) launcher = null
        if (!changingConfigurations) picked(null)
    }

    /** The picker opened for [input], and what was picked; null when nothing was, or no Activity is there. */
    suspend fun pick(input: I): T? {
        val launch = launcher ?: return null
        val wait = CompletableDeferred<T?>()
        pending?.complete(null)
        pending = wait
        launch(input)
        return wait.await()
    }

    /** The picker's result, given to the Activity in front. */
    fun picked(result: T?) {
        pending?.complete(result)
        pending = null
    }
}
