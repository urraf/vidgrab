package com.vidgrab.app.engine

import android.content.Context
import com.vidgrab.app.data.Prefs
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Owns the on-device yt-dlp + FFmpeg + aria2c runtime. */
object Engine {
    sealed interface State {
        data object Starting : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Starting)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    private val _version = MutableStateFlow("")
    val version: StateFlow<String> = _version.asStateFlow()

    fun init(context: Context, scope: CoroutineScope) {
        val app = context.applicationContext
        scope.launch(Dispatchers.IO) {
            try {
                YoutubeDL.init(app)
                FFmpeg.init(app)
                Aria2c.init(app)
                _version.value = currentVersion(app)
            } catch (t: Throwable) {
                android.util.Log.e("VidGrab", "Engine init failed", t)
                _state.value = State.Failed(t.message ?: "The download engine failed to start")
                return@launch
            }
            // The yt-dlp bundled in the APK ages quickly (YouTube changes often), so the
            // very first launch fetches the latest one *before* accepting downloads.
            if (Prefs.lastUpdateCheck == 0L) {
                withTimeoutOrNull(90_000) { runCatching { doUpdate(app) } }
            }
            _state.value = State.Ready
            // After that, refresh at most once a day in the background.
            val day = 24L * 60 * 60 * 1000
            if (Prefs.autoUpdate && System.currentTimeMillis() - Prefs.lastUpdateCheck > day) {
                runCatching { doUpdate(app) }
            }
        }
    }

    /**
     * yt-dlp's cache (YouTube player code and solved signature challenges). The library
     * disables caching unless a directory is given, which made every lookup re-download
     * and re-solve YouTube's player script.
     */
    fun cacheDir(context: Context) = java.io.File(context.applicationContext.filesDir, "ytdlp-cache")

    suspend fun awaitReady() {
        val s = state.first { it !is State.Starting }
        if (s is State.Failed) throw IllegalStateException(s.message)
    }

    /** Updates yt-dlp from GitHub. Returns true if a new version was installed. */
    suspend fun update(context: Context): Boolean {
        awaitReady()
        return doUpdate(context)
    }

    private suspend fun doUpdate(context: Context): Boolean = withContext(Dispatchers.IO) {
        _updating.value = true
        try {
            val channel = if (Prefs.nightly) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
            val status = YoutubeDL.updateYoutubeDL(context.applicationContext, channel)
            Prefs.lastUpdateCheck = System.currentTimeMillis()
            if (status == YoutubeDL.UpdateStatus.DONE) cacheDir(context).deleteRecursively()
            _version.value = currentVersion(context)
            status == YoutubeDL.UpdateStatus.DONE
        } finally {
            _updating.value = false
        }
    }

    private fun currentVersion(context: Context): String =
        YoutubeDL.versionName(context) ?: YoutubeDL.version(context) ?: "bundled"
}
