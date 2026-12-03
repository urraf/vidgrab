package com.vidgrab.app.download

import com.vidgrab.app.data.Prefs
import com.vidgrab.app.engine.MediaInfo

sealed interface DownloadOption {
    /** [quality] is the short-side resolution (1080, 2160, ...). 0 = best available. */
    data class Video(val quality: Int) : DownloadOption

    /** [format] = mp3 / m4a. [kbps] = 0 means best / original. */
    data class Audio(val format: String, val kbps: Int) : DownloadOption

    fun encode(): String = when (this) {
        is Video -> "v:$quality"
        is Audio -> "a:$format:$kbps"
    }

    val label: String
        get() = when (this) {
            is Video -> if (quality == 0) "Best video" else "${quality}p"
            is Audio -> format.uppercase() + if (kbps > 0) " $kbps kbps" else ""
        }

    companion object {
        fun decode(s: String): DownloadOption {
            val p = s.split(":")
            return if (p.firstOrNull() == "a") Audio(p.getOrElse(1) { "mp3" }, p.getOrNull(2)?.toIntOrNull() ?: 0)
            else Video(p.getOrNull(1)?.toIntOrNull() ?: 0)
        }
    }
}

/** A row in the quality picker. */
data class QualityChoice(
    val option: DownloadOption,
    val badge: String,
    val title: String,
    val subtitle: String,
    val sizeBytes: Long,
)

object QualityChoices {
    fun badgeFor(q: Int) = when {
        q >= 4320 -> "8K"
        q >= 2160 -> "4K"
        q >= 1440 -> "2K"
        q >= 1080 -> "FHD"
        q >= 720 -> "HD"
        q > 0 -> "SD"
        else -> "BEST"
    }

    private fun nameFor(q: Int) = when {
        q >= 4320 -> "8K Ultra HD"
        q >= 2160 -> "4K Ultra HD"
        q >= 1440 -> "2K Quad HD"
        q >= 1080 -> "Full HD"
        q >= 720 -> "HD"
        q >= 480 -> "Standard"
        q >= 360 -> "Medium"
        else -> "Data saver"
    }

    private fun codecName(c: String?): String? {
        val v = c?.lowercase() ?: return null
        return when {
            v.startsWith("avc") || v.startsWith("h264") -> "H.264"
            v.startsWith("vp09") || v.startsWith("vp9") -> "VP9"
            v.startsWith("av01") -> "AV1"
            v.startsWith("hev") || v.startsWith("hvc") || v.startsWith("h265") -> "HEVC"
            else -> null
        }
    }

    fun video(info: MediaInfo): List<QualityChoice> {
        val dur = info.duration
        val audio = info.bestAudio
        val groups = info.formats.filter { it.hasVideo }.groupBy { it.quality }
        if (groups.isEmpty()) {
            return listOf(QualityChoice(DownloadOption.Video(0), "BEST", "Best quality", "Original file from the site", 0))
        }
        return groups.toSortedMap(compareByDescending { it }).map { (q, list) ->
            // Mirror what yt-dlp's "-S vcodec:h264" picks: H.264, else the next codec
            // above it (HEVC/VP9) before AV1.
            val pool = if (Prefs.preferH264) {
                listOf("H.264", "HEVC", "VP9", "AV1").firstNotNullOfOrNull { c ->
                    list.filter { codecName(it.vcodec) == c }.ifEmpty { null }
                } ?: list
            } else list
            // Prefer direct files with a known size over HLS variants with inflated bitrates.
            val sized = pool.filter { it.fileSize > 0 }.ifEmpty { pool }
            val best = sized.maxWith(compareBy({ it.fps }, { it.tbr }, { it.estimatedSize(dur) }))
            val needsAudio = !best.hasAudio && audio != null
            val size = best.estimatedSize(dur) + if (needsAudio) audio!!.estimatedSize(dur) else 0
            val maxFps = list.maxOf { it.fps }
            val subtitle = listOfNotNull(
                nameFor(q),
                if (maxFps > 31) "${maxFps.toInt()}fps" else null,
                codecName(best.vcodec),
                "MP4",
            ).joinToString(" • ")
            QualityChoice(DownloadOption.Video(q), badgeFor(q), "${q}p", subtitle, size)
        }
    }

    fun audio(info: MediaInfo): List<QualityChoice> {
        val dur = info.duration
        val original = info.bestAudio
        fun mp3(kbps: Int, note: String) = QualityChoice(
            DownloadOption.Audio("mp3", kbps), "MP3", "MP3 • $kbps kbps", note,
            if (dur > 0) (kbps * 125 * dur).toLong() else 0,
        )
        return listOf(
            mp3(320, "Highest quality"),
            mp3(192, "Great quality, smaller file"),
            mp3(128, "Smallest file"),
            QualityChoice(
                DownloadOption.Audio("m4a", 0), "M4A", "M4A • original",
                "Fastest — no conversion" + (original?.abr?.takeIf { it > 0 }?.let { " • ~${it.toInt()} kbps" } ?: ""),
                original?.estimatedSize(dur) ?: 0,
            ),
        )
    }

    /** Fixed choices for playlists (each item's formats aren't known up-front). */
    val playlist: List<DownloadOption> = listOf(
        DownloadOption.Video(0),
        DownloadOption.Video(2160),
        DownloadOption.Video(1440),
        DownloadOption.Video(1080),
        DownloadOption.Video(720),
        DownloadOption.Video(480),
        DownloadOption.Video(360),
        DownloadOption.Audio("mp3", 320),
        DownloadOption.Audio("mp3", 128),
        DownloadOption.Audio("m4a", 0),
    )
}
