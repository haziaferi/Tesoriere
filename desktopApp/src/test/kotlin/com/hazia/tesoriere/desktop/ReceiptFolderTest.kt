package com.hazia.tesoriere.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

/** The receipt folder on Windows and the window's focus (Task 15 review, L4 and M1). Every file here is made up. */
class ReceiptFolderTest {
    // SPEC:R30
    @Test
    fun `a folder that cannot be listed throws, so it reads as gone, not as empty`() {
        val run = File("build/receipt-folder-test/${UUID.randomUUID()}").absoluteFile
        val dir = File(run, "Chatelaine").apply { mkdirs() }
        try {
            File(dir, "chatelaine-receipt-rc-1.json").writeText("{}")
            assertEquals(listOf("chatelaine-receipt-rc-1.json"), ListedReceiptFolder(dir).names())
            assertFailsWith<IOException> { ListedReceiptFolder(dir) { null }.names() }
        } finally {
            run.deleteRecursively()
            run.parentFile.delete()
        }
    }

    // SPEC:R29
    @Test
    fun `a burst of focus events reads the store and the folder once`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val runs = AtomicInteger()
            val again = Debounced(scope, 100.milliseconds) { runs.incrementAndGet() }
            repeat(5) { again.run() }
            delay(400)
            assertEquals(1, runs.get())
        } finally {
            scope.cancel()
        }
    }
}
