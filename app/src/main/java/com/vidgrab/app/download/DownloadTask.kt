package com.vidgrab.app.download

import org.json.JSONArray
import org.json.JSONObject

enum class TaskStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELED }

data class SavedFile(val uri: String, val name: String, val mime: String, val size: Long)

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String?,
    val uploader: String?,
    val option: DownloadOption,
    /** For posts with several items (e.g. Instagram carousels): "1,3,4". */
    val playlistItems: String? = null,
    val status: TaskStatus = TaskStatus.QUEUED,
    /** 0..1, or -1 for an indeterminate step (merging, converting). */
    val progress: Float = 0f,
    val stage: String = "Waiting…",
    /** Bytes per second, 0 when unknown. */
    val speed: Long = 0,
    /** Bytes downloaded so far across all parts (video + audio). */
    val downloaded: Long = 0,
    /** Expected total bytes across all parts; 0 when unknown. */
    val total: Long = 0,
    /** Seconds left, 0 when unknown. */
    val eta: Long = 0,
    val error: String? = null,
    val files: List<SavedFile> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** Needs the download service (queued or running). */
    val isActive get() = status == TaskStatus.QUEUED || status == TaskStatus.RUNNING
    /** Not finished yet: shown under "In progress". */
    val isOpen get() = isActive || status == TaskStatus.PAUSED
    val savedBytes get() = files.sumOf { it.size }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("url", url); put("title", title)
        put("thumbnail", thumbnail); put("uploader", uploader)
        put("option", option.encode()); put("playlistItems", playlistItems)
        put("status", status.name); put("error", error); put("createdAt", createdAt)
        put("downloaded", downloaded); put("total", total)
        put("files", JSONArray().apply {
            files.forEach { f ->
                put(JSONObject().put("uri", f.uri).put("name", f.name).put("mime", f.mime).put("size", f.size))
            }
        })
    }

    companion object {
        private fun JSONObject.s(k: String) = if (isNull(k)) null else optString(k).takeIf { it.isNotEmpty() }

        fun fromJson(o: JSONObject): DownloadTask {
            val arr = o.optJSONArray("files") ?: JSONArray()
            val files = (0 until arr.length()).map {
                val f = arr.getJSONObject(it)
                SavedFile(f.getString("uri"), f.getString("name"), f.getString("mime"), f.optLong("size"))
            }
            val status = runCatching { TaskStatus.valueOf(o.getString("status")) }.getOrDefault(TaskStatus.FAILED)
            return DownloadTask(
                id = o.getString("id"),
                url = o.getString("url"),
                title = o.optString("title", "Video"),
                thumbnail = o.s("thumbnail"),
                uploader = o.s("uploader"),
                option = DownloadOption.decode(o.optString("option", "v:0")),
                playlistItems = o.s("playlistItems"),
                status = status,
                downloaded = o.optLong("downloaded"),
                total = o.optLong("total"),
                progress = when {
                    status == TaskStatus.DONE -> 1f
                    o.optLong("total") > 0 -> (o.optLong("downloaded").toFloat() / o.optLong("total")).coerceIn(0f, 1f)
                    else -> 0f
                },
                stage = "",
                error = o.s("error"),
                files = files,
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
    }
}
