package com.vidgrab.app.ui.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vidgrab.app.download.DownloadManager
import com.vidgrab.app.download.DownloadOption
import com.vidgrab.app.download.DownloadTask
import com.vidgrab.app.download.QualityChoices
import com.vidgrab.app.engine.ErrorText
import com.vidgrab.app.engine.Extractor
import com.vidgrab.app.engine.MediaInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface HomeState {
    data object Idle : HomeState
    data class Loading(val url: String, val preview: QuickPreview.Preview? = null) : HomeState
    data class Failed(val url: String, val message: String) : HomeState
    data class Ready(val info: MediaInfo) : HomeState
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    var input by mutableStateOf("")
    var state by mutableStateOf<HomeState>(HomeState.Idle)
        private set

    /** Playlist picker state (reset for every new playlist). */
    var playlistSelected by mutableStateOf<Set<Int>>(emptySet())
    var playlistOption by mutableStateOf<DownloadOption>(DownloadOption.Video(1080))

    private var job: Job? = null

    fun fetch(raw: String = input) {
        val url = com.vidgrab.app.util.Urls.extract(raw)
        if (url == null) {
            state = HomeState.Failed(raw, "That doesn't look like a link. Copy a video, post or playlist link and paste it here.")
            return
        }
        input = url
        job?.cancel()
        state = HomeState.Loading(url, QuickPreview.instant(url))
        job = viewModelScope.launch {
            // Title + thumbnail in well under a second, while the full lookup runs.
            val previewJob = launch {
                QuickPreview.load(url)?.let { p -> if ((state as? HomeState.Loading)?.url == url) state = HomeState.Loading(url, p) }
            }
            state = try {
                val info = Extractor.fetch(getApplication(), url)
                playlistSelected = info.entries.map { it.index }.toSet()
                previewJob.cancel()
                HomeState.Ready(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                previewJob.cancel()
                HomeState.Failed(url, ErrorText.friendly(e, url))
            }
        }
    }

    fun reset() {
        job?.cancel()
        input = ""
        state = HomeState.Idle
    }

    fun download(info: MediaInfo, option: DownloadOption) {
        // Bytes to download (all parts), so progress can show "X MB of Y MB" from the start.
        val expected = when (option) {
            is DownloadOption.Video -> QualityChoices.video(info).firstOrNull { it.option == option }?.sizeBytes ?: 0
            is DownloadOption.Audio -> info.bestAudio?.estimatedSize(info.duration) ?: 0
        }
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = info.sourceUrl,
            title = info.title,
            thumbnail = info.thumbnail,
            uploader = info.uploader,
            option = option,
            total = expected,
        )
        // Hand over what we already looked up, so the download doesn't repeat the lookup.
        val json = info.rawJson?.takeIf { !info.isPlaylist }
        DownloadManager.enqueue(listOf(task), if (json != null) mapOf(task.id to json) else emptyMap())
    }

    /** Returns the number of downloads queued. */
    fun downloadPlaylist(info: MediaInfo, selected: Set<Int>, option: DownloadOption): Int {
        val chosen = info.entries.filter { it.index in selected }
        if (chosen.isEmpty()) return 0
        val tasks = if (info.entriesAreLinks) {
            // Each video is its own download: parallel, individually retryable.
            chosen.map { e ->
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = e.url!!,
                    title = e.title,
                    thumbnail = e.thumbnail ?: info.thumbnail,
                    uploader = e.uploader ?: info.uploader,
                    option = option,
                )
            }
        } else {
            // Multi-item post (e.g. Instagram carousel): one download for the selected items.
            listOf(
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = info.sourceUrl,
                    title = info.title,
                    thumbnail = info.thumbnail,
                    uploader = info.uploader,
                    option = option,
                    playlistItems = chosen.joinToString(",") { "${it.index}" },
                )
            )
        }
        DownloadManager.enqueue(tasks)
        return tasks.size
    }
}
