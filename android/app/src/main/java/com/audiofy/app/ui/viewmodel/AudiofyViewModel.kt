package com.audiofy.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.audiofy.app.data.explore.SpotifyChartsClient
import com.audiofy.app.data.explore.SpotifyWebApiClient
import com.audiofy.app.data.importer.ImportManager
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.importer.YouTubeExtractResult
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.ScannerSettings
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import com.audiofy.app.data.model.ChartTrackItem
import com.audiofy.app.data.model.CuratedPlaylistCard
import com.audiofy.app.data.model.FolderSummary
import com.audiofy.app.data.model.LibraryFilter
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.model.SortOrder
import com.audiofy.app.data.model.SpotifyChartsSnapshot
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.storage.LocalMediaScanner
import com.audiofy.app.data.storage.ScanProgressState
import com.audiofy.app.playback.EqualizerState
import com.audiofy.app.playback.PlaybackController
import com.audiofy.app.playback.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import javax.inject.Inject

sealed interface SpotifyPreviewState {
    data object Idle : SpotifyPreviewState
    data object Loading : SpotifyPreviewState
    data class Ready(val metadata: SpotifyMetadata) : SpotifyPreviewState
    data class Error(val message: String) : SpotifyPreviewState
}

data class ExploreUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val charts: SpotifyChartsSnapshot = SpotifyChartsSnapshot(),
    val curatedPlaylists: List<CuratedPlaylistCard> = SpotifyChartsClient.CURATED_PRESETS
)

data class OnlineSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: OnlineSearchResults? = null,
    val error: String? = null
)

sealed interface YouTubeExtractUiState {
    data object Idle : YouTubeExtractUiState
    data object Loading : YouTubeExtractUiState
    data class SongReady(val song: YouTubeExtractResult.SingleSong) : YouTubeExtractUiState
    data class Error(val message: String) : YouTubeExtractUiState
}

@HiltViewModel
class AudiofyViewModel @Inject constructor(
    private val repository: AudiofyRepository,
    private val localMediaScanner: LocalMediaScanner,
    private val spotifyEmbedClient: SpotifyEmbedClient,
    private val spotifyChartsClient: SpotifyChartsClient,
    private val spotifyWebApiClient: SpotifyWebApiClient,
    private val youtubeAudioResolver: YouTubeAudioResolver,
    private val importManager: ImportManager,
    private val playbackController: PlaybackController,
    private val preferences: AudiofyPreferences
) : ViewModel() {

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages = _uiMessages.asSharedFlow()

    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState
    val equalizerState: StateFlow<EqualizerState> = playbackController.equalizerManager.state
    val scanState: StateFlow<ScanProgressState> = localMediaScanner.scanState
    val scannerSettings: StateFlow<ScannerSettings> = preferences.settings

    val allTracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedTracks: StateFlow<List<TrackEntity>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val localTracks: StateFlow<List<TrackEntity>> = repository.localTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteTracks: StateFlow<List<TrackEntity>> = repository.favoriteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed: StateFlow<List<TrackEntity>> = repository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mostPlayed: StateFlow<List<TrackEntity>> = repository.mostPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistWithCount>> = repository.allPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val importedPlaylists: StateFlow<List<PlaylistWithCount>> = repository.importedPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<AlbumSummary>> = repository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<ArtistSummary>> = repository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<FolderSummary>> = repository.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allDownloadJobs: StateFlow<List<DownloadJobEntity>> = repository.allDownloadJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeDownloadJobs: StateFlow<List<DownloadJobEntity>> = repository.activeDownloadJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.RECENTLY_ADDED)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _spotifyUrlInput = MutableStateFlow("")
    val spotifyUrlInput: StateFlow<String> = _spotifyUrlInput.asStateFlow()

    private val _spotifyPreview = MutableStateFlow<SpotifyPreviewState>(SpotifyPreviewState.Idle)
    val spotifyPreview: StateFlow<SpotifyPreviewState> = _spotifyPreview.asStateFlow()

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _onlineSearchState = MutableStateFlow(OnlineSearchUiState())
    val onlineSearchState: StateFlow<OnlineSearchUiState> = _onlineSearchState.asStateFlow()

    private val _collectionPreview = MutableStateFlow<SpotifyPreviewState>(SpotifyPreviewState.Idle)
    val collectionPreview: StateFlow<SpotifyPreviewState> = _collectionPreview.asStateFlow()

    private val _webExplorerUrl = MutableStateFlow<String?>(null)
    val webExplorerUrl: StateFlow<String?> = _webExplorerUrl.asStateFlow()

    private val _showYouTubeExtractor = MutableStateFlow(false)
    val showYouTubeExtractor: StateFlow<Boolean> = _showYouTubeExtractor.asStateFlow()

    private val _youtubeUrlInput = MutableStateFlow("")
    val youtubeUrlInput: StateFlow<String> = _youtubeUrlInput.asStateFlow()

    private val _youtubeExtractState = MutableStateFlow<YouTubeExtractUiState>(YouTubeExtractUiState.Idle)
    val youtubeExtractState: StateFlow<YouTubeExtractUiState> = _youtubeExtractState.asStateFlow()

    private var exploreLoadedOnce = false

    val filteredSearchTracks: StateFlow<List<TrackEntity>> = combine(
        _searchQuery,
        allTracks
    ) { q, tracks ->
        val trimmed = q.trim()
        if (trimmed.isBlank()) emptyList()
        else tracks.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true) ||
                it.album.contains(trimmed, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onStoragePermissionGranted() {
        localMediaScanner.registerMediaObserver()
        rescanStorage()
    }

    fun rescanStorage() {
        viewModelScope.launch {
            val count = localMediaScanner.scanDeviceStorage()
            _uiMessages.tryEmit("Library synced: $count tracks detected")
        }
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSpotifyUrlInput(url: String) {
        _spotifyUrlInput.value = url
    }

    fun handleIncomingSpotifyShare(sharedText: String) {
        val spotifyToken = SpotifyEmbedClient.extractFirstSpotifyToken(sharedText)
        if (spotifyToken != null) {
            _spotifyUrlInput.value = spotifyToken
            fetchSpotifyPreview(spotifyToken)
            return
        }
        val ytUrl = YouTubeAudioResolver.extractFirstYouTubeUrl(sharedText)
        if (ytUrl != null) {
            openYouTubeExtractor(ytUrl)
        }
    }

    fun fetchSpotifyPreview(url: String = _spotifyUrlInput.value) {
        val target = url.trim()
        if (target.isBlank()) {
            _spotifyPreview.value = SpotifyPreviewState.Error("Paste a Spotify track, album, or playlist link.")
            return
        }
        viewModelScope.launch {
            _spotifyPreview.value = SpotifyPreviewState.Loading
            runCatching {
                spotifyEmbedClient.extractMetadata(target)
            }.onSuccess { meta ->
                _spotifyPreview.value = SpotifyPreviewState.Ready(meta)
            }.onFailure { err ->
                _spotifyPreview.value = SpotifyPreviewState.Error(
                    err.message ?: "Unable to read Spotify metadata."
                )
            }
        }
    }

    fun clearSpotifyPreview() {
        _spotifyPreview.value = SpotifyPreviewState.Idle
    }

    fun startSpotifyImport(metadata: SpotifyMetadata) {
        viewModelScope.launch {
            runCatching {
                importManager.enqueueSpotifyImport(metadata)
            }.onSuccess {
                _spotifyPreview.value = SpotifyPreviewState.Idle
                _spotifyUrlInput.value = ""
                _uiMessages.tryEmit("Importing \"${metadata.title}\" (${metadata.tracks.size} tracks)")
            }.onFailure { err ->
                _uiMessages.tryEmit("Import failed: ${err.message}")
            }
        }
    }

    fun resyncSpotifyPlaylist(spotifyUrl: String) {
        viewModelScope.launch {
            runCatching {
                val meta = spotifyEmbedClient.extractMetadata(spotifyUrl)
                importManager.enqueueSpotifyImport(meta)
                meta
            }.onSuccess { meta ->
                _uiMessages.tryEmit("Syncing ${meta.tracks.size} tracks for \"${meta.title}\"")
            }.onFailure { err ->
                _uiMessages.tryEmit("Sync failed: ${err.message}")
            }
        }
    }

    fun retryDownloadJob(jobId: String) {
        viewModelScope.launch {
            importManager.retryJob(jobId)
        }
    }

    fun retryAllFailedDownloads() {
        viewModelScope.launch {
            importManager.retryAllFailed()
            _uiMessages.tryEmit("Retrying failed downloads...")
        }
    }

    fun clearCompletedDownloads() {
        viewModelScope.launch {
            repository.clearCompletedDownloads()
        }
    }

    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?> =
        repository.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: String): Flow<List<TrackEntity>> =
        repository.observePlaylistTracks(playlistId)

    fun observeTracksForAlbum(albumName: String): Flow<List<TrackEntity>> =
        allTracks.map { list -> list.filter { it.album == albumName } }

    fun observeTracksForArtist(artistName: String): Flow<List<TrackEntity>> =
        allTracks.map { list -> list.filter { it.artist == artistName } }

    fun observeTracksForFolder(folderPath: String): Flow<List<TrackEntity>> =
        allTracks.map { list -> list.filter { it.folderPath == folderPath || it.folderName == folderPath } }

    fun playTrack(track: TrackEntity, queue: List<TrackEntity> = listOf(track)) {
        playbackController.playTrack(track, queue)
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0, shuffle: Boolean = false) {
        playbackController.playQueue(tracks, startIndex, shuffle)
    }

    fun addToQueue(track: TrackEntity) {
        playbackController.addToQueue(track)
        _uiMessages.tryEmit("Added \"${track.title}\" to queue")
    }

    fun playNext(track: TrackEntity) {
        playbackController.playNext(track)
        _uiMessages.tryEmit("Playing \"${track.title}\" next")
    }

    fun skipToQueueIndex(index: Int) = playbackController.skipToQueueIndex(index)
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun setSleepTimer(minutes: Int?) {
        playbackController.setSleepTimer(minutes)
        if (minutes != null) _uiMessages.tryEmit("Sleep timer set for $minutes min")
        else _uiMessages.tryEmit("Sleep timer cancelled")
    }

    fun setEqualizerEnabled(enabled: Boolean) = playbackController.equalizerManager.setEnabled(enabled)
    fun setEqualizerBand(index: Short, levelMb: Short) = playbackController.equalizerManager.setBandLevel(index, levelMb)
    fun useEqualizerPreset(index: Short) = playbackController.equalizerManager.usePreset(index)

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(track.trackId, track.isFavorite)
        }
    }

    fun createPlaylist(name: String, description: String = "", initialTrackId: String? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description)
            if (initialTrackId != null) {
                repository.addTrackToPlaylist(id, initialTrackId)
            }
            _uiMessages.tryEmit("Playlist \"$name\" created")
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: TrackEntity) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.trackId)
            _uiMessages.tryEmit("Added \"${track.title}\" to playlist")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _uiMessages.tryEmit("Playlist deleted")
        }
    }

    fun setMinDurationSeconds(sec: Int) = preferences.setMinDurationSeconds(sec)
    fun setExcludeVoiceClips(exclude: Boolean) = preferences.setExcludeWhatsAppAndRecordings(exclude)
    fun setMaxConcurrentDownloads(workers: Int) = preferences.setMaxConcurrentDownloads(workers)
    fun setSpotifyCredentials(clientId: String, clientSecret: String) {
        preferences.setSpotifyCredentials(clientId, clientSecret)
        _uiMessages.tryEmit(
            if (clientId.isNotBlank() && clientSecret.isNotBlank()) "Spotify Search API credentials saved"
            else "Spotify API credentials cleared"
        )
    }

    fun loadExplore(forceRefresh: Boolean = false) {
        if (exploreLoadedOnce && !forceRefresh && _exploreState.value.charts.topTracks.isNotEmpty()) return
        exploreLoadedOnce = true
        viewModelScope.launch {
            _exploreState.value = _exploreState.value.copy(isLoading = true, error = null)
            val chartsDeferred = async { runCatching { spotifyChartsClient.fetchGlobalCharts() } }
            val curatedDeferred = async { runCatching { spotifyChartsClient.fetchCuratedPlaylists() } }

            val chartsRes = chartsDeferred.await()
            val curatedRes = curatedDeferred.await()

            _exploreState.value = ExploreUiState(
                isLoading = false,
                error = chartsRes.exceptionOrNull()?.message,
                charts = chartsRes.getOrDefault(_exploreState.value.charts),
                curatedPlaylists = curatedRes.getOrDefault(_exploreState.value.curatedPlaylists)
            )
        }
    }

    fun updateOnlineQuery(query: String) {
        _onlineSearchState.value = _onlineSearchState.value.copy(query = query)
    }

    fun performOnlineSearch(rawQuery: String = _onlineSearchState.value.query) {
        val query = rawQuery.trim()
        if (query.isBlank()) return

        if (SpotifyEmbedClient.isSpotifyUrl(query)) {
            _spotifyUrlInput.value = query
            openCollectionPreview(query, isSpotify = true)
            return
        }
        if (YouTubeAudioResolver.isYouTubeUrl(query)) {
            openYouTubeExtractor(query)
            return
        }

        viewModelScope.launch {
            _onlineSearchState.value = _onlineSearchState.value.copy(
                query = query,
                isSearching = true,
                error = null
            )
            val cfg = preferences.settings.value
            val result = runCatching {
                if (cfg.hasSpotifyApiCredentials) {
                    runCatching {
                        spotifyWebApiClient.search(query, cfg.spotifyClientId, cfg.spotifyClientSecret)
                    }.getOrElse {
                        withContext(Dispatchers.IO) { youtubeAudioResolver.searchOnlineCatalog(query) }
                    }
                } else {
                    withContext(Dispatchers.IO) { youtubeAudioResolver.searchOnlineCatalog(query) }
                }
            }

            result.onSuccess { res ->
                _onlineSearchState.value = _onlineSearchState.value.copy(
                    isSearching = false,
                    results = res,
                    error = if (res.tracks.isEmpty() && res.playlists.isEmpty() && res.albums.isEmpty()) {
                        "No results found for \"$query\"."
                    } else null
                )
            }.onFailure { err ->
                _onlineSearchState.value = _onlineSearchState.value.copy(
                    isSearching = false,
                    error = err.message ?: "Search failed"
                )
            }
        }
    }

    fun openCollectionPreview(url: String, isSpotify: Boolean = true) {
        viewModelScope.launch {
            _collectionPreview.value = SpotifyPreviewState.Loading
            runCatching {
                if (isSpotify) {
                    spotifyEmbedClient.extractMetadata(url)
                } else {
                    withContext(Dispatchers.IO) {
                        youtubeAudioResolver.extractCatalogPlaylistMetadata(url)
                    }
                }
            }.onSuccess { meta ->
                _collectionPreview.value = SpotifyPreviewState.Ready(meta)
            }.onFailure { err ->
                _collectionPreview.value = SpotifyPreviewState.Error(
                    err.message ?: "Could not load playlist/album tracks."
                )
            }
        }
    }

    fun dismissCollectionPreview() {
        _collectionPreview.value = SpotifyPreviewState.Idle
    }

    fun importFromCollectionPreview(metadata: SpotifyMetadata) {
        _collectionPreview.value = SpotifyPreviewState.Idle
        startSpotifyImport(metadata)
    }

    fun downloadChartTrack(item: ChartTrackItem) {
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = item.title,
                artist = item.artist,
                trackId = item.trackId,
                durationMs = 0L,
                coverUrl = item.coverUrl,
                sourceUrl = item.spotifyUrl
            )
            _uiMessages.tryEmit("Downloading \"${item.title}\"...")
        }
    }

    fun downloadOnlineTrack(item: OnlineSearchItem) {
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = item.title,
                artist = item.subtitle,
                trackId = item.id,
                durationMs = item.durationMs,
                coverUrl = item.coverUrl,
                sourceUrl = item.sourceUrl
            )
            _uiMessages.tryEmit("Downloading \"${item.title}\"...")
        }
    }

    fun downloadPreviewSingleTrack(track: com.audiofy.app.data.model.SpotifyTrackMeta) {
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = track.title,
                artist = track.artist,
                trackId = track.trackId,
                durationMs = track.durationMs,
                coverUrl = track.coverUrl,
                sourceUrl = track.trackUrl.ifBlank { track.uri }
            )
            _uiMessages.tryEmit("Downloading \"${track.title}\"...")
        }
    }

    fun openSpotifyWebExplorer(searchQuery: String? = null) {
        val url = if (!searchQuery.isNullOrBlank()) {
            val encoded = URLEncoder.encode(searchQuery.trim(), "UTF-8")
            "https://open.spotify.com/search/$encoded"
        } else {
            "https://open.spotify.com/"
        }
        _webExplorerUrl.value = url
    }

    fun closeSpotifyWebExplorer() {
        _webExplorerUrl.value = null
    }

    fun importFromWebExplorer(url: String) {
        _webExplorerUrl.value = null
        openCollectionPreview(url, isSpotify = true)
    }

    fun openYouTubeExtractor(prefillUrl: String = "") {
        _showYouTubeExtractor.value = true
        if (prefillUrl.isNotBlank()) {
            _youtubeUrlInput.value = prefillUrl
            extractYouTubeLink(prefillUrl)
        }
    }

    fun closeYouTubeExtractor() {
        _showYouTubeExtractor.value = false
        _youtubeExtractState.value = YouTubeExtractUiState.Idle
    }

    fun updateYouTubeUrlInput(url: String) {
        _youtubeUrlInput.value = url
    }

    fun extractYouTubeLink(rawInput: String = _youtubeUrlInput.value) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            _youtubeExtractState.value = YouTubeExtractUiState.Error("Paste a YouTube song or playlist URL.")
            return
        }
        viewModelScope.launch {
            _youtubeExtractState.value = YouTubeExtractUiState.Loading
            runCatching {
                withContext(Dispatchers.IO) {
                    youtubeAudioResolver.extractYouTubeSongOrPlaylist(trimmed)
                }
            }.onSuccess { result ->
                when (result) {
                    is YouTubeExtractResult.SingleSong -> {
                        _youtubeExtractState.value = YouTubeExtractUiState.SongReady(result)
                    }
                    is YouTubeExtractResult.Playlist -> {
                        _showYouTubeExtractor.value = false
                        _youtubeExtractState.value = YouTubeExtractUiState.Idle
                        _collectionPreview.value = SpotifyPreviewState.Ready(result.metadata)
                    }
                }
            }.onFailure { err ->
                _youtubeExtractState.value = YouTubeExtractUiState.Error(
                    err.message ?: "Failed to extract YouTube audio."
                )
            }
        }
    }

    fun downloadExtractedYouTubeSong(song: YouTubeExtractResult.SingleSong) {
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = song.title,
                artist = song.artist,
                trackId = song.trackId,
                durationMs = song.durationMs,
                coverUrl = song.thumbnailUrl,
                sourceUrl = song.watchUrl
            )
            _showYouTubeExtractor.value = false
            _youtubeExtractState.value = YouTubeExtractUiState.Idle
            _uiMessages.tryEmit("Downloading \"${song.title}\"...")
        }
    }

    fun loadPlaylistFromYouTubeSong(playlistUrl: String) {
        _showYouTubeExtractor.value = false
        _youtubeExtractState.value = YouTubeExtractUiState.Idle
        openCollectionPreview(playlistUrl, isSpotify = false)
    }

    fun sortTracks(tracks: List<TrackEntity>, order: SortOrder): List<TrackEntity> = when (order) {
        SortOrder.RECENTLY_ADDED -> tracks.sortedByDescending { it.dateAdded }
        SortOrder.TITLE_ASC -> tracks.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST_ASC -> tracks.sortedBy { it.artist.lowercase() }
        SortOrder.MOST_PLAYED -> tracks.sortedByDescending { it.playCount }
        SortOrder.DURATION_DESC -> tracks.sortedByDescending { it.durationMs }
    }
}
