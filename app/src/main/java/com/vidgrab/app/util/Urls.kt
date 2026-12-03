package com.vidgrab.app.util

import android.net.Uri

enum class Platform(val label: String, val color: Long) {
    YouTube("YouTube", 0xFFFF0033),
    Instagram("Instagram", 0xFFE1306C),
    X("X", 0xFF1D9BF0),
    Facebook("Facebook", 0xFF1877F2),
    TikTok("TikTok", 0xFF25C2D9),
    Reddit("Reddit", 0xFFFF4500),
    Vimeo("Vimeo", 0xFF1AB7EA),
    SoundCloud("SoundCloud", 0xFFFF5500),
    Other("Web", 0xFF8B5CF6);
}

object Urls {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** Pulls the first link out of shared text like "Check this out! https://youtu.be/abc". */
    fun extract(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val found = urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ']', '}', '!', '?', ';')
        if (found != null) return found
        // Allow links pasted without a scheme, e.g. "youtu.be/abc"
        val t = text.trim()
        return if (!t.contains(' ') && t.contains('.') && t.contains('/')) "https://$t" else null
    }

    fun host(url: String?): String =
        runCatching { Uri.parse(url).host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") }
            .getOrNull().orEmpty()

    fun platformOf(url: String?): Platform {
        val h = host(url)
        return when {
            h.contains("youtube.com") || h == "youtu.be" || h.contains("youtube-nocookie") -> Platform.YouTube
            h.contains("instagram.com") -> Platform.Instagram
            h == "x.com" || h.endsWith(".x.com") || h.contains("twitter.com") -> Platform.X
            h.contains("facebook.com") || h == "fb.watch" -> Platform.Facebook
            h.contains("tiktok.com") -> Platform.TikTok
            h.contains("reddit.com") || h == "redd.it" -> Platform.Reddit
            h.contains("vimeo.com") -> Platform.Vimeo
            h.contains("soundcloud.com") -> Platform.SoundCloud
            else -> Platform.Other
        }
    }

    /**
     * For a YouTube link that points at a video *inside* a playlist
     * (watch?v=..&list=..), returns the URL of the whole playlist.
     */
    fun youtubePlaylistOf(url: String): String? {
        if (platformOf(url) != Platform.YouTube) return null
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val list = runCatching { uri.getQueryParameter("list") }.getOrNull() ?: return null
        val isVideo = uri.getQueryParameter("v") != null || host(url) == "youtu.be" || uri.path?.startsWith("/shorts") == true
        return if (isVideo && list.isNotBlank()) "https://www.youtube.com/playlist?list=$list" else null
    }
}
