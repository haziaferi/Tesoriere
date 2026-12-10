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
     * The Activity whose launcher is [launch] goes. Only when it is the one in front and [finishing]
     * does a pick still open give nothing; recreated for a configuration change or reclaimed by the
     * system behind the picker, the next Activity takes the result, and an older Activity going
     * never ends the pick of the one now in front (PR D re-review).
     */
    fun detach(launch: (I) -> Unit, finishing: Boolean) {
        if (launcher !== launch) return
        launcher = null
        if (finishing) picked(null)
    }

    /**
     * The picker opened for [input], and what was picked; null when nothing was, no Activity is
     * there, or the picker would not open, as on a device with no app to take it.
     */
    suspend fun pick(input: I): T? {
        val launch = launcher ?: return null
        val wait = CompletableDeferred<T?>()
        pending?.complete(null)
        pending = wait
        try {
            launch(input)
        } catch (_: RuntimeException) {
            picked(null)
        }
        return wait.await()
    }

    /** The picker's result, given to the Activity in front. */
    fun picked(result: T?) {
        pending?.complete(result)
        pending = null
    }
}
