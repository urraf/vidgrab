package com.vidgrab.app.download

import android.os.Process
import java.io.File

/**
 * Stops every helper process (python/yt-dlp, aria2c, ffmpeg) working inside a download folder.
 *
 * The library only kills the python process, which can leave aria2c running on its own.
 * SIGTERM first so aria2c writes its .aria2 resume file, then SIGKILL whatever is left.
 */
object Procs {
    private fun pidsUsing(path: String): List<Int> {
        val me = Process.myPid()
        return File("/proc").listFiles().orEmpty().mapNotNull { it.name.toIntOrNull() }.filter { pid ->
            pid != me && runCatching {
                String(File("/proc/$pid/cmdline").readBytes()).replace('\u0000', ' ').contains(path)
            }.getOrDefault(false)
        }
    }

    fun stopAll(dir: File, graceMs: Long = 2500) {
        val path = dir.absolutePath
        val pids = pidsUsing(path)
        if (pids.isEmpty()) return
        pids.forEach { runCatching { Process.sendSignal(it, 15) } }
        val deadline = System.currentTimeMillis() + graceMs
        while (System.currentTimeMillis() < deadline && pids.any { File("/proc/$it").exists() }) Thread.sleep(50)
        // Only the ones found above: a quick resume may already have started new processes here.
        pids.filter { File("/proc/$it").exists() }.forEach { runCatching { Process.sendSignal(it, 9) } }
    }
}
