package com.vidgrab.app.download

import android.content.Context
import com.vidgrab.app.data.CookieStore
import com.vidgrab.app.data.Prefs
import com.vidgrab.app.engine.Engine
import com.vidgrab.app.engine.Extractor
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/** Translates a [DownloadTask] into yt-dlp arguments. */
object RequestBuilder {
    /**
     * @param infoJson details already fetched on the Home screen. Loading them skips a
     *   second lookup of the page, so the download starts right away.
     * @param segmented split each file over several connections (aria2c).
     * @param fastYoutube look YouTube links up with [Extractor.FAST_YOUTUBE_ARGS].
     */
    fun build(
        context: Context, task: DownloadTask, outDir: File,
        infoJson: File?, segmented: Boolean, fastYoutube: Boolean,
    ): YoutubeDLRequest {
        val r = if (infoJson != null) YoutubeDLRequest(emptyList<String>()).addOption("--load-info-json", infoJson.absolutePath)
        else YoutubeDLRequest(task.url)

        if (task.playlistItems != null) {
            r.addOption("--yes-playlist")
            r.addOption("--playlist-items", task.playlistItems)
            r.addOption("-o", "%(title).100B [%(id)s] %(playlist_index)s.%(ext)s")
        } else {
            r.addOption("--no-playlist")
            r.addOption("-o", "%(title).150B [%(id)s].%(ext)s")
        }
        r.addOption("-P", outDir.absolutePath)
        r.addOption("--newline")
        r.addOption("--progress-template", ProgressTracker.TEMPLATE)
        r.addOption("--no-mtime")
        r.addOption("--no-warnings")
        r.addOption("--socket-timeout", "20")
        r.addOption("--retries", "10")
        r.addOption("--fragment-retries", "10")
        r.addOption("--cache-dir", Engine.cacheDir(context).absolutePath)
        if (infoJson == null && fastYoutube) r.addOption("--extractor-args", Extractor.FAST_YOUTUBE_ARGS)

        // ---- speed ----
        val n = Prefs.connections.coerceIn(1, 16)
        r.addOption("--concurrent-fragments", n)
        if (segmented) {
            // aria2c splits each file into n byte ranges fetched in parallel, and resumes
            // from its .aria2 control file after a pause. HLS/DASH stay on the native
            // downloader, which already fetches n fragments at once.
            r.addOption("--downloader", "libaria2c.so")
            r.addOption("--downloader", "dash,m3u8:native")
            r.addOption(
                "--external-downloader-args",
                "aria2c:-x$n -s$n -k1M --file-allocation=none --max-tries=10 --retry-wait=2 --auto-save-interval=5",
            )
        } else {
            // Chunked HTTP requests avoid YouTube's per-connection throttling.
            r.addOption("--http-chunk-size", "10M")
        }

        // ---- format ----
        when (val o = task.option) {
            is DownloadOption.Video -> {
                // The label is snapped to the standard ladder from the long side, so cap by
                // the long side too: 1440p class = up to 2560 wide (or tall, for vertical video).
                val longCap = mapOf(4320 to 7680, 2160 to 3840, 1440 to 2560, 1080 to 1920, 720 to 1280, 480 to 854, 360 to 640, 240 to 426, 144 to 256)[o.quality]
                if (longCap != null) {
                    val cap = longCap + longCap / 10 // allow slightly-wider-than-standard encodes
                    r.addOption("-f", "bv*[width<=?$cap][height<=?$cap]+ba/b[width<=?$cap][height<=?$cap]/bv*+ba/b")
                } else {
                    r.addOption("-f", "bv*+ba/b")
                }
                // res = short side in yt-dlp; caps the square/vertical case.
                val sort = mutableListOf(if (o.quality > 0) "res:${o.quality}" else "res", "fps")
                if (Prefs.preferH264) sort += listOf("vcodec:h264", "ext:mp4:m4a")
                r.addOption("-S", sort.joinToString(","))
                r.addOption("--merge-output-format", "mp4")
                if (Prefs.embedMetadata) r.addOption("--embed-metadata")
            }
            is DownloadOption.Audio -> {
                r.addOption("-f", if (o.format == "m4a") "ba[ext=m4a]/ba/b" else "ba/b")
                r.addOption("-x")
                r.addOption("--audio-format", o.format)
                r.addOption("--audio-quality", if (o.kbps > 0) "${o.kbps}K" else "0")
                if (Prefs.embedMetadata) {
                    r.addOption("--embed-metadata")
                    if (o.format == "mp3") {
                        r.addOption("--embed-thumbnail")
                        r.addOption("--convert-thumbnails", "jpg")
                    }
                }
            }
        }

        CookieStore.forUrl(context, task.url)?.let { r.addOption("--cookies", it.absolutePath) }
        return r
    }
}
