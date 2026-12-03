package com.vidgrab.app.util

import java.util.Locale

object Fmt {
    fun bytes(b: Long): String {
        if (b <= 0) return ""
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var v = b.toDouble()
        var i = 0
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024; i++
        }
        return if (i >= 3 || (i == 2 && v < 10)) String.format(Locale.US, "%.1f %s", v, units[i])
        else String.format(Locale.US, "%.0f %s", v, units[i])
    }

    fun duration(seconds: Double): String {
        val s = seconds.toLong()
        if (s <= 0) return ""
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%d:%02d", m, sec)
    }

    /** Rough duration for an estimate: "~8 s", "~40 s", "~3 min", "~1 h 10 min". */
    fun about(seconds: Long): String = when {
        seconds < 10 -> "~${seconds.coerceAtLeast(1)} s"
        seconds < 60 -> "~${(seconds + 4) / 5 * 5} s"
        seconds < 3600 -> "~${(seconds + 30) / 60} min"
        else -> "~${seconds / 3600} h ${(seconds % 3600 + 30) / 60} min"
    }
}
