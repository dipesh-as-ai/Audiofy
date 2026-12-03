package com.audiofy.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import com.audiofy.app.data.finder.RankedCandidate
import com.audiofy.app.data.finder.FinderState
import com.audiofy.app.data.finder.FinderResult
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.OnAccent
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
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    /** Type-ahead suggestions for the current Songs / YouTube query (empty when none). */
    searchSuggestions: List<String> = emptyList(),
    onSuggestionClick: (String) -> Unit = {},
    finderInput: String,
    finderState: FinderState,
    onFinderInputChange: (String) -> Unit,
    onFindSong: (String) -> Unit,
    onClearFinder: () -> Unit,
    onPickFinderVideo: () -> Unit,
    onPreviewFinderCandidate: (FinderResult, RankedCandidate) -> Unit,
    onDownloadFinderCandidate: (FinderResult, RankedCandidate) -> Unit,
    onPreviewFinderSuggestion: (com.audiofy.app.data.model.OnlineSearchItem) -> Unit = {},
    onDownloadFinderSuggestion: (com.audiofy.app.data.model.OnlineSearchItem) -> Unit = {},
    onSearchWordsHeard: (String) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var songsCategory by rememberSaveable { mutableStateOf(OnlineCategory.ALL) }
    var videosCategory by rememberSaveable { mutableStateOf(OnlineCategory.ALL) }

    // One field drives every mode; each mode keeps its own query in the ViewModel.
    val query = when (searchEngineMode) {
        SearchEngineMode.SPOTIFY ->
            if (spotifyUrlInput.isNotBlank() && onlineSearchState.query.isBlank()) spotifyUrlInput
            else onlineSearchState.query
        SearchEngineMode.YOUTUBE -> youtubeUrlInput
        SearchEngineMode.FINDER -> finderInput
    }
    val onQueryChange: (String) -> Unit = { text ->
        when (searchEngineMode) {
            SearchEngineMode.SPOTIFY -> {
                onOnlineQueryChange(text)
                onSpotifyUrlChange(text)
            }
            SearchEngineMode.YOUTUBE -> onYouTubeQueryChange(text)
            SearchEngineMode.FINDER -> onFinderInputChange(text)
        }
    }
    val onSubmit: (String) -> Unit = { text ->
        when (searchEngineMode) {
            SearchEngineMode.SPOTIFY -> onPerformOnlineSearch(text)
            SearchEngineMode.YOUTUBE -> onSubmitYouTubeSearchOrLink(text)
            SearchEngineMode.FINDER -> onFindSong(text)
        }
    }
    val onClear: () -> Unit = {
        when (searchEngineMode) {
            SearchEngineMode.SPOTIFY -> {
                onOnlineQueryChange("")
                onSpotifyUrlChange("")
                onClearSpotifyPreview()
            }
            SearchEngineMode.YOUTUBE -> onClearYouTubeSearch()
            SearchEngineMode.FINDER -> onClearFinder()
        }
    }
    val onPaste: () -> Unit = {
        val clip = clipboard.getText()?.text.orEmpty().trim()
        if (clip.isNotBlank()) {
            onQueryChange(clip)
            onSubmit(clip)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "search_header") {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                Text(text = "Search", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(14.dp))
                SearchModeSelector(selected = searchEngineMode, onSelect = onSearchEngineModeChange)
                Spacer(Modifier.height(12.dp))
                UnifiedSearchField(
                    value = query,
                    placeholder = when (searchEngineMode) {
                        SearchEngineMode.SPOTIFY -> "Song, artist or playlist link"
                        SearchEngineMode.YOUTUBE -> "Search YouTube or paste a link"
                        SearchEngineMode.FINDER -> "Paste a Reel or Shorts link"
                    },
                    onValueChange = onQueryChange,
                    onSubmit = { onSubmit(query) },
                    onClear = onClear,
                    onPaste = onPaste
                )
                val showSuggestions = searchSuggestions.isNotEmpty() &&
                    (searchEngineMode == SearchEngineMode.SPOTIFY || searchEngineMode == SearchEngineMode.YOUTUBE)
                if (showSuggestions) {
                    SearchSuggestionChips(suggestions = searchSuggestions, onClick = onSuggestionClick)
                }
                Text(
                    text = when (searchEngineMode) {
                        SearchEngineMode.SPOTIFY -> "Songs, albums and playlists. Paste a playlist link to import it."
                        SearchEngineMode.YOUTUBE -> "Covers, remixes and live versions. Paste a video or playlist link."
                        SearchEngineMode.FINDER -> "Finds the exact song used in a reel, then gets that same version."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
                )
            }
        }

        if (activeDownloads.isNotEmpty()) {
            item(key = "search_downloads") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurpleDeep.copy(alpha = 0.65f))
                        .clickable(onClick = onOpenDownloadsScreen)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Downloading ${activeDownloads.size} ${if (activeDownloads.size == 1) "song" else "songs"}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text("View", color = PurpleSoft, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (searchEngineMode) {
            SearchEngineMode.SPOTIFY -> {
                item(key = "songs_link_preview") {
                    SpotifyLinkPreviewBlock(
                        previewState = spotifyLinkPreviewState,
                        onStartImport = onStartSpotifyImport,
                        onPreviewTrack = onPreviewSpotifyTrack,
                        onDownloadSingleTrack = onDownloadSpotifySingleTrack
                    )
                }

                val results = onlineSearchState.results
                val linkIdle = spotifyLinkPreviewState is SpotifyPreviewState.Idle
                val songsError = onlineSearchState.error
                when {
                    // Live search: keep the previous results on screen while the next batch loads
                    onlineSearchState.isSearching && results == null -> item(key = "songs_loading") { ResultSkeleton() }
                    !songsError.isNullOrBlank() -> item(key = "songs_error") { ErrorBanner(songsError) }
                    results != null && linkIdle -> {
                        item(key = "songs_chips") {
                            CategoryFilterChips(selected = songsCategory, onSelect = { songsCategory = it })
                            LiveSearchProgress(visible = onlineSearchState.isSearching)
                        }
                        onlineResultsItems(
                            scopeKey = "sp",
                            results = results,
                            category = songsCategory,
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

                if (results == null && linkIdle && !onlineSearchState.isSearching) {
                    item(key = "songs_liked_import") {
                        LikedSongsImportRow(
                            onSignIn = onOpenLikedSongsWeb,
                            onUploadFile = onPickLikedSongsFile
                        )
                    }
                }
            }

            SearchEngineMode.YOUTUBE -> {
                item(key = "yt_link_preview") {
                    when (youtubeExtractState) {
                        YouTubeExtractUiState.Idle -> Unit
                        YouTubeExtractUiState.Loading -> LoadingRow("Loading song…")
                        is YouTubeExtractUiState.Error -> ErrorBanner(youtubeExtractState.message)
                        is YouTubeExtractUiState.SongReady -> ExtractedSongCard(
                            song = youtubeExtractState.song,
                            onPreview = onPreviewYouTubeSong,
                            onDownload = onDownloadYouTubeSong,
                            onLoadPlaylist = onLoadYouTubePlaylist,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                val ytResults = youtubeSearchState.results
                val ytError = youtubeSearchState.error
                when {
                    youtubeSearchState.isSearching && ytResults == null -> item(key = "yt_loading") { ResultSkeleton() }
                    !ytError.isNullOrBlank() -> item(key = "yt_error") { ErrorBanner(ytError) }
                    ytResults != null -> {
                        item(key = "yt_chips") {
                            CategoryFilterChips(selected = videosCategory, onSelect = { videosCategory = it })
                            LiveSearchProgress(visible = youtubeSearchState.isSearching)
                        }
                        onlineResultsItems(
                            scopeKey = "yt",
                            results = ytResults,
                            category = videosCategory,
                            downloadedTracks = downloadedTracks,
                            downloadedBySpotifyId = downloadedBySpotifyId,
                            activeDownloadIds = activeDownloadIds,
                            onPlayTrack = onPlayTrack,
                            onPreviewOnlineTrack = onPreviewOnlineTrack,
                            onDownloadOnlineTrack = onDownloadOnlineTrack,
                            onOpenOnlineCollection = onOpenOnlineCollection
                        )
                    }
                    youtubeExtractState is YouTubeExtractUiState.Idle -> item(key = "yt_empty") {
                        SearchEmptyHint(
                            title = "Find the version you love",
                            body = "Add words like live, slowed or cover to your search, or paste a video link."
                        )
                    }
                }
            }

            SearchEngineMode.FINDER -> songFinderItems(
                state = finderState,
                onFind = { onFindSong(finderInput) },
                onPickVideo = onPickFinderVideo,
                onPreview = onPreviewFinderCandidate,
                onDownload = onDownloadFinderCandidate,
                onPreviewSuggestion = onPreviewFinderSuggestion,
                onDownloadSuggestion = onDownloadFinderSuggestion,
                onSearchWords = onSearchWordsHeard
            )
        }
    }
}

@Composable
private fun SearchModeSelector(
    selected: SearchEngineMode,
    onSelect: (SearchEngineMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchEngineMode.selectable.forEach { mode ->
            val active = mode == selected
            val container by animateColorAsState(
                targetValue = if (active) PurplePrimary else ObsidianSurface,
                animationSpec = tween(durationMillis = 220),
                label = "modeContainer"
            )
            val content by animateColorAsState(
                targetValue = if (active) OnAccent else TextSecondary,
                animationSpec = tween(durationMillis = 220),
                label = "modeContent"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(container)
                    .selectable(
                        selected = active,
                        onClick = { onSelect(mode) },
                        role = Role.Tab
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = content,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun UnifiedSearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onPaste: (() -> Unit)?
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PurpleSoft) },
        trailingIcon = {
            when {
                value.isNotBlank() -> IconButton(onClick = onClear) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                }
                onPaste != null -> IconButton(onClick = onPaste) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste link", tint = PurpleSoft)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PurpleGlow,
            unfocusedBorderColor = ObsidianBorder,
            focusedContainerColor = ObsidianSurface,
            unfocusedContainerColor = ObsidianSurface,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = PurpleGlow
        )
    )
}

/** Thin bar while live results refresh, so the list never blanks out between keystrokes. */
@Composable
private fun LiveSearchProgress(visible: Boolean) {
    Box(Modifier.fillMaxWidth().height(2.dp).padding(horizontal = 16.dp)) {
        if (visible) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = PurpleGlow,
                trackColor = ObsidianBorder
            )
        }
    }
}

/** Type-ahead suggestions under the search field; tapping one searches it straight away. */
@Composable
private fun SearchSuggestionChips(suggestions: List<String>, onClick: (String) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(suggestions, key = { it }) { text ->
            SuggestionChip(
                onClick = { onClick(text) },
                label = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PurpleSoft, modifier = Modifier.size(16.dp)) },
                shape = CircleShape,
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = ObsidianSurfaceElevated,
                    labelColor = TextPrimary
                ),
                border = SuggestionChipDefaults.suggestionChipBorder(enabled = true, borderColor = ObsidianBorder)
            )
        }
    }
}

@Composable
private fun LikedSongsImportRow(
    onSignIn: () -> Unit,
    onUploadFile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onSignIn)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PurpleDeep),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = PurpleGlow, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Import Spotify liked songs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Sign in, or upload a JSON / CSV export",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        TextButton(onClick = onSignIn) {
            Text("Sign in", color = PurpleGlow, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onUploadFile) {
            Icon(Icons.Rounded.UploadFile, contentDescription = "Upload liked songs export file", tint = PurpleSoft)
        }
    }
}

@Composable
private fun SearchEmptyHint(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = PurpleSoft.copy(alpha = 0.7f),
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = TextSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ResultSkeleton(rows: Int = 6) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 800), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Column(modifier = Modifier.padding(top = 12.dp)) {
        repeat(rows) { i ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianSurfaceElevated.copy(alpha = alpha))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (i % 2 == 0) 0.7f else 0.55f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianSurfaceElevated.copy(alpha = alpha))
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.4f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianSurfaceElevated.copy(alpha = alpha * 0.8f))
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtractedSongCard(
    song: YouTubeExtractResult.SingleSong,
    onPreview: (YouTubeExtractResult.SingleSong) -> Unit,
    onDownload: (YouTubeExtractResult.SingleSong) -> Unit,
    onLoadPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianSurfaceElevated)
            .border(1.dp, PurplePrimary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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
                Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${song.artist} • ${formatTimeMs(song.durationMs)}", style = MaterialTheme.typography.bodySmall)
                Text(song.formatSummary, style = MaterialTheme.typography.bodySmall, color = PurpleSoft)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onPreview(song) },
                modifier = Modifier.weight(1f),
                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleGlow.copy(alpha = 0.7f))
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = PurpleGlow)
                Spacer(Modifier.width(4.dp))
                Text("Preview", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onDownload(song) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
            ) {
                Icon(Icons.Rounded.Download, null, tint = OnAccent)
                Spacer(Modifier.width(4.dp))
                Text("Download", color = OnAccent, fontWeight = FontWeight.Bold)
            }
        }
        val playlistUrl = song.playlistUrl
        if (!playlistUrl.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onLoadPlaylist(playlistUrl) },
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = PurpleSoft)
                Spacer(Modifier.width(6.dp))
                Text("Download the whole playlist", color = PurpleBadgeText)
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
                text = if (scopeKey == "yt") "Videos" else "Songs",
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
                                album = "Preview",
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
                text = "Playlists",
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
        SpotifyPreviewState.Loading -> LoadingRow("Loading tracklist…")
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
                    Icon(Icons.Rounded.Download, null, tint = OnAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Download all ${meta.tracks.size} songs", color = OnAccent, fontWeight = FontWeight.Bold)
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
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary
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
                Text("Download from a link", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Paste a song, video or playlist link. Audiofy saves the audio with its artwork, or loads the whole playlist.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                placeholder = { Text("https://…", color = TextSecondary) },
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
                    Text("Load song", color = OnAccent, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))

            when (extractState) {
                YouTubeExtractUiState.Idle -> Unit
                YouTubeExtractUiState.Loading -> LoadingRow("Loading song…")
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
                                Icon(Icons.Rounded.Download, null, tint = OnAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Download", color = OnAccent, fontWeight = FontWeight.Bold)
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
                                Text("Download the whole playlist", color = PurpleBadgeText)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
