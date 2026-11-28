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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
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
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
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
import com.audiofy.app.ui.viewmodel.SearchEngineMode
import com.audiofy.app.ui.viewmodel.SpotifyPreviewState
import com.audiofy.app.ui.viewmodel.YouTubeExtractUiState

private enum class OnlineCategory(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums")
}

@Composable
fun SearchImportScreen(
    searchEngineMode: SearchEngineMode,
    onSearchEngineModeChange: (SearchEngineMode) -> Unit,
    onlineSearchState: OnlineSearchUiState,
    youtubeSearchState: OnlineSearchUiState,
    youtubeUrlInput: String,
    youtubeExtractState: YouTubeExtractUiState,
    hasSpotifyApiKeys: Boolean,
    onOnlineQueryChange: (String) -> Unit,
    onPerformOnlineSearch: (String) -> Unit,
    onOpenLikedSongsWeb: () -> Unit,
    onPickLikedSongsFile: () -> Unit,
    onYouTubeQueryChange: (String) -> Unit,
    onSubmitYouTubeSearchOrLink: (String) -> Unit,
    onClearYouTubeSearch: () -> Unit,
    onPreviewYouTubeSong: (YouTubeExtractResult.SingleSong) -> Unit,
    onDownloadYouTubeSong: (YouTubeExtractResult.SingleSong) -> Unit,
    onLoadYouTubePlaylist: (String) -> Unit,
    onPreviewOnlineTrack: (PreviewTrackRequest) -> Unit,
    onDownloadOnlineTrack: (OnlineSearchItem) -> Unit,
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeDownloadIds: Set<String>,
    spotifyUrlInput: String,
    onSpotifyUrlChange: (String) -> Unit,
    onClearSpotifyPreview: () -> Unit,
    onStartSpotifyImport: (SpotifyMetadata) -> Unit,
    onPreviewSpotifyTrack: (SpotifyTrackMeta, String) -> Unit,
    onDownloadSpotifySingleTrack: (SpotifyTrackMeta) -> Unit,
    spotifyLinkPreviewState: SpotifyPreviewState,
    activeDownloads: List<DownloadJobEntity>,
    onOpenDownloadsScreen: () -> Unit,
    localSearchQuery: String,
    onLocalSearchQueryChange: (String) -> Unit,
    localSearchResults: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var spotifyCategory by rememberSaveable { mutableStateOf(OnlineCategory.ALL) }
    var youtubeCategory by rememberSaveable { mutableStateOf(OnlineCategory.ALL) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f)
                )
                // Quick Spotify <-> YouTube Switcher pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ObsidianSurfaceElevated)
                        .border(1.dp, ObsidianBorder, CircleShape)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(SearchEngineMode.SPOTIFY, SearchEngineMode.YOUTUBE).forEach { engine ->
                        val active = searchEngineMode == engine
                        Text(
                            text = engine.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) TextPrimary else TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) PurplePrimary else ObsidianSurfaceElevated)
                                .clickable { onSearchEngineModeChange(engine) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Mode Filter Chips: Spotify | YouTube | Local
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchEngineMode.entries) { m ->
                    val selected = searchEngineMode == m
                    FilterChip(
                        selected = selected,
                        onClick = { onSearchEngineModeChange(m) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (m) {
                                    SearchEngineMode.SPOTIFY -> Icons.Rounded.GraphicEq
                                    SearchEngineMode.YOUTUBE -> Icons.Rounded.PlayCircle
                                    SearchEngineMode.LOCAL -> Icons.Rounded.Folder
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = when (m) {
                                    SearchEngineMode.SPOTIFY -> "Spotify Search & Link"
                                    SearchEngineMode.YOUTUBE -> "YouTube Search & Link"
                                    SearchEngineMode.LOCAL -> "Local Library"
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurplePrimary,
                            selectedLabelColor = TextPrimary,
                            selectedLeadingIconColor = TextPrimary,
                            containerColor = ObsidianSurfaceElevated,
                            labelColor = TextSecondary,
                            iconColor = PurpleSoft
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

        when (searchEngineMode) {
            SearchEngineMode.SPOTIFY -> {
                val displayInput = if (spotifyUrlInput.isNotBlank() && onlineSearchState.query.isBlank()) {
                    spotifyUrlInput
                } else {
                    onlineSearchState.query
                }

                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        OutlinedTextField(
                            value = displayInput,
                            onValueChange = {
                                onOnlineQueryChange(it)
                                onSpotifyUrlChange(it)
                            },
                            placeholder = { Text("Search songs, playlists, or paste Spotify link...", color = TextSecondary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                            trailingIcon = {
                                if (displayInput.isNotBlank()) {
                                    IconButton(onClick = {
                                        onOnlineQueryChange("")
                                        onSpotifyUrlChange("")
                                        onClearSpotifyPreview()
                                    }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onPerformOnlineSearch(displayInput) }),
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
                                onClick = { onPerformOnlineSearch(displayInput) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Search Spotify", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    if (clip.isNotBlank()) {
                                        onOnlineQueryChange(clip)
                                        onSpotifyUrlChange(clip)
                                        onPerformOnlineSearch(clip)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste Link", color = PurpleBadgeText)
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasSpotifyApiKeys) "Spotify Web API • Tap song to Preview" else "Catalog Search + Spotify Link • Tap song to Preview",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleSoft,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onSearchEngineModeChange(SearchEngineMode.YOUTUBE) }) {
                                Text("Switch to YouTube", color = PurpleGlow, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Import Private Spotify Liked Songs Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianSurfaceElevated)
                                .border(1.dp, PurplePrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = PurpleGlow, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Import Private Liked Songs",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Spotify Liked Songs has no share link. Sign in via Spotify Web or import YourLibrary.json / Exportify CSV.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenLikedSongsWeb,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                                ) {
                                    Icon(Icons.Rounded.Public, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Spotify Web", color = TextPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onPickLikedSongsFile,
                                    modifier = Modifier.weight(1f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Rounded.UploadFile, null, tint = PurpleSoft, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("JSON / CSV", color = PurpleBadgeText, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Pasted Spotify Song / Playlist Preview Card
                item {
                    SpotifyLinkPreviewBlock(
                        previewState = spotifyLinkPreviewState,
                        onStartImport = onStartSpotifyImport,
                        onPreviewTrack = onPreviewSpotifyTrack,
                        onDownloadSingleTrack = onDownloadSpotifySingleTrack
                    )
                }

                // Keyword Search Results
                if (onlineSearchState.isSearching) {
                    item { LoadingRow("Searching songs & playlists...") }
                }
                if (!onlineSearchState.error.isNullOrBlank()) {
                    item { ErrorBanner(onlineSearchState.error) }
                }

                val results = onlineSearchState.results
                if (results != null && spotifyLinkPreviewState is SpotifyPreviewState.Idle) {
                    item {
                        CategoryFilterChips(
                            selected = spotifyCategory,
                            onSelect = { spotifyCategory = it }
                        )
                    }
                    onlineResultsItems(
                        scopeKey = "sp",
                        results = results,
                        category = spotifyCategory,
                        downloadedTracks = downloadedTracks,
                        downloadedBySpotifyId = downloadedBySpotifyId,
                        activeDownloadIds = activeDownloadIds,
                        onPlayTrack = onPlayTrack,
                        onPreviewOnlineTrack = onPreviewOnlineTrack,
                        onDownloadOnlineTrack = onDownloadOnlineTrack,
                        onOpenOnlineCollection = onOpenOnlineCollection
                    )
                }
            }

            SearchEngineMode.YOUTUBE -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.verticalGradient(listOf(PurpleDeep.copy(alpha = 0.5f), ObsidianSurface))
                            )
                            .border(1.dp, PurplePrimary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayCircle, null, tint = PurpleGlow)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "YouTube Search & Link Extractor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onSearchEngineModeChange(SearchEngineMode.SPOTIFY) }) {
                                Text("Spotify", color = PurpleSoft, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text(
                            text = "Search any song/playlist OR directly paste a YouTube song or playlist link. Tap a result to watch preview, then download.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleBadgeText.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = youtubeUrlInput,
                            onValueChange = onYouTubeQueryChange,
                            placeholder = { Text("Search YouTube or paste song / playlist URL...", color = TextSecondary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                            trailingIcon = {
                                if (youtubeUrlInput.isNotBlank()) {
                                    IconButton(onClick = onClearYouTubeSearch) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitYouTubeSearchOrLink(youtubeUrlInput) }),
                            modifier = Modifier.fillMaxWidth(),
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
                            Button(
                                onClick = { onSubmitYouTubeSearchOrLink(youtubeUrlInput) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Search / Extract", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    if (clip.isNotBlank()) {
                                        onYouTubeQueryChange(clip)
                                        onSubmitYouTubeSearchOrLink(clip)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste Link", color = PurpleBadgeText)
                            }
                        }
                    }
                }

                // Inline Extracted YouTube Song Preview Card (when a song URL is pasted)
                item {
                    when (youtubeExtractState) {
                        YouTubeExtractUiState.Idle -> Unit
                        YouTubeExtractUiState.Loading -> LoadingRow("Extracting YouTube song & thumbnail...")
                        is YouTubeExtractUiState.Error -> ErrorBanner(youtubeExtractState.message)
                        is YouTubeExtractUiState.SongReady -> {
                            val song = youtubeExtractState.song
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
                                        uri = song.thumbnailUrl,
                                        contentDescription = song.title,
                                        modifier = Modifier.size(72.dp),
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPreviewYouTubeSong(song) },
                                        modifier = Modifier.weight(1f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PurpleGlow.copy(alpha = 0.7f))
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = PurpleGlow)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Preview", color = TextPrimary, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { onDownloadYouTubeSong(song) },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                                    ) {
                                        Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Download", color = TextPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!song.playlistUrl.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { onLoadYouTubePlaylist(song.playlistUrl) },
                                        modifier = Modifier.fillMaxWidth(),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = PurpleSoft)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Load & Download Full Playlist", color = PurpleBadgeText)
                                    }
                                }
                            }
                        }
                    }
                }

                // Keyword YouTube Search Results
                if (youtubeSearchState.isSearching) {
                    item { LoadingRow("Searching YouTube songs & playlists...") }
                }
                if (!youtubeSearchState.error.isNullOrBlank()) {
                    item { ErrorBanner(youtubeSearchState.error) }
                }

                val ytResults = youtubeSearchState.results
                if (ytResults != null) {
                    item {
                        CategoryFilterChips(
                            selected = youtubeCategory,
                            onSelect = { youtubeCategory = it }
                        )
                    }
                    onlineResultsItems(
                        scopeKey = "yt",
                        results = ytResults,
                        category = youtubeCategory,
                        downloadedTracks = downloadedTracks,
                        downloadedBySpotifyId = downloadedBySpotifyId,
                        activeDownloadIds = activeDownloadIds,
                        onPlayTrack = onPlayTrack,
                        onPreviewOnlineTrack = onPreviewOnlineTrack,
                        onDownloadOnlineTrack = onDownloadOnlineTrack,
                        onOpenOnlineCollection = onOpenOnlineCollection
                    )
                }
            }

            SearchEngineMode.LOCAL -> {
                item {
                    OutlinedTextField(
                        value = localSearchQuery,
                        onValueChange = onLocalSearchQueryChange,
                        placeholder = { Text("Songs, artists, or albums on device...", color = TextSecondary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                        trailingIcon = {
                            if (localSearchQuery.isNotBlank()) {
                                IconButton(onClick = { onLocalSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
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

                if (localSearchQuery.isNotBlank() && localSearchResults.isEmpty()) {
                    item {
                        Text(
                            text = "No local or downloaded songs matched \"$localSearchQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(localSearchResults, key = { "sr_${it.trackId}" }) { track ->
                        TrackRow(
                            track = track,
                            isPlaying = track.trackId == currentPlayingTrackId,
                            onClick = { onPlayTrack(track, localSearchResults) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.onlineResultsItems(
    scopeKey: String,
    results: OnlineSearchResults,
    category: OnlineCategory,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeDownloadIds: Set<String>,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPreviewOnlineTrack: (PreviewTrackRequest) -> Unit,
    onDownloadOnlineTrack: (OnlineSearchItem) -> Unit,
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit
) {
    if (category in listOf(OnlineCategory.ALL, OnlineCategory.SONGS) && results.tracks.isNotEmpty()) {
        item {
            Text(
                text = when {
                    scopeKey == "yt" -> "YouTube Songs (Tap to Preview)"
                    results.source == OnlineSearchSource.SPOTIFY_API -> "Spotify Songs"
                    else -> "Songs (Tap to Preview)"
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        itemsIndexed(results.tracks, key = { idx, it -> "${scopeKey}_s_${idx}_${it.id}" }) { _, item ->
            val localMatch = downloadedBySpotifyId[item.id] ?: downloadedBySpotifyId["yt_${item.id}"]
            val isQueued = item.id in activeDownloadIds || "yt_${item.id}" in activeDownloadIds
            OnlineResultRow(
                item = item,
                isDownloaded = localMatch != null,
                isQueued = isQueued,
                onPreview = {
                    if (localMatch != null) {
                        onPlayTrack(localMatch, downloadedTracks)
                    } else {
                        onPreviewOnlineTrack(
                            PreviewTrackRequest(
                                id = item.id,
                                title = item.title,
                                artist = item.subtitle,
                                album = if (item.isSpotifyNative) "Spotify Preview" else "YouTube Preview",
                                coverUrl = item.coverUrl,
                                durationMs = item.durationMs,
                                sourceUrl = item.sourceUrl
                            )
                        )
                    }
                },
                onDownload = { onDownloadOnlineTrack(item) }
            )
        }
    }

    if (category in listOf(OnlineCategory.ALL, OnlineCategory.PLAYLISTS) && results.playlists.isNotEmpty()) {
        item {
            Text(
                text = if (results.source == OnlineSearchSource.SPOTIFY_API) "Spotify Playlists" else "Playlists",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        itemsIndexed(results.playlists, key = { idx, it -> "${scopeKey}_p_${idx}_${it.id}" }) { _, item ->
            OnlineCollectionRow(item = item, onClick = { onOpenOnlineCollection(item) })
        }
    }

    if (category in listOf(OnlineCategory.ALL, OnlineCategory.ALBUMS) && results.albums.isNotEmpty()) {
        item {
            Text(
                text = "Albums",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        itemsIndexed(results.albums, key = { idx, it -> "${scopeKey}_a_${idx}_${it.id}" }) { _, item ->
            OnlineCollectionRow(item = item, onClick = { onOpenOnlineCollection(item) })
        }
    }
}

@Composable
private fun CategoryFilterChips(
    selected: OnlineCategory,
    onSelect: (OnlineCategory) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(OnlineCategory.entries) { cat ->
            val isSelected = selected == cat
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(cat) },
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

@Composable
private fun SpotifyLinkPreviewBlock(
    previewState: SpotifyPreviewState,
    onStartImport: (SpotifyMetadata) -> Unit,
    onPreviewTrack: (SpotifyTrackMeta, String) -> Unit,
    onDownloadSingleTrack: (SpotifyTrackMeta) -> Unit
) {
    when (previewState) {
        SpotifyPreviewState.Idle -> Unit
        SpotifyPreviewState.Loading -> LoadingRow("Extracting Spotify tracklist & artwork...")
        is SpotifyPreviewState.Error -> ErrorBanner(previewState.message)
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
                    OutlinedButton(
                        onClick = { onStartImport(meta) },
                        border = androidx.compose.foundation.BorderStroke(1.dp, PurplePrimary.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = PurpleGlow, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", color = PurpleBadgeText, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                meta.tracks.take(8).forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPreviewTrack(t, meta.title) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${t.index}.", style = MaterialTheme.typography.bodySmall, color = PurpleSoft, modifier = Modifier.width(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${t.artist} • ${t.durationStr}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        IconButton(onClick = { onPreviewTrack(t, meta.title) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = PurpleGlow)
                        }
                        IconButton(onClick = { onDownloadSingleTrack(t) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft)
                        }
                    }
                }
                if (meta.tracks.size > 8) {
                    Text("+ ${meta.tracks.size - 8} more tracks", style = MaterialTheme.typography.bodySmall, color = PurpleSoft)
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

@Composable
private fun LoadingRow(text: String) {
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
        Text(text, color = TextPrimary)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(StatusError.copy(alpha = 0.14f))
            .border(1.dp, StatusError.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Text(message, color = StatusError, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun OnlineResultRow(
    item: OnlineSearchItem,
    isDownloaded: Boolean,
    isQueued: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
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
            isDownloaded -> IconButton(onClick = onPreview) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = PurpleGlow)
            }
            isQueued -> CircularProgressIndicator(
                color = PurpleGlow,
                modifier = Modifier.padding(12.dp).size(20.dp),
                strokeWidth = 2.dp
            )
            else -> {
                IconButton(onClick = onPreview) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = PurpleGlow)
                }
                IconButton(onClick = onDownload) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft)
                }
            }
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
            text = if (item.isSpotifyNative) "SPOTIFY" else "PLAYLIST",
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
    onPreviewSong: (YouTubeExtractResult.SingleSong) -> Unit,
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
                YouTubeExtractUiState.Loading -> LoadingRow("Extracting song audio & thumbnail...")
                is YouTubeExtractUiState.Error -> ErrorBanner(extractState.message)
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewSong(song) },
                                modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleGlow.copy(alpha = 0.7f))
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = PurpleGlow)
                                Spacer(Modifier.width(4.dp))
                                Text("Preview", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onDownloadSong(song) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                                Spacer(Modifier.width(4.dp))
                                Text("Download", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!song.playlistUrl.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onLoadPlaylist(song.playlistUrl) },
                                modifier = Modifier.fillMaxWidth(),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = PurpleSoft)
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
