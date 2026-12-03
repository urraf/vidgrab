package com.vidgrab.app.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vidgrab.app.download.DownloadOption
import com.vidgrab.app.download.QualityChoice
import com.vidgrab.app.download.QualityChoices
import com.vidgrab.app.download.SpeedEstimate
import com.vidgrab.app.engine.Engine
import com.vidgrab.app.engine.MediaInfo
import com.vidgrab.app.engine.PlaylistEntry
import com.vidgrab.app.ui.components.AppCard
import com.vidgrab.app.ui.components.CornerLabel
import com.vidgrab.app.ui.components.Mark
import com.vidgrab.app.ui.components.Meta
import com.vidgrab.app.ui.components.PlatformPill
import com.vidgrab.app.ui.components.PrimaryButton
import com.vidgrab.app.ui.components.SectionTitle
import com.vidgrab.app.ui.components.Thumbnail
import com.vidgrab.app.ui.theme.Mono
import com.vidgrab.app.util.Fmt
import com.vidgrab.app.util.Urls

@Composable
fun HomeScreen(vm: HomeViewModel, onQueued: (Int) -> Unit) {
    val state = vm.state
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { Header() }
        item(key = "input") { UrlInput(vm) }

        when (state) {
            HomeState.Idle -> item(key = "howto") { HowTo() }
            is HomeState.Loading -> item(key = "loading") { LoadingCard(state.url, state.preview) }
            is HomeState.Failed -> item(key = "error") { ErrorCard(state.message) { vm.fetch(state.url) } }
            is HomeState.Ready -> {
                val info = state.info
                if (!info.isPlaylist) {
                    item(key = "media-${info.id}") {
                        SingleResult(
                            info = info,
                            onDownload = { vm.download(info, it); onQueued(1) },
                            onOpenPlaylist = { vm.fetch(it) },
                        )
                    }
                } else {
                    playlistItems(info, vm, onQueued)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ header & input

@Composable
private fun Header() {
    val engine by Engine.state.collectAsStateWithLifecycle()
    val updating by Engine.updating.collectAsStateWithLifecycle()
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(30.dp)
        Spacer(Modifier.width(10.dp))
        Text("VidGrab", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        when (val e = engine) {
            Engine.State.Starting -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                Spacer(Modifier.width(6.dp))
                Meta(if (updating) "updating engine" else "starting")
            }
            is Engine.State.Failed -> Meta("engine error", color = MaterialTheme.colorScheme.error)
            Engine.State.Ready -> {}
        }
    }
}

@Composable
private fun UrlInput(vm: HomeViewModel) {
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val loading = vm.state is HomeState.Loading
    Column {
        OutlinedTextField(
            value = vm.input,
            onValueChange = { vm.input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Paste a link") },
            leadingIcon = { Icon(Icons.Rounded.Link, null) },
            trailingIcon = {
                if (vm.input.isNotEmpty()) IconButton(onClick = { vm.reset() }) { Icon(Icons.Rounded.Close, "Clear") }
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { focus.clearFocus(); vm.fetch() }),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    val text = clipboard.getText()?.text
                    if (!text.isNullOrBlank()) {
                        vm.input = Urls.extract(text) ?: text
                        focus.clearFocus()
                        vm.fetch()
                    }
                },
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Paste")
            }
            PrimaryButton(
                text = if (loading) "Looking up…" else "Fetch",
                enabled = vm.input.isNotBlank() && !loading,
                onClick = { focus.clearFocus(); vm.fetch() },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ------------------------------------------------------------------ idle state

@Composable
private fun HowTo() {
    Column(Modifier.padding(top = 12.dp)) {
        Text("Quickest way", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        listOf(
            "In YouTube, Instagram or X, tap Share on a video.",
            "Pick VidGrab from the list.",
            "Choose a quality. It downloads in the background.",
        ).forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Text("${i + 1}", style = Mono.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(16.dp))
        Text("Works with", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "YouTube, Instagram, X, Facebook, TikTok, Reddit, Vimeo, SoundCloud and about a thousand other sites. " +
                "Video up to 4K or 8K where the site has it, MP3 or M4A audio, and whole playlists.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ------------------------------------------------------------------ loading & error

@Composable
private fun LoadingCard(url: String, preview: QuickPreview.Preview?) {
    AppCard {
        if (preview?.thumbnail != null) {
            Thumbnail(preview.thumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f), corner = 12.dp)
            Spacer(Modifier.height(12.dp))
        }
        Text(
            preview?.title ?: "Looking up formats…",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Meta(if (preview?.title != null) listOfNotNull(preview.author, "loading qualities…").joinToString("  ·  ") else url)
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Couldn't load this link", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = onRetry, modifier = Modifier.align(Alignment.End)) { Text("Try again") }
    }
}

// ------------------------------------------------------------------ single video

@Composable
private fun SingleResult(info: MediaInfo, onDownload: (DownloadOption) -> Unit, onOpenPlaylist: (String) -> Unit) {
    val videoChoices = remember(info) { QualityChoices.video(info) }
    val audioChoices = remember(info) { QualityChoices.audio(info) }
    val hasVideo = info.hasVideo
    var mode by remember(info) { mutableIntStateOf(if (hasVideo) 0 else 1) }
    var selected by remember(info) {
        // Default: best quality up to Full HD (sensible size); 4K is one tap away.
        mutableStateOf(
            (videoChoices.firstOrNull { (it.option as DownloadOption.Video).quality in 1..1080 } ?: videoChoices.first()).option
        )
    }
    var selectedAudio by remember(info) { mutableStateOf(audioChoices.first().option) }
    val platform = Urls.platformOf(info.sourceUrl)
    val playlistUrl = remember(info) { Urls.youtubePlaylistOf(info.sourceUrl) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Thumbnail(info.thumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f), corner = 12.dp) {
                CornerLabel(Fmt.duration(info.duration))
            }
            Spacer(Modifier.height(12.dp))
            Text(info.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Meta(listOfNotNull(platform.label, info.uploader).joinToString("  ·  "))
            if (playlistUrl != null) {
                TextButton(onClick = { onOpenPlaylist(playlistUrl) }, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Part of a playlist. Get the whole playlist")
                }
            }
        }

        if (hasVideo) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0, onClick = { mode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2, RoundedCornerShape(10.dp)),
                    icon = {},
                ) { Text("Video") }
                SegmentedButton(
                    selected = mode == 1, onClick = { mode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2, RoundedCornerShape(10.dp)),
                    icon = {},
                ) { Text("Audio only") }
            }
        }

        val choices = if (mode == 0) videoChoices else audioChoices
        val current = if (mode == 0) selected else selectedAudio
        AppCard(Modifier.animateContentSize(), padding = PaddingValues(vertical = 4.dp)) {
            choices.forEachIndexed { i, c ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
                QualityRow(c, c.option == current, SpeedEstimate.secondsFor(info, c.option, c.sizeBytes)) {
                    if (mode == 0) selected = c.option else selectedAudio = c.option
                }
            }
        }

        val chosen = choices.firstOrNull { it.option == current }
        PrimaryButton(
            text = buildString {
                append("Download")
                chosen?.sizeBytes?.takeIf { it > 0 }?.let { append("  ·  ").append(Fmt.bytes(it)) }
                chosen?.let { SpeedEstimate.secondsFor(info, it.option, it.sizeBytes) }?.let { append("  ·  ").append(Fmt.about(it)) }
            },
            onClick = { onDownload(current) },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Download,
        )
    }
}

@Composable
private fun QualityRow(choice: QualityChoice, selected: Boolean, seconds: Long?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(choice.title, style = MaterialTheme.typography.titleMedium)
                if (choice.badge in setOf("4K", "8K", "2K")) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.border(1.dp, scheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                    ) { Text(choice.badge, style = com.vidgrab.app.ui.theme.BadgeText, color = scheme.primary) }
                }
            }
            Text(choice.subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Meta(if (choice.sizeBytes > 0) "~" + Fmt.bytes(choice.sizeBytes) else "", color = scheme.onSurface)
            if (seconds != null) Meta(Fmt.about(seconds))
        }
    }
}

// ------------------------------------------------------------------ playlist

private fun LazyListScope.playlistItems(info: MediaInfo, vm: HomeViewModel, onQueued: (Int) -> Unit) {
    item(key = "pl-header-${info.id}") {
        PlaylistHeader(info, vm) {
            val n = vm.downloadPlaylist(info, vm.playlistSelected, vm.playlistOption)
            if (n > 0) onQueued(if (info.entriesAreLinks) n else 1)
        }
    }
    items(info.entries, key = { "pl-${info.id}-${it.index}" }) { e ->
        val checked = e.index in vm.playlistSelected
        PlaylistRow(e, checked) {
            vm.playlistSelected = if (checked) vm.playlistSelected - e.index else vm.playlistSelected + e.index
        }
    }
}

@Composable
private fun PlaylistHeader(info: MediaInfo, ui: HomeViewModel, onDownload: () -> Unit) {
    val platform = Urls.platformOf(info.sourceUrl)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(info.thumbnail, Modifier.width(112.dp).aspectRatio(16f / 9f), corner = 8.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                PlatformPill(platform)
                Spacer(Modifier.height(2.dp))
                Text(info.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Meta(listOfNotNull("${info.entries.size} items", info.uploader).joinToString("  ·  "))
            }
        }

        SectionTitle("Quality for every item")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(QualityChoices.playlist) { opt ->
                FilterChip(
                    selected = ui.playlistOption == opt,
                    onClick = { ui.playlistOption = opt },
                    label = { Text(if (opt is DownloadOption.Video && opt.quality == 0) "Best" else opt.label) },
                    shape = RoundedCornerShape(8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                        selectedLabelColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }
        }
        Text(
            "If an item doesn't have this quality, the closest one is used.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val all = ui.playlistSelected.size == info.entries.size
        val toggleAll = { ui.playlistSelected = if (all) emptySet() else info.entries.map { it.index }.toSet() }
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = toggleAll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = all, onCheckedChange = { toggleAll() })
            Text("Select all", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Meta("${ui.playlistSelected.size}/${info.entries.size}")
        }

        PrimaryButton(
            text = if (ui.playlistSelected.isEmpty()) "Select items" else "Download ${ui.playlistSelected.size}  ·  ${ui.playlistOption.label}",
            enabled = ui.playlistSelected.isNotEmpty(),
            onClick = onDownload,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Download,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PlaylistRow(entry: PlaylistEntry, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .background(if (checked) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.background)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Thumbnail(entry.thumbnail, Modifier.width(96.dp).aspectRatio(16f / 9f), corner = 6.dp) {
            CornerLabel(Fmt.duration(entry.duration))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Meta("#${entry.index}")
        }
    }
}
