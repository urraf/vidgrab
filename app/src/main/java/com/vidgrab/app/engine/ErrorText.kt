package com.vidgrab.app.engine

import com.vidgrab.app.util.Platform
import com.vidgrab.app.util.Urls
import com.yausername.youtubedl_android.YoutubeDL
import org.json.JSONException

/** Turns raw yt-dlp errors into something a person can act on. */
object ErrorText {
    fun friendly(t: Throwable, url: String): String {
        if (t is YoutubeDL.CanceledException) return "Canceled"
        if (t is JSONException) return "Couldn't read the details of this link. Try updating the engine in Settings."
        val raw = t.message.orEmpty()
        val l = raw.lowercase()
        val platform = Urls.platformOf(url)
        return when {
            "unsupported url" in l -> "This link isn't supported. Copy the link of a video, post or playlist and try again."
            "confirm you" in l && "bot" in l ->
                "YouTube wants to verify this device. Update the engine in Settings → Engine, then try again."
            "confirm your age" in l || "age-restricted" in l || "inappropriate for some users" in l ->
                "This video is age-restricted and can't be downloaded without an account."
            platform == Platform.Instagram && ("login" in l || "rate-limit" in l || "not available" in l || "cookies" in l) ->
                "Instagram is hiding this post from guests. Sign in to Instagram in Settings → Accounts, then try again."
            platform == Platform.X && ("login" in l || "authenticat" in l || "cookies" in l || "nsfw" in l) ->
                "X needs you to be signed in for this post. Sign in to X in Settings → Accounts, then try again."
            platform == Platform.Facebook && ("login" in l || "cookies" in l) ->
                "Facebook needs you to be signed in for this video. Sign in in Settings → Accounts."
            "private video" in l || "this video is private" in l -> "This video is private."
            "members-only" in l || "join this channel" in l -> "This video is for channel members only."
            "video unavailable" in l || "is not available" in l -> "This video is unavailable (removed or blocked in your region)."
            "no video formats" in l || "no video could be found" in l || "there's no video" in l ->
                "No video found in this post. It may be a photo-only post."
            "unable to download webpage" in l || "failed to resolve" in l || "network is unreachable" in l ||
                "timed out" in l || "connection reset" in l || "temporary failure" in l ->
                "Network problem. Check your internet connection and try again."
            "http error 403" in l -> "The site refused the download (403). Update the engine in Settings and retry, or turn off Turbo mode."
            "no space left" in l -> "Your phone is out of storage space."
            else -> {
                val line = raw.lines().lastOrNull { it.startsWith("ERROR:") } ?: raw.lines().lastOrNull { it.isNotBlank() }
                line?.removePrefix("ERROR:")?.trim()
                    ?.replace(Regex("""^\[[^\]]+]\s*[\w-]*:\s*"""), "")
                    ?.take(280)
                    ?.ifBlank { null }
                    ?: "Something went wrong. Please try again."
            }
        }
    }
}
