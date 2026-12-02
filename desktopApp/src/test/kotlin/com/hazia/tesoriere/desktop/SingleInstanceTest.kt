package com.hazia.tesoriere.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SingleInstanceTest {
    // phase 2 plan, provisional choices: one instance at a time
    @Test
    fun `a second acquire on the same folder returns false while the first holds it`() {
        val dir = Files.createTempDirectory("tesoriere-lock").toFile().apply { deleteOnExit() }
        assertTrue(SingleInstance.acquire(dir))
        try {
            assertFalse(SingleInstance.acquire(dir))
        } finally {
            SingleInstance.release(dir)
        }
        assertTrue(SingleInstance.acquire(dir), "free again once released")
        SingleInstance.release(dir)
    }
}
