package com.vidgrab.app.engine

import android.content.Context
import android.util.Log
import com.vidgrab.app.data.CookieStore
import com.vidgrab.app.util.Platform
import com.vidgrab.app.util.Urls
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/** Reads title, thumbnail and every available format for a link (no download). */
object Extractor {
    /**
     * yt-dlp's default YouTube clients include one whose links must be unlocked by running
     * YouTube's player JavaScript (QuickJS on the phone: ~4-5 s per lookup). The visionos
     * client needs no JavaScript and returns the same qualities up to 4K/8K; skipping the HLS
     * manifest saves another request. Measured on-device: ~12 s -> ~4 s.
     * Anything it can't handle (live streams, age-gated videos, a YouTube change) falls back
     * to yt-dlp's defaults.
     */
    const val FAST_YOUTUBE_ARGS = "youtube:player_client=visionos;skip=hls"

    private val counter = AtomicInteger()
    @Volatile private var currentId: String? = null

    suspend fun fetch(context: Context, url: String): MediaInfo {
        Engine.awaitReady()
        currentId?.let { YoutubeDL.destroyProcessById(it) }
        val fast = Urls.platformOf(url) == Platform.YouTube
        if (fast) {
            try {
                val info = run(context, url, FAST_YOUTUBE_ARGS)
                if (info.isPlaylist || info.formats.any { it.hasVideo }) return info
                Log.w("VidGrab", "fast lookup returned no video formats, retrying with defaults")
            } catch (e: CancellationException) {
                throw e
            } catch (e: YoutubeDL.CanceledException) {
                throw CancellationException("lookup replaced")
            } catch (e: Throwable) {
                Log.w("VidGrab", "fast lookup failed, retrying with defaults: ${e.message?.take(300)}")
            }
        }
        return run(context, url, null)
    }

    private suspend fun run(context: Context, url: String, extractorArgs: String?): MediaInfo {
        val id = "fetch-${counter.incrementAndGet()}"
        currentId = id
        val request = YoutubeDLRequest(url).apply {
            addOption("-J")                 // one JSON document, playlists included
            addOption("--flat-playlist")    // list playlist items fast, without resolving each
            addOption("--no-playlist")      // watch?v=..&list=.. -> just the video
            addOption("--no-warnings")
            addOption("--socket-timeout", "20")
            addOption("--cache-dir", Engine.cacheDir(context).absolutePath)
            if (extractorArgs != null) addOption("--extractor-args", extractorArgs)
            CookieStore.forUrl(context, url)?.let { addOption("--cookies", it.absolutePath) }
        }
        try {
            val started = System.currentTimeMillis()
            val response = runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, id, null) }
            Log.i("VidGrab", "lookup took ${System.currentTimeMillis() - started} ms (${if (extractorArgs != null) "fast" else "default"}): $url")
            return withContext(Dispatchers.Default) {
                MediaParser.parse(JSONObject(response.out), url).copy(rawJson = response.out)
            }
        } finally {
            YoutubeDL.destroyProcessById(id)
            if (currentId == id) currentId = null
        }
    }
}
