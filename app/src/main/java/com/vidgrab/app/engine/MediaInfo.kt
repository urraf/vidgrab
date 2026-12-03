package com.vidgrab.app.engine

import org.json.JSONArray
import org.json.JSONObject

data class MediaFormat(
    val id: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val fps: Double,
    val vcodec: String?,
    val acodec: String?,
    val tbr: Double,
    val abr: Double,
    val fileSize: Long,
    val note: String?,
) {
    val isStoryboard get() = ext == "mhtml" || note?.contains("storyboard", true) == true
    val hasVideo get() = vcodec != "none" && height > 0 && !isStoryboard
    val hasAudio get() = acodec != null && acodec != "none"
    val isAudioOnly get() = vcodec == "none" && hasAudio

    /**
     * Resolution class as people know it, snapped to the standard ladder from the long side:
     * a vertical 1080x1920 reel is "1080p", a cinema-wide 2752x1152 film is "1440p".
     */
    val quality: Int
        get() {
            if (width <= 0 || height <= 0) return height
            val long = maxOf(width, height)
            val short = minOf(width, height)
            val byLong = when {
                long >= 7680 -> 4320
                long >= 3840 -> 2160
                long >= 2560 -> 1440
                long >= 1920 -> 1080
                long >= 1280 -> 720
                long >= 854 -> 480
                long >= 640 -> 360
                long >= 426 -> 240
                else -> 144
            }
            val byShort = listOf(4320, 2160, 1440, 1080, 720, 480, 360, 240).firstOrNull { short >= it } ?: 144
            return maxOf(byLong, byShort) // square 1080x1080 -> 1080p, not 480p
        }

    fun estimatedSize(durationSec: Double): Long = when {
        fileSize > 0 -> fileSize
        tbr > 0 && durationSec > 0 -> (tbr * 125 * durationSec).toLong()
        else -> 0L
    }
}

data class PlaylistEntry(
    val index: Int,
    val id: String,
    val title: String,
    val url: String?,
    val duration: Double,
    val thumbnail: String?,
    val uploader: String?,
)

data class MediaInfo(
    val sourceUrl: String,
    val id: String,
    val title: String,
    val uploader: String?,
    val thumbnail: String?,
    val duration: Double,
    val extractor: String,
    val formats: List<MediaFormat>,
    val isPlaylist: Boolean,
    val entries: List<PlaylistEntry>,
    /** True when every playlist entry has its own link, so each can be its own download. */
    val entriesAreLinks: Boolean,
    /** yt-dlp's full JSON for this link, reused so downloads skip a second lookup. */
    val rawJson: String? = null,
) {
    val bestAudio: MediaFormat?
        get() = formats.filter { it.isAudioOnly }.let { a -> a.filter { it.fileSize > 0 }.ifEmpty { a } }
            .maxByOrNull { if (it.abr > 0) it.abr else it.tbr }

    val hasVideo get() = formats.any { it.hasVideo } || formats.isEmpty()
}

object MediaParser {
    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.num(key: String): Double =
        if (!has(key) || isNull(key)) 0.0 else optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }

    private fun thumbOf(o: JSONObject): String? =
        o.str("thumbnail") ?: o.optJSONArray("thumbnails")?.let { arr ->
            (arr.length() - 1 downTo 0).firstNotNullOfOrNull { arr.optJSONObject(it)?.str("url") }
        }

    private fun formats(arr: JSONArray?): List<MediaFormat> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val f = arr.optJSONObject(i) ?: return@mapNotNull null
            MediaFormat(
                id = f.str("format_id") ?: return@mapNotNull null,
                ext = f.str("ext") ?: "",
                width = f.num("width").toInt(),
                height = f.num("height").toInt(),
                fps = f.num("fps"),
                vcodec = f.str("vcodec"),
                acodec = f.str("acodec"),
                tbr = f.num("tbr"),
                abr = f.num("abr"),
                fileSize = f.num("filesize").toLong().takeIf { it > 0 } ?: f.num("filesize_approx").toLong(),
                note = f.str("format_note"),
            )
        }
    }

    fun parse(json: JSONObject, sourceUrl: String): MediaInfo {
        val type = json.str("_type") ?: "video"
        val isPlaylist = type == "playlist" || type == "multi_video"
        val entries = mutableListOf<PlaylistEntry>()
        var allLinks = true
        if (isPlaylist) {
            val arr = json.optJSONArray("entries") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val title = e.str("title") ?: e.str("id") ?: "Item ${i + 1}"
                if (title == "[Private video]" || title == "[Deleted video]") continue
                val eType = e.str("_type")
                val link = (e.str("url") ?: e.str("webpage_url"))?.takeIf { it.startsWith("http") }
                val isLink = (eType == "url" || eType == "url_transparent") && link != null
                if (!isLink) allLinks = false
                entries += PlaylistEntry(
                    index = i + 1,
                    id = e.str("id") ?: "$i",
                    title = title,
                    url = if (isLink) link else e.str("webpage_url"),
                    duration = e.num("duration"),
                    thumbnail = thumbOf(e),
                    uploader = e.str("uploader") ?: e.str("channel"),
                )
            }
        }
        val id = json.str("id") ?: ""
        val extractor = json.str("extractor_key") ?: json.str("extractor") ?: ""
        // yt-dlp suggests maxresdefault.jpg, which doesn't exist for older YouTube
        // videos; hqdefault.jpg always does.
        val thumbnail = if (!isPlaylist && extractor.equals("Youtube", true) && id.isNotEmpty())
            "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        else thumbOf(json) ?: entries.firstNotNullOfOrNull { it.thumbnail }
        return MediaInfo(
            sourceUrl = sourceUrl,
            id = id,
            title = json.str("title") ?: json.str("fulltitle") ?: "Untitled",
            uploader = json.str("uploader") ?: json.str("channel") ?: json.str("uploader_id"),
            thumbnail = thumbnail,
            duration = json.num("duration"),
            extractor = extractor,
            formats = formats(json.optJSONArray("formats")),
            isPlaylist = isPlaylist,
            entries = entries,
            entriesAreLinks = isPlaylist && entries.isNotEmpty() && allLinks,
        )
    }
}
