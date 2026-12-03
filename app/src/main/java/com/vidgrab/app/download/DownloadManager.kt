package com.vidgrab.app.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.vidgrab.app.data.Prefs
import com.vidgrab.app.engine.Engine
import com.vidgrab.app.engine.ErrorText
import com.vidgrab.app.util.Platform
import com.vidgrab.app.util.Urls
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.io.File

/** Download queue: runs tasks in parallel, pauses/resumes them, keeps history. */
object DownloadManager {
    private const val TAG = "VidGrab"

    /** Stream links in fetched info expire (YouTube: ~6 h), so reuse it only while fresh. */
    private const val INFO_MAX_AGE = 2L * 60 * 60 * 1000

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())

    /** Chronological order (oldest first). */
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val running = HashMap<String, Job>()
    private val lock = Any()
    private val saveMutex = Mutex()
    private val historyFile get() = File(app.filesDir, "history.json")

    /** Partial downloads live here (not in cache) so a paused download survives a restart. */
    private val workRoot get() = File(app.filesDir, "dl")
    private fun workDir(id: String) = File(workRoot, id)
    private fun infoFile(id: String) = File(workRoot, "$id.json")

    fun init(context: Context) {
        app = context.applicationContext
        File(app.cacheDir, "dl").deleteRecursively() // location used by older builds
        // Anything that was downloading when the app was closed becomes paused and can resume.
        val loaded = load().map { if (it.isActive) it.copy(status = TaskStatus.PAUSED, stage = "") else it }
        _tasks.value = loaded
        val resumable = loaded.filter { it.status == TaskStatus.PAUSED }.map { it.id }.toSet()
        workRoot.listFiles()?.forEach { f ->
            if (f.name.removeSuffix(".json") !in resumable) f.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------- public API

    /** @param infoJson fetched details per task id, so those downloads skip a second lookup. */
    fun enqueue(newTasks: List<DownloadTask>, infoJson: Map<String, String> = emptyMap()) {
        if (newTasks.isEmpty()) return
        workRoot.mkdirs()
        infoJson.forEach { (id, json) -> runCatching { infoFile(id).writeText(json) } }
        _tasks.update { it + newTasks }
        persist()
        ensureService()
        schedule()
    }

    fun pause(id: String) {
        val t = get(id) ?: return
        when (t.status) {
            TaskStatus.QUEUED -> update(id) { copy(status = TaskStatus.PAUSED, speed = 0, eta = 0, stage = "") }
            TaskStatus.RUNNING -> {
                update(id) { copy(status = TaskStatus.PAUSED, speed = 0, eta = 0, stage = "") }
                // Keep the partial files; just stop the processes writing them.
                scope.launch { Procs.stopAll(workDir(id)) }
            }
            else -> return
        }
        persist()
        schedule()
    }

    fun pauseAll() = _tasks.value.filter { it.isActive }.forEach { pause(it.id) }

    fun resume(id: String) {
        if (get(id)?.status != TaskStatus.PAUSED) return
        update(id) { copy(status = TaskStatus.QUEUED, stage = "Waiting…", error = null) }
        persist()
        ensureService()
        schedule()
    }

    fun resumeAll() = _tasks.value.filter { it.status == TaskStatus.PAUSED }.forEach { resume(it.id) }

    fun cancel(id: String) {
        val t = get(id) ?: return
        if (!t.isOpen) return
        val wasRunning = synchronized(lock) { running.containsKey(id) }
        update(id) { copy(status = TaskStatus.CANCELED, stage = "Canceled", speed = 0, eta = 0) }
        scope.launch {
            if (wasRunning) {
                Procs.stopAll(workDir(id), graceMs = 300)
                YoutubeDL.destroyProcessById(id)
            } else {
                cleanup(id) // the running job cleans up after itself
            }
        }
        persist()
        schedule()
    }

    fun cancelAll() = _tasks.value.filter { it.isOpen }.forEach { cancel(it.id) }

    fun retry(id: String) {
        val t = get(id) ?: return
        if (t.isOpen) return
        cleanup(id)
        update(id) {
            copy(status = TaskStatus.QUEUED, progress = 0f, stage = "Waiting…", error = null, speed = 0, eta = 0, downloaded = 0)
        }
        persist()
        ensureService()
        schedule()
    }

    fun remove(id: String, deleteFiles: Boolean) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.isOpen) cancel(id)
        if (deleteFiles) task.files.forEach { f ->
            runCatching { app.contentResolver.delete(Uri.parse(f.uri), null, null) }
        }
        _tasks.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.isOpen } }
        persist()
    }

    // ---------------------------------------------------------------- internals

    private fun get(id: String) = _tasks.value.firstOrNull { it.id == id }

    private fun update(id: String, f: DownloadTask.() -> DownloadTask) =
        _tasks.update { list -> list.map { if (it.id == id) it.f() else it } }

    private fun cleanup(id: String) {
        workDir(id).deleteRecursively()
        infoFile(id).delete()
    }

    private fun ensureService() {
        runCatching { ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java)) }
    }

    private fun schedule() {
        synchronized(lock) {
            val max = Prefs.maxParallel.coerceIn(1, 5)
            val queued = _tasks.value.filter { it.status == TaskStatus.QUEUED && !running.containsKey(it.id) }
            for (t in queued) {
                if (running.size >= max) break
                update(t.id) {
                    if (downloaded > 0) copy(status = TaskStatus.RUNNING, stage = "Resuming…")
                    else copy(status = TaskStatus.RUNNING, stage = "Starting…", progress = -1f)
                }
                running[t.id] = scope.launch {
                    try {
                        runTask(t.id)
                    } finally {
                        synchronized(lock) { running.remove(t.id) }
                        schedule()
                    }
                }
            }
        }
    }

    private fun isRunning(id: String) = get(id)?.status == TaskStatus.RUNNING

    private suspend fun runTask(id: String) {
        val task = get(id)?.takeIf { it.status == TaskStatus.RUNNING } ?: return
        val dir = workDir(id).apply { mkdirs() }
        var info: File? = infoFile(id).takeIf {
            it.exists() && task.playlistItems == null && System.currentTimeMillis() - it.lastModified() < INFO_MAX_AGE
        }
        // aria2c writes parts out of order; a file it started can only be finished by aria2c.
        val ariaStarted = dir.walkTopDown().any { it.name.endsWith(".aria2") }
        var segmented = Prefs.connections > 1 || ariaStarted
        var fastYoutube = Urls.platformOf(task.url) == Platform.YouTube
        try {
            Engine.awaitReady()
            // A clean run (fresh start, nothing retried) is a fair sample of the fixed cost
            // around the transfer: engine start, connection ramp-up, merging, saving.
            var cleanRun = task.downloaded == 0L && info != null
            while (true) {
                val attemptStart = System.currentTimeMillis()
                Log.i(TAG, "download attempt started: ${task.option.label}")
                // The picker's size estimate (or the last known total, when resuming).
                val tracker = ProgressTracker(task.option, get(id)?.total ?: 0)
                try {
                    val request = RequestBuilder.build(app, task, dir, info, segmented, fastYoutube)
                    if (!isRunning(id)) return
                    val apply = { s: ProgressTracker.Snapshot ->
                        update(id) {
                            if (status != TaskStatus.RUNNING) this
                            else copy(progress = s.progress, stage = s.stage, speed = s.speed, downloaded = s.downloaded, total = s.total, eta = s.eta)
                        }
                    }
                    // aria2c's own progress text arrives in big buffered chunks, so read it off the disk.
                    val parts = Prefs.connections.coerceIn(1, 16)
                    val poller = if (segmented) scope.launch {
                        while (true) {
                            delay(500)
                            AriaProgress.read(dir)?.let { (done, total) -> tracker.external(done, total, parts)?.let(apply) }
                        }
                    } else null
                    try {
                        YoutubeDL.execute(request, id) { _, _, line ->
                            if (!isRunning(id)) return@execute
                            tracker.feed(line)?.let(apply)
                        }
                    } finally {
                        poller?.cancel()
                        tracker.measured().let { (bytes, ms) -> SpeedEstimate.record(bytes, ms) }
                    }
                    publish(id, dir)
                    if (cleanRun && task.option is DownloadOption.Video && get(id)?.status == TaskStatus.DONE) {
                        val transferMs = tracker.measured().second
                        if (transferMs > 0) SpeedEstimate.recordOverhead(System.currentTimeMillis() - attemptStart - transferMs)
                    }
                    return
                } catch (e: Throwable) {
                    if (!isRunning(id)) return // paused or canceled by the user
                    if (e is YoutubeDL.CanceledException) {
                        update(id) { copy(status = TaskStatus.CANCELED, stage = "Canceled", speed = 0) }
                        persist()
                        return
                    }
                    val msg = e.message.orEmpty()
                    val postProcessingOnly = outputs(dir).isNotEmpty() &&
                        (msg.contains("Postprocessing", true) || msg.contains("thumbnail", true) || msg.contains("metadata", true))
                    cleanRun = false
                    when {
                        // The media itself downloaded fine; only cover-art/metadata embedding failed.
                        postProcessingOnly -> {
                            runCatching { publish(id, dir) }.onFailure { fail(id, ErrorText.friendly(it, task.url)) }
                            return
                        }
                        // Saved links may have expired: look the page up again.
                        info != null -> {
                            Log.w(TAG, "download with saved info failed, looking up again: ${msg.take(300)}")
                            info.delete(); info = null
                        }
                        // The quick YouTube lookup can't handle this video: use yt-dlp's defaults.
                        fastYoutube -> {
                            Log.w(TAG, "fast YouTube lookup failed, using defaults: ${msg.take(300)}")
                            fastYoutube = false
                        }
                        // Some servers refuse several connections: fall back to one, from scratch.
                        segmented -> {
                            Log.w(TAG, "segmented download failed, retrying with one connection: ${msg.take(300)}")
                            segmented = false
                            dir.deleteRecursively(); dir.mkdirs()
                            update(id) { copy(downloaded = 0, progress = -1f, stage = "Retrying…") }
                        }
                        else -> {
                            fail(id, ErrorText.friendly(e, task.url))
                            return
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            if (isRunning(id)) fail(id, ErrorText.friendly(e, task.url))
        } finally {
            // Keep partial files while the task can still continue (paused, or resumed
            // again before this job finished stopping).
            if (get(id)?.isOpen != true) cleanup(id)
        }
    }

    private fun publish(id: String, dir: File) {
        update(id) { copy(stage = "Saving to your phone…", progress = -1f, speed = 0, eta = 0) }
        val files = outputs(dir)
        if (files.isEmpty()) {
            fail(id, "Download finished but no file was created. Try another quality.")
            return
        }
        val saved = files.map { MediaSaver.save(app, it) }
        update(id) { copy(status = TaskStatus.DONE, progress = 1f, stage = "", speed = 0, eta = 0, error = null, files = saved) }
        persist()
        get(id)?.let { Notifier.finished(app, it) }
    }

    private fun fail(id: String, message: String) {
        update(id) { copy(status = TaskStatus.FAILED, error = message, stage = "", speed = 0, eta = 0) }
        persist()
        get(id)?.let { Notifier.finished(app, it) }
    }

    private val intermediateRx = Regex("""^(\s\d+)?\.f[\w-]+\.\w+$""")

    /** Final media files in [dir], skipping partial/intermediate/leftover files. */
    private fun outputs(dir: File): List<File> {
        val all = dir.walkTopDown().filter { it.isFile && it.length() > 0 }.filterNot { f ->
            val n = f.name
            n.endsWith(".part") || n.contains(".part-Frag") || n.endsWith(".ytdl") || n.endsWith(".temp") ||
                n.endsWith(".aria2") || n.endsWith(".frag.urls") ||
                intermediateRx.matches(n.substringAfterLast(']'))
        }.sortedBy { it.name }.toList()
        val media = all.filterNot { MediaSaver.mimeOf(it).startsWith("image/") }
        return media.ifEmpty { all }
    }

    private fun load(): List<DownloadTask> = runCatching {
        val arr = JSONArray(historyFile.readText())
        (0 until arr.length()).mapNotNull { runCatching { DownloadTask.fromJson(arr.getJSONObject(it)) }.getOrNull() }
    }.getOrDefault(emptyList())

    private fun persist() {
        scope.launch {
            saveMutex.withLock {
                val arr = JSONArray()
                _tasks.value.takeLast(500).forEach { arr.put(it.toJson()) }
                val tmp = File(historyFile.path + ".tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(historyFile)
            }
        }
    }
}
