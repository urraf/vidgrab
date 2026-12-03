package com.vidgrab.app.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vidgrab.app.download.DownloadManager
import com.vidgrab.app.download.DownloadOption
import com.vidgrab.app.download.DownloadTask
import com.vidgrab.app.download.SpeedEstimate
import com.vidgrab.app.download.TaskStatus
import com.vidgrab.app.ui.FileActions
import com.vidgrab.app.ui.components.AppCard
import com.vidgrab.app.ui.components.IconBubble
import com.vidgrab.app.ui.components.Meta
import com.vidgrab.app.ui.components.Pill
import com.vidgrab.app.ui.components.SectionTitle
import com.vidgrab.app.ui.components.Thumbnail
import com.vidgrab.app.ui.theme.Success
import com.vidgrab.app.util.Fmt
import com.vidgrab.app.util.Urls

@Composable
fun DownloadsScreen() {
    val tasks by DownloadManager.tasks.collectAsStateWithLifecycle()
    val active = tasks.filter { it.isOpen }
    val finished = tasks.filterNot { it.isOpen }.asReversed()
    var confirmClear by remember { mutableStateOf(false) }

    if (tasks.isEmpty()) {
        EmptyState()
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Downloads", style = MaterialTheme.typography.headlineMedium) }

        if (active.isNotEmpty()) {
            item {
                SectionTitle("In progress • ${active.size}") {
                    if (active.any { it.isActive }) {
                        TextButton(onClick = { DownloadManager.pauseAll() }) { Text("Pause all") }
                    } else {
                        TextButton(onClick = { DownloadManager.resumeAll() }) { Text("Resume all") }
                    }
                    TextButton(onClick = { DownloadManager.cancelAll() }) { Text("Cancel all") }
                }
            }
            items(active, key = { it.id }) { ActiveCard(it) }
        }
        if (finished.isNotEmpty()) {
            item {
                SectionTitle("History") {
                    TextButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
            items(finished, key = { it.id }) { FinishedCard(it) }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("This only clears the list. Downloaded files stay in your Gallery and Music.") },
            confirmButton = { TextButton(onClick = { DownloadManager.clearFinished(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconBubble(Icons.Rounded.DownloadDone, MaterialTheme.colorScheme.primary, size = 88.dp)
        Spacer(Modifier.height(20.dp))
        Text("No downloads yet", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Paste a link on Home, or share a video to VidGrab from YouTube, Instagram or X.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun TaskThumb(task: DownloadTask) {
    Thumbnail(task.thumbnail, Modifier.width(104.dp).aspectRatio(16f / 9f), corner = 8.dp) {
        if (task.option is DownloadOption.Audio) {
            Box(
                Modifier.align(Alignment.Center).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(6.dp),
            ) { Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun ActiveCard(task: DownloadTask) {
    val paused = task.status == TaskStatus.PAUSED
    AppCard(padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TaskThumb(task)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Meta("${task.option.label}  ·  ${Urls.platformOf(task.url).label}")
            }
            if (paused) {
                IconButton(onClick = { DownloadManager.resume(task.id) }) {
                    Icon(Icons.Rounded.PlayArrow, "Resume", tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                IconButton(onClick = { DownloadManager.pause(task.id) }) { Icon(Icons.Rounded.Pause, "Pause") }
            }
            IconButton(onClick = { DownloadManager.cancel(task.id) }) { Icon(Icons.Rounded.Close, "Cancel") }
        }
        Spacer(Modifier.height(10.dp))
        val barMod = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
        if (!paused && (task.status == TaskStatus.QUEUED || task.progress < 0)) {
            LinearProgressIndicator(barMod)
        } else {
            LinearProgressIndicator(
                progress = { task.progress.coerceIn(0f, 1f) },
                modifier = barMod,
                color = if (paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    paused -> "Paused"
                    task.status == TaskStatus.QUEUED -> "Waiting in queue…"
                    else -> task.stage
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.progress >= 0 && (paused || task.status == TaskStatus.RUNNING)) {
                Meta("${(task.progress * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurface)
            }
        }
        // "45 MB of 275 MB          12.1 MB/s · 0:20 left"
        val amount = when {
            task.downloaded > 0 && task.total > 0 -> "${Fmt.bytes(task.downloaded)} of ${Fmt.bytes(task.total)}"
            task.downloaded > 0 -> Fmt.bytes(task.downloaded)
            task.total > 0 -> "${Fmt.bytes(task.total)}"
            else -> ""
        }
        // Not downloading right now: say how long the rest would take at this phone's usual speed.
        val estimate = run {
            val bps = SpeedEstimate.bytesPerSecond()
            val remaining = task.total - task.downloaded
            if (bps > 0 && remaining > 0) Fmt.about(remaining / bps) else null
        }
        val rate = when {
            paused -> estimate?.let { "$it left" } ?: ""
            task.status == TaskStatus.QUEUED -> estimate?.let { "takes $it" } ?: ""
            else -> listOfNotNull(
                task.speed.takeIf { it > 0 }?.let { Fmt.bytes(it) + "/s" },
                task.eta.takeIf { it > 0 }?.let { "${Fmt.duration(it.toDouble())} left" },
            ).joinToString(" · ")
        }
        if (amount.isNotEmpty() || rate.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Row {
                Meta(amount, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Meta(rate)
            }
        }
    }
}

@Composable
private fun FinishedCard(task: DownloadTask) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val done = task.status == TaskStatus.DONE
    AppCard(
        padding = PaddingValues(12.dp),
        modifier = Modifier.clickable(enabled = done && task.files.isNotEmpty()) { FileActions.open(context, task.files.first()) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TaskThumb(task)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                when (task.status) {
                    TaskStatus.DONE -> {
                        val info = listOfNotNull(
                            task.option.label,
                            Fmt.bytes(task.savedBytes).ifBlank { null },
                            if (task.files.size > 1) "${task.files.size} files" else null,
                        ).joinToString(" • ")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill("SAVED", Success)
                            Spacer(Modifier.width(6.dp))
                            Meta(info)
                        }
                    }
                    TaskStatus.CANCELED -> Pill("CANCELED", MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        Pill("FAILED", MaterialTheme.colorScheme.error)
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (done) {
                        DropdownMenuItem(
                            text = { Text("Delete file") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                            onClick = { menu = false; DownloadManager.remove(task.id, deleteFiles = true) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Remove from list") },
                        leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null) },
                        onClick = { menu = false; DownloadManager.remove(task.id, deleteFiles = false) },
                    )
                }
            }
        }
        if (!done && task.error != null) {
            Spacer(Modifier.height(8.dp))
            Text(task.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (done) {
                TextButton(onClick = { FileActions.share(context, task.files) }) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share")
                }
                TextButton(onClick = { task.files.firstOrNull()?.let { FileActions.open(context, it) } }) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Open")
                }
            } else {
                TextButton(onClick = { DownloadManager.retry(task.id) }) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Retry")
                }
            }
        }
    }
}

