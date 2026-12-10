package com.hazia.tesoriere.ui.state

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The Android host's document picker, as its Activities and the platform see it (PR D review, M1). */
class PickerBridgeTest {
    // SPEC:R19 (PR D review, M1)
    @Test
    fun `a file picked while the Activity was recreated reaches the one waiting for it`() = runBlocking {
        val bridge = PickerBridge<String, String>()
        val launched = mutableListOf<String>()
        val first: (String) -> Unit = { launched += "first:$it" }
        bridge.attach(first)
        val waiting = async { bridge.pick("*/*") }
        yield()
        assertEquals(listOf("first:*/*"), launched)
        // the system recreates the Activity while its picker is open: the old one goes, a new one comes
        bridge.detach(first, finishing = false)
        val second: (String) -> Unit = { launched += "second:$it" }
        bridge.attach(second)
        // the result is given to the new Activity's launcher
        bridge.picked("content://backup.json")
        assertEquals("content://backup.json", waiting.await())
    }

    // SPEC:R19 (PR D review, M1)
    @Test
    fun `an Activity that goes for good gives nothing, and with none there is no picker`() = runBlocking {
        val bridge = PickerBridge<String, String>()
        val launcher: (String) -> Unit = {}
        bridge.attach(launcher)
        val waiting = async { bridge.pick("*/*") }
        yield()
        bridge.detach(launcher, finishing = true)
        assertNull(waiting.await())
        assertNull(bridge.pick("*/*"), "no Activity, no picker")
        // an old Activity going after the new one came leaves the new one's launcher in place
        val a: (String) -> Unit = {}
        val launchedB = mutableListOf<String>()
        val b: (String) -> Unit = { launchedB += it }
        bridge.attach(a)
        bridge.attach(b)
        bridge.detach(a, finishing = true)
        val again = async { bridge.pick("x") }
        yield()
        assertEquals(listOf("x"), launchedB)
        bridge.picked("y")
        assertEquals("y", again.await())
    }

    // SPEC:R19 (PR D re-review, Low: the system reclaims the Activity behind the picker)
    @Test
    fun `an Activity the system reclaims behind the picker leaves the wait for the next one`() = runBlocking {
        val bridge = PickerBridge<String, String>()
        val first: (String) -> Unit = {}
        bridge.attach(first)
        val waiting = async { bridge.pick("*/*") }
        yield()
        bridge.detach(first, finishing = false)
        bridge.attach {}
        bridge.picked("content://backup.json")
        assertEquals("content://backup.json", waiting.await())
    }

    // SPEC:R19 (code review, M1: no app on the device opens documents)
    @Test
    fun `a launcher that throws gives null and frees the wait`() = runBlocking {
        val bridge = PickerBridge<String, String>()
        var fail = true
        val launched = mutableListOf<String>()
        bridge.attach { if (fail) throw IllegalStateException("no app takes the picker") else launched += it }
        assertNull(bridge.pick("*/*"))
        fail = false
        val again = async { bridge.pick("x") }
        yield()
        assertEquals(listOf("x"), launched)
        bridge.picked("y")
        assertEquals("y", again.await())
    }

    // SPEC:R19 (PR D re-review, Low: an old Activity must not end the new one's pick)
    @Test
    fun `an old Activity finishing after a new one started a pick leaves that pick open`() = runBlocking {
        val bridge = PickerBridge<String, String>()
        val old: (String) -> Unit = {}
        val new: (String) -> Unit = {}
        bridge.attach(old)
        bridge.attach(new)
        val waiting = async { bridge.pick("*/*") }
        yield()
        bridge.detach(old, finishing = true)
        bridge.picked("content://backup.json")
        assertEquals("content://backup.json", waiting.await())
    }
}
