package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.importer.YouTubeExtractResult
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import com.audiofy.app.ui.viewmodel.OnlineSearchUiState
import com.audiofy.app.ui.viewmodel.SpotifyPreviewState
import com.audiofy.app.ui.viewmodel.YouTubeExtractUiState

private enum class SearchMode(val label: String) {
    ONLINE("Search Online / Spotify"),
    LOCAL("Local Library"),
    PASTE_LINK("Paste Spotify Link")
}

private enum class OnlineCategory(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums")
}

@Composable
fun SearchImportScreen(
    onlineSearchState: OnlineSearchUiState,
    hasSpotifyApiKeys: Boolean,
    onOnlineQueryChange: (String) -> Unit,
    onPerformOnlineSearch: (String) -> Unit,
    onOpenYouTubeExtractor: (String) -> Unit,
    onDownloadOnlineTrack: (OnlineSearchItem) -> Unit,
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit,
    downloadedTracks: List<TrackEntity>,
    spotifyUrlInput: String,
    onSpotifyUrlChange: (String) -> Unit,
    onFetchPreview: (String) -> Unit,
    onClearPreview: () -> Unit,
    onStartImport: (SpotifyMetadata) -> Unit,
    previewState: SpotifyPreviewState,
    activeDownloads: List<DownloadJobEntity>,
    onOpenDownloadsScreen: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchResults: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var mode by rememberSaveable { mutableStateOf(SearchMode.ONLINE) }
    var onlineCategory by rememberSaveable { mutableStateOf(OnlineCategory.ALL) }

    // If a Spotify share link arrived, switch automatically to Paste Link if preview is ready
    if (previewState !is SpotifyPreviewState.Idle && mode == SearchMode.ONLINE && spotifyUrlInput.isNotBlank()) {
        mode = SearchMode.PASTE_LINK
    }

    val downloadedBySpotifyId = remember(downloadedTracks) {
        downloadedTracks.mapNotNull { t -> t.spotifyTrackId?.let { it to t } }.toMap()
    }
    val activeIds = remember(activeDownloads) {
        activeDownloads.map { it.spotifyTrackId }.toSet()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        item {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchMode.entries) { m ->
                    val selected = mode == m
                    FilterChip(
                        selected = selected,
                        onClick = { mode = m },
                        label = {
                            Text(m.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurplePrimary,
                            selectedLabelColor = TextPrimary,
                            containerColor = ObsidianSurfaceElevated,
                            labelColor = TextSecondary
                        ),
                        shape = CircleShape
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (activeDownloads.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurpleDeep.copy(alpha = 0.65f))
                        .clickable(onClick = onOpenDownloadsScreen)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Downloading ${activeDownloads.size} tracks...",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text("View", color = PurpleSoft, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (mode) {
            SearchMode.ONLINE -> {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        OutlinedTextField(
                            value = onlineSearchState.query,
                            onValueChange = onOnlineQueryChange,
                            placeholder = { Text("Search songs, playlists, or paste Spotify link...", color = TextSecondary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                            trailingIcon = {
                                if (onlineSearchState.query.isNotBlank()) {
                                    IconButton(onClick = { onOnlineQueryChange("") }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onPerformOnlineSearch(onlineSearchState.query) }),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PurpleGlow,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onPerformOnlineSearch(onlineSearchState.query) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Search", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onOpenYouTubeExtractor(onlineSearchState.query) },
                                modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.PlayCircle, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("YouTube", color = PurpleBadgeText)
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (hasSpotifyApiKeys) {
                                "Engine: Spotify Web API + Fast M4A/MP4 • Tap 'YouTube' for link/playlist import"
                            } else {
                                "Engine: Instant Music Search • Tap 'YouTube' to extract any song or playlist"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleSoft
                        )
                    }
                }

                if (onlineSearchState.isSearching) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Searching songs & playlists...", color = TextPrimary)
                        }
                    }
                }

                if (!onlineSearchState.error.isNullOrBlank()) {
                    item {
                        Text(
                            text = onlineSearchState.error,
                            color = StatusError,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                val results = onlineSearchState.results
                if (results != null) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(OnlineCategory.entries) { cat ->
                                val selected = onlineCategory == cat
                                FilterChip(
                                    selected = selected,
                                    onClick = { onlineCategory = cat },
                                    label = { Text(cat.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PurpleDeep,
                                        selectedLabelColor = PurpleBadgeText,
                                        containerColor = ObsidianSurfaceElevated,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }

                    if (onlineCategory in listOf(OnlineCategory.ALL, OnlineCategory.SONGS) && results.tracks.isNotEmpty()) {
                        item {
                            Text(
                                text = if (results.source == OnlineSearchSource.SPOTIFY_API) "Spotify Songs" else "Songs",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        items(results.tracks, key = { "os_${it.id}_${it.title}" }) { item ->
                            val localMatch = downloadedBySpotifyId[item.id]
                            val isQueued = item.id in activeIds
                            OnlineResultRow(
                                item = item,
                                isDownloaded = localMatch != null,
                                isQueued = isQueued,
                                onClick = {
                                    if (localMatch != null) onPlayTrack(localMatch, downloadedTracks)
                                    else onDownloadOnlineTrack(item)
                                }
                            )
                        }
                    }

                    if (onlineCategory in listOf(OnlineCategory.ALL, OnlineCategory.PLAYLISTS) && results.playlists.isNotEmpty()) {
                        item {
                            Text(
                                text = if (results.source == OnlineSearchSource.SPOTIFY_API) "Spotify Playlists" else "Playlists",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(results.playlists, key = { "op_${it.id}_${it.title}" }) { item ->
                            OnlineCollectionRow(item = item, onClick = { onOpenOnlineCollection(item) })
                        }
                    }

                    if (onlineCategory in listOf(OnlineCategory.ALL, OnlineCategory.ALBUMS) && results.albums.isNotEmpty()) {
                        item {
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(results.albums, key = { "oa_${it.id}_${it.title}" }) { item ->
                            OnlineCollectionRow(item = item, onClick = { onOpenOnlineCollection(item) })
                        }
                    }
                }
            }

            SearchMode.LOCAL -> {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Songs, artists, or albums on device...", color = TextSecondary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Clear, null, tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PurplePrimary,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                    item {
                        Text(
                            text = "No local or downloaded songs matched \"$searchQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(searchResults, key = { "sr_${it.trackId}" }) { track ->
                        TrackRow(
                            track = track,
                            isPlaying = track.trackId == currentPlayingTrackId,
                            onClick = { onPlayTrack(track, searchResults) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }

            SearchMode.PASTE_LINK -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.verticalGradient(listOf(PurpleDeep.copy(alpha = 0.85f), ObsidianSurface))
                            )
                            .border(1.dp, PurplePrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Link, null, tint = PurpleSoft)
                            Spacer(Modifier.width(8.dp))
                            Text("Paste Spotify URL / URI", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Paste any Spotify Song, Album, or Playlist URL (or Share directly from the Spotify app).",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleBadgeText.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = spotifyUrlInput,
                            onValueChange = onSpotifyUrlChange,
                            placeholder = { Text("https://open.spotify.com/playlist/...", color = TextSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                if (spotifyUrlInput.isNotBlank()) {
                                    IconButton(onClick = {
                                        onSpotifyUrlChange("")
                                        onClearPreview()
                                    }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PurpleGlow,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg.copy(alpha = 0.65f),
                                unfocusedContainerColor = ObsidianBg.copy(alpha = 0.65f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    if (clip.isNotBlank()) {
                                        onSpotifyUrlChange(clip)
                                        onFetchPreview(clip)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste Link", color = PurpleBadgeText)
                            }

                            Button(
                                onClick = { onFetchPreview(spotifyUrlInput) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Text("Fetch Tracks", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    when (previewState) {
                        SpotifyPreviewState.Idle -> Unit
                        SpotifyPreviewState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ObsidianSurface)
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Extracting Spotify tracklist & artwork...", color = TextPrimary)
                            }
                        }
                        is SpotifyPreviewState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(StatusError.copy(alpha = 0.14f))
                                    .border(1.dp, StatusError.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Text(previewState.message, color = StatusError, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is SpotifyPreviewState.Ready -> {
                            val meta = previewState.metadata
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ObsidianSurfaceElevated)
                                    .border(1.dp, PurplePrimary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ArtworkImage(
                                        uri = meta.coverUrl,
                                        contentDescription = meta.title,
                                        modifier = Modifier.size(72.dp),
                                        cornerRadius = 10.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(meta.type.name, style = MaterialTheme.typography.labelMedium, color = PurpleSoft)
                                        Text(meta.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${meta.tracks.size} tracks", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                meta.tracks.take(6).forEach { t ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${t.index}.", style = MaterialTheme.typography.bodySmall, color = PurpleSoft, modifier = Modifier.width(26.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(t.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(t.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        }
                                        Text(t.durationStr, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                if (meta.tracks.size > 6) {
                                    Text("+ ${meta.tracks.size - 6} more tracks", style = MaterialTheme.typography.bodySmall, color = PurpleSoft)
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { onStartImport(meta) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                                ) {
                                    Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Import & Download (${meta.tracks.size})", color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineResultRow(
    item: OnlineSearchItem,
    isDownloaded: Boolean,
    isQueued: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = item.coverUrl.ifBlank { null },
            contentDescription = item.title,
            modifier = Modifier.size(50.dp),
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isDownloaded) PurpleSoft else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val durStr = if (item.durationMs > 0L) " • ${formatTimeMs(item.durationMs)}" else ""
            Text(
                text = "${item.subtitle}$durStr",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        when {
            isDownloaded -> Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = PurpleGlow)
            isQueued -> CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else -> Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft)
        }
    }
}

@Composable
private fun OnlineCollectionRow(
    item: OnlineSearchItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = item.coverUrl.ifBlank { null },
            contentDescription = item.title,
            modifier = Modifier.size(54.dp),
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (item.isSpotifyNative) "SPOTIFY" else "PREVIEW",
            style = MaterialTheme.typography.bodySmall,
            color = PurpleBadgeText,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(PurpleDeep)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeExtractorBottomSheet(
    visible: Boolean,
    urlInput: String,
    extractState: YouTubeExtractUiState,
    onUrlChange: (String) -> Unit,
    onExtract: (String) -> Unit,
    onDownloadSong: (YouTubeExtractResult.SingleSong) -> Unit,
    onLoadPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayCircle, null, tint = PurpleGlow)
                Spacer(Modifier.width(8.dp))
                Text("YouTube Song & Playlist Extractor", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Paste any YouTube / YouTube Music song or playlist URL. Audiofy extracts only the song audio + thumbnail (or loads the full playlist).",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                placeholder = { Text("https://youtu.be/... or youtube.com/playlist?list=...", color = TextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    if (urlInput.isNotBlank()) {
                        IconButton(onClick = { onUrlChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PurpleGlow,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianBg.copy(alpha = 0.7f),
                    unfocusedContainerColor = ObsidianBg.copy(alpha = 0.7f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            onUrlChange(clip)
                            onExtract(clip)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Link", color = PurpleBadgeText)
                }

                Button(
                    onClick = { onExtract(urlInput) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                ) {
                    Text("Extract Song", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))

            when (extractState) {
                YouTubeExtractUiState.Idle -> Unit
                YouTubeExtractUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Extracting song audio & thumbnail...", color = TextPrimary)
                    }
                }
                is YouTubeExtractUiState.Error -> {
                    Text(
                        text = extractState.message,
                        color = StatusError,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                is YouTubeExtractUiState.SongReady -> {
                    val song = extractState.song
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, PurplePrimary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ArtworkImage(
                                uri = song.thumbnailUrl,
                                contentDescription = song.title,
                                modifier = Modifier.size(68.dp),
                                cornerRadius = 10.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist} • ${formatTimeMs(song.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = song.formatSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PurpleSoft
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Button(
                            onClick = { onDownloadSong(song) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Download Song", color = TextPrimary, fontWeight = FontWeight.Bold)
                        }

                        if (!song.playlistUrl.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onLoadPlaylist(song.playlistUrl) },
                                modifier = Modifier.fillMaxWidth(),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.PlaylistPlay, null, tint = PurpleSoft)
                                Spacer(Modifier.width(6.dp))
                                Text("Load & Download Full Playlist", color = PurpleBadgeText)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
