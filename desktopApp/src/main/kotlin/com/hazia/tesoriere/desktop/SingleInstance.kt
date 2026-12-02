package com.hazia.tesoriere.desktop

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

/**
 * One app at a time on a PC (phase 2 plan, provisional choices; phase 1's open Low on two
 * instances writing one store): a lock file beside the store, held while the app runs. The system
 * lets it go when the process ends, however it ends.
 */
object SingleInstance {
    private val held = HashMap<String, Pair<FileChannel, FileLock>>()

    /** Takes the lock of [dir]; false while another app, or an earlier acquire here, holds it. */
    @Synchronized
    fun acquire(dir: File): Boolean {
        dir.mkdirs()
        val key = dir.canonicalPath
        if (key in held) return false
        val channel = RandomAccessFile(File(dir, "tesoriere.lock"), "rw").channel
        val lock = try {
            channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
        if (lock == null) {
            channel.close()
            return false
        }
        held[key] = channel to lock
        return true
    }

    /** Lets the lock of [dir] go. */
    @Synchronized
    fun release(dir: File) {
        held.remove(dir.canonicalPath)?.let { (channel, lock) -> lock.release(); channel.close() }
    }
}
