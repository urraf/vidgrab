package com.vidgrab.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    /**
     * Connections per file. Above 1, each file is split into that many parts that
     * download at the same time (aria2c); streaming formats fetch that many fragments at once.
     *
     * YouTube slows every connection to ~0.75 MB/s after a short burst, so total speed grows
     * with the connection count. Measured on a 245 MB file: 1 (chunked) 40 s, 4 80 s,
     * 8 41 s, 16 25 s. 16 is aria2c's maximum.
     */
    var connections: Int
        get() = sp.getInt("connections", 16)
        set(v) = sp.edit { putInt("connections", v) }

    /** Number of downloads running at the same time. */
    var maxParallel: Int
        get() = sp.getInt("max_parallel", 2)
        set(v) = sp.edit { putInt("max_parallel", v) }

    /** Prefer H.264/AAC in MP4 so every phone & gallery app can play the file. */
    var preferH264: Boolean
        get() = sp.getBoolean("prefer_h264", true)
        set(v) = sp.edit { putBoolean("prefer_h264", v) }

    var embedMetadata: Boolean
        get() = sp.getBoolean("embed_metadata", true)
        set(v) = sp.edit { putBoolean("embed_metadata", v) }

    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit { putBoolean("auto_update", v) }

    var nightly: Boolean
        get() = sp.getBoolean("nightly", false)
        set(v) = sp.edit { putBoolean("nightly", v) }

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit { putLong("last_update_check", v) }
}
