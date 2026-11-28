package com.audiofy.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.audiofy.app.data.importer.ImportManager
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.ScannerSettings
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import com.audiofy.app.data.model.FolderSummary
import com.audiofy.app.data.model.LibraryFilter
import com.audiofy.app.data.model.SortOrder
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.storage.LocalMediaScanner
import com.audiofy.app.data.storage.ScanProgressState
import com.audiofy.app.playback.EqualizerState
import com.audiofy.app.playback.PlaybackController
import com.audiofy.app.playback.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

sealed interface SpotifyPreviewState {
    data object Idle : SpotifyPreviewState
    data object Loading : SpotifyPreviewState
    data class Ready(val metadata: SpotifyMetadata) : SpotifyPreviewState
    data class Error(val message: String) : SpotifyPreviewState
}

@HiltViewModel
class AudiofyViewModel @Inject constructor(
    private val repository: AudiofyRepository,
    private val localMediaScanner: LocalMediaScanner,
    private val spotifyEmbedClient: SpotifyEmbedClient,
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
        val extracted = SpotifyEmbedClient.extractFirstSpotifyToken(sharedText) ?: return
        _spotifyUrlInput.value = extracted
        fetchSpotifyPreview(extracted)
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

    fun sortTracks(tracks: List<TrackEntity>, order: SortOrder): List<TrackEntity> = when (order) {
        SortOrder.RECENTLY_ADDED -> tracks.sortedByDescending { it.dateAdded }
        SortOrder.TITLE_ASC -> tracks.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST_ASC -> tracks.sortedBy { it.artist.lowercase() }
        SortOrder.MOST_PLAYED -> tracks.sortedByDescending { it.playCount }
        SortOrder.DURATION_DESC -> tracks.sortedByDescending { it.durationMs }
    }
}
