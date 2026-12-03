package com.vidgrab.app.download

import java.io.File

/**
 * Turns yt-dlp / aria2c output into one overall progress figure.
 *
 * A video download is usually two files (video stream, then audio stream) that are merged
 * afterwards. Progress here is counted in bytes across both, so the bar moves from 0 to 100%
 * once instead of restarting for the audio track.
 *
 * @param expected size estimate from the quality picker (all parts together), 0 if unknown.
 */
class ProgressTracker(private val option: DownloadOption, private val expected: Long) {
    data class Snapshot(
        val progress: Float,
        val stage: String,
        val speed: Long,
        val downloaded: Long,
        val total: Long,
        val eta: Long,
    )

    companion object {
        /** Machine-readable progress for yt-dlp's own downloader. */
        const val TEMPLATE = "download:[vg] %(progress.downloaded_bytes)s %(progress.total_bytes)s " +
            "%(progress.total_bytes_estimate)s %(progress.speed)s"
        private val formatsRx = Regex("""Downloading \d+ format\(s\): (\S+)""")
        private val alreadyRx = Regex("""^\[download] (.+) has already been downloaded""")
        private val itemRx = Regex("""item (\d+) of (\d+)""")
        // [#2089b0 25MiB/275MiB(9%) CN:8 DL:12MiB ETA:20s]
        private val aria2Rx = Regex("""\[#\w+\s+([\d.]+)(\w+)/([\d.]+)(\w+)\(\d+%\)(?:\s+CN:(\d+))?(?:.*?DL:([\d.]+)(\w+))?""")

        private fun bytes(n: String, unit: String): Long {
            val v = n.toDoubleOrNull() ?: return 0
            val m = when (unit.uppercase()) {
                "KIB", "KB", "K" -> 1024.0
                "MIB", "MB", "M" -> 1024.0 * 1024
                "GIB", "GB", "G" -> 1024.0 * 1024 * 1024
                else -> 1.0
            }
            return (v * m).toLong()
        }
    }

    private var item: String? = null
    private var streams = 1
    private var streamIndex = 0
    private var doneBytes = 0L
    private var curDone = 0L
    private var curTotal = 0L
    private var speed = 0.0
    private var connections = 0
    private var stage = "Getting video info…"
    private var phase = false // post-processing: merge / convert
    private var lastEmit = 0L

    private var lastPollBytes = -1L
    private var lastPollAt = 0L

    /**
     * Progress measured from disk for aria2c, whose own output arrives in large buffered
     * chunks. [done]/[total] are for the file currently being downloaded.
     */
    @Synchronized
    fun external(done: Long, total: Long, parts: Int): Snapshot? {
        if (streamIndex == 0 || phase) return null
        val now = System.currentTimeMillis()
        if (lastPollBytes >= 0 && done >= lastPollBytes && now > lastPollAt) {
            smooth((done - lastPollBytes) * 1000.0 / (now - lastPollAt))
        }
        lastPollBytes = done
        lastPollAt = now
        curDone = maxOf(curDone, done)
        if (total > 0) curTotal = total
        connections = parts
        if (stage == "Getting video info…") stage = streamLabel()
        lastEmit = now
        return snapshot()
    }

    @Synchronized
    fun feed(line: String): Snapshot? {
        var force = false
        when {
            line.startsWith("[download] Downloading item") -> {
                itemRx.find(line)?.let { item = "Item ${it.groupValues[1]}/${it.groupValues[2]}" }
                streams = 1; streamIndex = 0; doneBytes = 0; curDone = 0; curTotal = 0; phase = false
                force = true
            }
            formatsRx.containsMatchIn(line) -> {
                streams = formatsRx.find(line)!!.groupValues[1].split('+').size.coerceAtLeast(1)
            }
            line.startsWith("[download] Destination:") -> {
                nextStream(0)
                stage = streamLabel()
                force = true
            }
            alreadyRx.containsMatchIn(line) -> {
                // Resumed task: this part finished before the pause.
                val size = File(alreadyRx.find(line)!!.groupValues[1].trim()).length()
                nextStream(size)
                force = true
            }
            line.startsWith("[Merger]") -> phase("Merging video + audio…").also { force = true }
            line.startsWith("[ExtractAudio]") -> {
                val fmt = (option as? DownloadOption.Audio)?.format?.uppercase() ?: "audio"
                phase("Converting to $fmt…"); force = true
            }
            line.startsWith("[EmbedThumbnail]") || line.startsWith("[Metadata]") ||
                line.startsWith("[FixupM3u8]") || line.startsWith("[ThumbnailsConvertor]") ||
                line.startsWith("[VideoRemuxer]") || line.startsWith("[FixupM4a]") -> {
                phase("Finishing up…"); force = true
            }
            line.startsWith("[vg] ") -> {
                val p = line.removePrefix("[vg] ").trim().split(' ')
                curDone = p.getOrNull(0)?.toDoubleOrNull()?.toLong() ?: curDone
                val t = p.getOrNull(1)?.toDoubleOrNull() ?: p.getOrNull(2)?.toDoubleOrNull()
                if (t != null && t > 0) curTotal = t.toLong()
                p.getOrNull(3)?.toDoubleOrNull()?.let { smooth(it) }
                connections = 0
                if (stage == "Getting video info…") stage = streamLabel()
            }
            else -> {
                val a = aria2Rx.find(line) ?: return null
                curDone = bytes(a.groupValues[1], a.groupValues[2])
                bytes(a.groupValues[3], a.groupValues[4]).takeIf { it > 0 }?.let { curTotal = it }
                connections = a.groupValues[5].toIntOrNull() ?: connections
                if (a.groupValues[6].isNotEmpty()) smooth(bytes(a.groupValues[6], a.groupValues[7]).toDouble())
                if (stage == "Getting video info…") stage = streamLabel()
            }
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastEmit < 250) return null
        lastEmit = now
        return snapshot()
    }

    private fun nextStream(alreadyHave: Long) {
        if (streamIndex > 0) doneBytes += maxOf(curTotal, curDone)
        lastPollBytes = -1
        streamIndex++
        curDone = alreadyHave
        curTotal = alreadyHave
        phase = false
    }

    private fun streamLabel(): String = when {
        option is DownloadOption.Audio -> "Downloading audio"
        streams >= 2 && streamIndex >= 2 -> "Downloading audio track"
        streams >= 2 -> "Downloading video"
        else -> "Downloading"
    }

    private fun smooth(bps: Double) {
        speed = if (speed <= 0) bps else speed * 0.7 + bps * 0.3
    }

    private fun phase(name: String) {
        stage = name
        phase = true
        speed = 0.0
    }

    // For learning this phone's real speed: bytes gained while actually downloading.
    private var sampleStartAt = 0L
    private var sampleStartBytes = 0L
    private var sampleEndAt = 0L
    private var sampleEndBytes = 0L

    /** (bytes, millis) downloaded during this run, excluding what was already there on resume. */
    @Synchronized
    fun measured(): Pair<Long, Long> = (sampleEndBytes - sampleStartBytes) to (sampleEndAt - sampleStartAt)

    private fun snapshot(): Snapshot {
        val downloaded = doneBytes + curDone
        if (!phase && streamIndex > 0 && downloaded > 0) {
            val now = System.currentTimeMillis()
            if (sampleStartAt == 0L) { sampleStartAt = now; sampleStartBytes = downloaded }
            if (downloaded > sampleEndBytes) { sampleEndAt = now; sampleEndBytes = downloaded }
        }
        val known = doneBytes + maxOf(curTotal, curDone)
        // Until the last part starts its size is unknown, so lean on the picker's estimate.
        val total = if (streamIndex >= streams) known else maxOf(expected, known)
        val progress = when {
            phase -> -1f
            total > 0 && streamIndex > 0 -> (downloaded.toFloat() / total).coerceIn(0f, 1f)
            else -> -1f
        }
        val bps = if (phase) 0L else speed.toLong()
        val eta = if (bps > 0 && total > downloaded) (total - downloaded) / bps else 0
        var label = stage
        if (!phase && connections > 1 && stage.startsWith("Downloading")) label += " · $connections connections"
        item?.let { label = "$it · $label" }
        return Snapshot(progress, label, bps, downloaded, total, eta)
    }
}
