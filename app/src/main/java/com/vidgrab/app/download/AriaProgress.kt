package com.vidgrab.app.download

import android.system.Os
import java.io.DataInputStream
import java.io.File

/**
 * Reads aria2c's progress from disk: bytes actually written to the (sparse) .part file,
 * and the total length from its .aria2 control file.
 */
object AriaProgress {
    /** (downloaded, total) for the file aria2c is working on in [dir], or null. */
    fun read(dir: File): Pair<Long, Long>? {
        val part = dir.listFiles()
            ?.filter { it.name.endsWith(".part") && File(it.path + ".aria2").exists() }
            ?.maxByOrNull { it.lastModified() } ?: return null
        val total = totalFromControl(File(part.path + ".aria2"))
        val written = runCatching { Os.stat(part.path).st_blocks * 512 }.getOrDefault(0L)
        return (if (total > 0) minOf(written, total) else written) to total
    }

    /**
     * Control file (format version 1, big-endian): version u16, extension u32,
     * infohash length u32 (+ infohash), piece length u32, total length u64, ...
     */
    private fun totalFromControl(f: File): Long = runCatching {
        DataInputStream(f.inputStream().buffered()).use { s ->
            val version = s.readUnsignedShort()
            if (version != 1) return@use 0L
            s.readInt() // extension
            val hashLen = s.readInt()
            if (hashLen < 0 || hashLen > 1024) return@use 0L
            s.skipBytes(hashLen)
            s.readInt() // piece length
            s.readLong()
        }
    }.getOrDefault(0L)
}
