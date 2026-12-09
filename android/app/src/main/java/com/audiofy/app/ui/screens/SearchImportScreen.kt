package com.audiofy.app.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlaylistAdd
import com.audiofy.app.ui.components.LikeButton
import com.audiofy.app.data.stream.StreamTracks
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
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import com.audiofy.app.data.search.PopularArtist
import com.audiofy.app.data.search.SearchDiscovery
import com.audiofy.app.ui.glass.BubbleAvatar
import com.audiofy.app.ui.glass.GlassCard
import com.audiofy.app.ui.glass.GlassCircleButton
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.glass.GlassSegmented
import com.audiofy.app.ui.glass.ScreenHeader
import com.audiofy.app.ui.glass.SectionHeader
import com.audiofy.app.ui.glass.Segment
import com.audiofy.app.ui.glass.glass
import com.audiofy.app.ui.theme.Aqua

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
    /** Your past searches: their suggestion chips get a history icon. */
    recentSearches: List<String> = emptyList(),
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
    onSearchWordsHeard: (String) -> Unit = {},
    /** Idle-state Trending Searches + Popular Artists (2.0). */
    discovery: SearchDiscovery = SearchDiscovery(),
    onSearchShown: () -> Unit = {},
    /** Heart / add-to-playlist on song results. */
    songActions: SongActions? = null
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

    val focusRequester = remember { FocusRequester() }
    var showAllArtists by rememberSaveable { mutableStateOf(false) }
    val palette = Aqua
    LaunchedEffect(Unit) { onSearchShown() }
    var showLikedImport by remember { mutableStateOf(false) }
    if (showLikedImport) {
        LikedImportSheet(
            onSignIn = { showLikedImport = false; onOpenLikedSongsWeb() },
            onUploadFile = { showLikedImport = false; onPickLikedSongsFile() },
            onDismiss = { showLikedImport = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "search_header") {
            ScreenHeader(title = "Search", subtitle = "Find your favourite music") {
                // Import Spotify liked songs (sign in or upload an export)
                GlassCircleButton(
                    icon = Icons.Rounded.Favorite,
                    contentDescription = "Import Spotify liked songs",
                    onClick = { showLikedImport = true },
                    size = 56.dp
                )
                Spacer(Modifier.width(10.dp))
                // Decorative orb from the mockup; tapping it jumps into the search field
                GlassCircleButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = "Search",
                    onClick = { runCatching { focusRequester.requestFocus() } },
                    size = 56.dp
                )
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SearchModeSelector(selected = searchEngineMode, onSelect = onSearchEngineModeChange)
                Spacer(Modifier.height(14.dp))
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
                    onPaste = onPaste,
                    focusRequester = focusRequester
                )
                val showSuggestions = searchSuggestions.isNotEmpty() &&
                    (searchEngineMode == SearchEngineMode.SPOTIFY || searchEngineMode == SearchEngineMode.YOUTUBE)
                if (showSuggestions) {
                    SearchSuggestionChips(suggestions = searchSuggestions, recent = recentSearches, onClick = onSuggestionClick)
                }
                Text(
                    text = when (searchEngineMode) {
                        SearchEngineMode.SPOTIFY -> "Songs, albums and playlists. Paste a playlist link to import it."
                        SearchEngineMode.YOUTUBE -> "Covers, remixes and live versions. Paste a video or playlist link."
                        SearchEngineMode.FINDER -> "Finds the exact song used in a reel, then gets that same version."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp)
                )
            }
        }

        if (activeDownloads.isNotEmpty()) {
            item(key = "search_downloads") {
                GlassCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    corner = 22.dp,
                    water = 0.16f,
                    seed = 3,
                    onClick = onOpenDownloadsScreen,
                    contentPadding = 14.dp
                ) {
                    CircularProgressIndicator(color = palette.accentGlow, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Downloading ${activeDownloads.size} ${if (activeDownloads.size == 1) "song" else "songs"}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text("View", color = if (palette.isLight) palette.accentSoft else palette.textPrimary, fontWeight = FontWeight.Bold)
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
                // Songs already in your library come first: one tap, no internet needed
                val localMatches = onlineSearchState.localMatches
                if (localMatches.isNotEmpty() && linkIdle) {
                    item(key = "songs_local_header") {
                        Text(
                            "In your library",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).semantics { heading() }
                        )
                    }
                    items(localMatches, key = { "local_${it.trackId}" }) { track ->
                        LocalMatchRow(track = track, onClick = { onPlayTrack(track, localMatches) })
                    }
                }
                val emptyMessage = onlineSearchState.emptyMessage
                when {
                    // Live search: keep the previous results on screen while the next batch loads
                    onlineSearchState.isSearching && results == null -> item(key = "songs_loading") { ResultSkeleton() }
                    !songsError.isNullOrBlank() -> item(key = "songs_error") { ErrorBanner(songsError) }
                    !emptyMessage.isNullOrBlank() && linkIdle -> item(key = "songs_empty") {
                        Text(
                            if (localMatches.isEmpty()) emptyMessage else "Nothing more online for \"${onlineSearchState.query.trim()}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aqua.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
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
                            onOpenOnlineCollection = onOpenOnlineCollection,
                            songActions = songActions
                        )
                    }
                }

                if (results == null && linkIdle && !onlineSearchState.isSearching) {
                    discoveryItems(discovery, onSearch = onSuggestionClick, onSeeAllArtists = { showAllArtists = true })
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
                            onOpenOnlineCollection = onOpenOnlineCollection,
                            songActions = songActions
                        )
                    }
                    youtubeExtractState is YouTubeExtractUiState.Idle && youtubeUrlInput.isBlank() -> {
                        discoveryItems(discovery, onSearch = onSuggestionClick, onSeeAllArtists = { showAllArtists = true })
                        item(key = "yt_empty") {
                            SearchEmptyHint(
                                title = "Find the version you love",
                                body = "Add words like live, slowed or cover to your search, or paste a video link."
                            )
                        }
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
    if (showAllArtists) {
        AllArtistsSheet(
            artists = discovery.artists,
            onSearch = onSuggestionClick,
            onDismiss = { showAllArtists = false }
        )
    }
}

@Composable
private fun SearchModeSelector(
    selected: SearchEngineMode,
    onSelect: (SearchEngineMode) -> Unit
) {
    val modes = SearchEngineMode.selectable
    GlassSegmented(
        segments = modes.map { mode ->
            when (mode) {
                SearchEngineMode.SPOTIFY -> Segment(mode.label, Icons.Outlined.MusicNote, weight = 0.8f)
                SearchEngineMode.YOUTUBE -> Segment(mode.label, Icons.Outlined.SmartDisplay, weight = 1.15f)
                SearchEngineMode.FINDER -> Segment(mode.label, Icons.Rounded.GraphicEq, weight = 1.05f)
            }
        },
        selectedIndex = modes.indexOf(selected),
        onSelect = { onSelect(modes[it]) }
    )
}

@Composable
private fun UnifiedSearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onPaste: (() -> Unit)?,
    focusRequester: FocusRequester
) {
    val palette = Aqua
    val shape = RoundedCornerShape(32.dp)
    val textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, color = palette.textPrimary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .glass(shape, water = 0.26f, seed = 61)
            .clip(shape)
            .padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, style = textStyle, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(palette.accentGlow),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
            )
        }
        when {
            value.isNotBlank() -> IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = palette.textSecondary)
            }
            onPaste != null -> IconButton(onClick = onPaste) {
                Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste link", tint = palette.textPrimary)
            }
        }
    }
}

/** Thin bar while live results refresh, so the list never blanks out between keystrokes. */
@Composable
private fun LiveSearchProgress(visible: Boolean) {
    Box(Modifier.fillMaxWidth().height(2.dp).padding(horizontal = 16.dp)) {
        if (visible) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Aqua.accentGlow,
                trackColor = Aqua.divider
            )
        }
    }
}

/** Type-ahead suggestions under the search field; tapping one searches it straight away. */
@Composable
private fun SearchSuggestionChips(suggestions: List<String>, recent: List<String>, onClick: (String) -> Unit) {
    val recentSet = remember(recent) { recent.mapTo(HashSet()) { it.lowercase() } }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(suggestions, key = { it }) { text ->
            GlassPill(
                text = text,
                onClick = { onClick(text) },
                icon = if (text.lowercase() in recentSet) Icons.Rounded.History else Icons.Rounded.Search,
                height = 38.dp
            )
        }
    }
}

/** "Import Spotify liked songs", opened from the heart button next to the search orb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LikedImportSheet(onSignIn: () -> Unit, onUploadFile: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Aqua.surface) {
        Column(Modifier.padding(bottom = 28.dp)) {
            Text(
                "Import Spotify liked songs",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Text(
                "Sign in to Spotify, or upload the JSON / CSV export of your liked songs.",
                style = MaterialTheme.typography.bodyMedium,
                color = Aqua.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            LikedSongsImportRow(onSignIn = onSignIn, onUploadFile = onUploadFile)
        }
    }
}

@Composable
private fun LikedSongsImportRow(
    onSignIn: () -> Unit,
    onUploadFile: () -> Unit
) {
    val palette = Aqua
    GlassCard(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        corner = 26.dp,
        water = 0.24f,
        seed = 71,
        onClick = onSignIn,
        contentPadding = 12.dp
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.verticalGradient(listOf(palette.pillTop, palette.pillBottom))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = palette.onPill, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Import Spotify liked songs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Sign in, or upload a JSON / CSV export",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
        Spacer(Modifier.width(4.dp))
        GlassPill(text = "Sign in", onClick = onSignIn, selected = true, height = 36.dp)
        IconButton(onClick = onUploadFile, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.UploadFile, contentDescription = "Upload liked songs export file", tint = palette.textPrimary)
        }
    }
}

/** Search idle state: popular artists with photos (by taste). */
@OptIn(ExperimentalLayoutApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.discoveryItems(
    discovery: SearchDiscovery,
    onSearch: (String) -> Unit,
    onSeeAllArtists: () -> Unit
) {
    if (discovery.artists.isNotEmpty()) {
        item(key = "popular_artists") {
            SectionHeader(
                title = "Popular Artists",
                actionLabel = "See all",
                onAction = if (discovery.artists.size > 4) onSeeAllArtists else null
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(discovery.artists, key = { it.name }) { artist ->
                    BubbleAvatar(imageUrl = artist.imageUrl, name = artist.name, onClick = { onSearch(artist.name) })
                }
            }
        }
    }
}

/** "See all" for Popular Artists: every artist as a 3-column grid of bubbles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllArtistsSheet(artists: List<PopularArtist>, onSearch: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Aqua.surface) {
        Text(
            "Popular Artists",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, bottom = 8.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            gridItems(artists, key = { it.name }) { artist ->
                Box(contentAlignment = Alignment.Center) {
                    BubbleAvatar(
                        imageUrl = artist.imageUrl,
                        name = artist.name,
                        onClick = {
                            onDismiss()
                            onSearch(artist.name)
                        },
                        size = 84.dp
                    )
                }
            }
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
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit,
    songActions: SongActions? = null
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
            val asTrack = localMatch ?: StreamTracks.fromOnlineSearchItem(item)
            OnlineResultRow(
                item = item,
                isDownloaded = localMatch != null,
                isQueued = isQueued,
                isLiked = songActions?.isLiked?.invoke(asTrack) == true,
                onToggleLike = songActions?.let { a -> { a.onToggleLike(asTrack) } },
                onAddToPlaylist = songActions?.let { a -> { a.onAddToPlaylist(asTrack) } },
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
    onDownload: () -> Unit,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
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
        // Tap the row to stream it; heart, add-to-playlist and download are optional
        if (onToggleLike != null) LikeButton(isLiked, onToggleLike, size = 22.dp)
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Add to playlist", tint = TextPrimary)
            }
        }
        when {
            isDownloaded -> Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Downloaded",
                tint = PurpleSoft,
                modifier = Modifier.padding(12.dp).size(22.dp)
            )
            isQueued -> CircularProgressIndicator(
                color = PurpleGlow,
                modifier = Modifier.padding(12.dp).size(20.dp),
                strokeWidth = 2.dp
            )
            else -> IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft)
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

/** Heart and add-to-playlist for any song (downloaded or streamed). */
class SongActions(
    val isLiked: (TrackEntity) -> Boolean,
    val onToggleLike: (TrackEntity) -> Unit,
    val onAddToPlaylist: (TrackEntity) -> Unit
)

/** A song already in the library, found by Search: tap plays it from the phone. */
@Composable
private fun LocalMatchRow(track: TrackEntity, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Play ${track.title}", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(uri = track.artworkUri, contentDescription = null, modifier = Modifier.size(48.dp), cornerRadius = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Aqua.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Aqua.accentGlow)
    }
}

