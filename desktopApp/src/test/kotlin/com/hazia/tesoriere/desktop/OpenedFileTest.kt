package com.hazia.tesoriere.desktop

import com.hazia.tesoriere.ui.state.MAX_OPENED_BYTES
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenedFileTest {
    // SPEC:R19 SPEC:R134 (PR D review, H1)
    @Test
    fun `a file over 50 MB is marked too large and left unread, a smaller one read whole`() {
        val dir = Files.createTempDirectory("tesoriere-open").toFile().apply { deleteOnExit() }
        val big = File(dir, "huge.json").apply { RandomAccessFile(this, "rw").use { it.setLength(MAX_OPENED_BYTES + 1) }; deleteOnExit() }
        val opened = openedFile(big)!!
        assertTrue(opened.tooLarge)
        assertEquals(0, opened.bytes.size, "not read")
        assertEquals("huge.json", opened.name)
        val small = File(dir, "small.json").apply { writeText("{}"); deleteOnExit() }
        val read = openedFile(small)!!
        assertFalse(read.tooLarge)
        assertContentEquals("{}".encodeToByteArray(), read.bytes)
    }
}
