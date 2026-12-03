package com.vidgrab.app.ui.home

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Something to show while the full lookup runs: the thumbnail straight away and the
 * title from YouTube's oEmbed endpoint (one small request, well under a second).
 */
object QuickPreview {
    data class Preview(val title: String?, val author: String?, val thumbnail: String?)

    private val idRx = Regex("^[\\w-]{11}$")

    fun youtubeId(url: String): String? {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val host = u.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
        val seg = u.pathSegments
        val id = when {
            host == "youtu.be" -> seg.firstOrNull()
            host == "youtube.com" || host == "youtube-nocookie.com" -> when (seg.firstOrNull()) {
                "watch" -> u.getQueryParameter("v")
                "shorts", "embed", "live", "v" -> seg.getOrNull(1)
                else -> null
            }
            else -> null
        }
        return id?.takeIf { idRx.matches(it) }
    }

    fun instant(url: String): Preview? =
        youtubeId(url)?.let { Preview(null, null, "https://i.ytimg.com/vi/$it/hqdefault.jpg") }

    suspend fun load(url: String): Preview? {
        val id = youtubeId(url) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val q = Uri.encode("https://www.youtube.com/watch?v=$id")
                val c = URL("https://www.youtube.com/oembed?format=json&url=$q").openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 4000
                try {
                    val o = JSONObject(c.inputStream.bufferedReader().readText())
                    Preview(o.optString("title").ifBlank { null }, o.optString("author_name").ifBlank { null },
                        "https://i.ytimg.com/vi/$id/hqdefault.jpg")
                } finally {
                    c.disconnect()
                }
            }.getOrNull()
        }
    }
}
