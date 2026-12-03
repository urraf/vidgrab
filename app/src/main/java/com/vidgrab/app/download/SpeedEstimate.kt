package com.vidgrab.app.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.edit
import com.vidgrab.app.engine.MediaInfo

/**
 * Guesses how long a download will take, from the speed this phone actually got on
 * earlier downloads (kept separately for Wi-Fi and mobile data). Before there is any
 * history it falls back to Android's own estimate of the network, capped to what YouTube
 * realistically serves.
 */
object SpeedEstimate {
    private const val FALLBACK_CAP = 8L * 1024 * 1024 // bytes/s; ~what 16 connections reach on fast Wi-Fi

    private lateinit var app: Context
    private val sp get() = app.getSharedPreferences("speed", Context.MODE_PRIVATE)

    fun init(context: Context) {
        app = context.applicationContext
    }

    private fun capabilities(): NetworkCapabilities? = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)
    }.getOrNull()

    private fun networkKey(caps: NetworkCapabilities?): String = when {
        caps == null -> "other"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "wifi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
        else -> "other"
    }

    /** Expected download speed in bytes/s, or 0 when there is nothing to go on. */
    fun bytesPerSecond(): Long {
        if (!::app.isInitialized) return 0
        val caps = capabilities()
        val learned = sp.getLong(networkKey(caps), 0)
        if (learned > 0) return learned
        val linkKbps = caps?.linkDownstreamBandwidthKbps ?: 0
        if (linkKbps <= 0) return 0
        // The OS figure is the link rate, not what a video server delivers: halve it.
        return minOf(linkKbps * 1000L / 8 / 2, FALLBACK_CAP)
    }

    /** Remember the speed a finished stretch of downloading actually achieved. */
    fun record(bytes: Long, millis: Long) {
        if (!::app.isInitialized || bytes < 2L * 1024 * 1024 || millis < 3000) return
        val bps = bytes * 1000 / millis
        val key = networkKey(capabilities())
        val old = sp.getLong(key, 0)
        // Weighted toward recent downloads, so a change of network or time of day shows up quickly.
        val new = if (old <= 0) bps else (old * 0.6 + bps * 0.4).toLong()
        sp.edit { putLong(key, new) }
        android.util.Log.i("VidGrab", "speed sample ${bytes / 1024 / 1024} MB in $millis ms on $key -> learned ${new / 1024} KB/s")
    }

    /** Seconds every video download spends outside the transfer itself (learned). */
    private val overheadSeconds: Double
        get() = sp.getFloat("overhead", 6f).toDouble()

    fun recordOverhead(millis: Long) {
        if (!::app.isInitialized || millis <= 0 || millis > 120_000) return
        val old = sp.getFloat("overhead", -1f)
        val sec = millis / 1000f
        val new = if (old < 0) sec else old * 0.6f + sec * 0.4f
        sp.edit { putFloat("overhead", new) }
        android.util.Log.i("VidGrab", "overhead sample ${sec}s -> learned ${new}s")
    }

    /**
     * Estimated seconds for [option] of [info], including start-up and the merge/convert step.
     * Null when there's no size or no speed to base it on.
     */
    fun secondsFor(info: MediaInfo, option: DownloadOption, sizeBytes: Long): Long? {
        val bps = bytesPerSecond()
        if (bps <= 0) return null
        val (bytes, extra) = when (option) {
            is DownloadOption.Video -> sizeBytes to overheadSeconds
            is DownloadOption.Audio -> {
                val download = info.bestAudio?.estimatedSize(info.duration) ?: 0
                // One stream and no merge, but MP3 encoding on a phone runs at roughly 40x real time.
                val base = overheadSeconds * 0.6
                download to if (option.format == "mp3") base + info.duration / 40 else base
            }
        }
        if (bytes <= 0) return null
        return (bytes.toDouble() / bps + extra).toLong().coerceAtLeast(1)
    }
}
