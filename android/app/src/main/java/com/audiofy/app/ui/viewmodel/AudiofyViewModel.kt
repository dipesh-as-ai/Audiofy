package com.audiofy.app.ui.viewmodel

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.audiofy.app.data.search.SmartSearch
import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.data.taste.MusicTaste
import com.audiofy.app.data.recs.CategoryFeedRepository
import com.audiofy.app.data.recs.CategoryFeedState
import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.NowPlayingRecs
import com.audiofy.app.data.recs.NowPlayingRecsRepository
import com.audiofy.app.data.recs.RecommendationRepository
import com.audiofy.app.data.recs.ExploreFeedRepository
import com.audiofy.app.data.recs.ExploreFeed
import com.audiofy.app.data.recs.RowFeed
import com.audiofy.app.data.recs.RowFeedRepository
import com.audiofy.app.data.recs.RecommendationsState
import com.audiofy.app.data.search.SearchDiscovery
import com.audiofy.app.data.search.SearchDiscoveryRepository
import com.audiofy.app.data.explore.SpotifyChartsClient
import com.audiofy.app.data.importer.ImportManager
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.importer.SpotifyExportFileParser
import dagger.hilt.android.qualifiers.ApplicationContext
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.share.SharedCollection
import com.audiofy.app.data.finder.FinderNoMatch
import com.audiofy.app.data.finder.FinderOutcome
import com.audiofy.app.data.finder.FinderResult
import com.audiofy.app.data.finder.FinderState
import com.audiofy.app.data.finder.RankedCandidate
import com.audiofy.app.data.finder.SongFinder
import com.audiofy.app.data.share.SharedSong
import com.audiofy.app.data.share.ShareLinkCodec
import com.audiofy.app.BuildConfig
import com.audiofy.app.data.feedback.CrashReporter
import com.audiofy.app.data.feedback.FeedbackClient
import com.audiofy.app.data.feedback.FeedbackReport
import com.audiofy.app.data.feedback.FeedbackResult
import com.audiofy.app.data.feedback.FeedbackType
import com.audiofy.app.data.feedback.ReviewPromptPolicy
import com.audiofy.app.data.update.AvailableUpdate
import com.audiofy.app.data.update.UpdateChecker
import com.audiofy.app.data.update.UpdateInstaller
import com.audiofy.app.data.update.UpdateState
import com.audiofy.app.data.importer.YouTubeExtractResult
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.ScannerSettings
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.lyrics.LyricsClient
import com.audiofy.app.data.lyrics.LyricsPayload
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import com.audiofy.app.data.model.ChartTrackItem
import com.audiofy.app.data.model.CuratedPlaylistCard
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.model.FolderSummary
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.repository.LikedMatch
import com.audiofy.app.data.model.SortOrder
import com.audiofy.app.data.model.SpotifyChartsSnapshot
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.storage.LocalMediaScanner
import com.audiofy.app.data.storage.MediaDeleteHelper
import com.audiofy.app.data.storage.ScanProgressState
import com.audiofy.app.playback.EqualizerState
import com.audiofy.app.playback.PlaybackController
import com.audiofy.app.playback.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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

/** Charts + featured playlists: Explore's cold-start content (personal rows come from RecommendationsState). */
@Immutable
data class ExploreUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val charts: SpotifyChartsSnapshot = SpotifyChartsSnapshot(),
    val curatedPlaylists: List<CuratedPlaylistCard> = SpotifyChartsClient.CURATED_PRESETS
)

@Immutable
data class OnlineSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: OnlineSearchResults? = null,
    /** Something went wrong (shown in red with the reason). */
    val error: String? = null,
    /** Nothing found: not an error, shown as a plain note. */
    val emptyMessage: String? = null,
    /** Songs already on the phone / in the library that match (shown first). */
    val localMatches: List<TrackEntity> = emptyList()
)

@Immutable
data class LyricsUiState(
    val isLoading: Boolean = false,
    val payload: LyricsPayload? = null
)

/** Search tab modes. On-device search lives inside every playlist / "All songs" (live find box). */
enum class SearchEngineMode(val label: String) {
    SPOTIFY("Songs"),
    YOUTUBE("YouTube search"),
    FINDER("Song finder");

    companion object {
        val selectable = entries.toList()
    }
}

sealed interface YouTubeExtractUiState {
    data object Idle : YouTubeExtractUiState
    data object Loading : YouTubeExtractUiState
    data class SongReady(val song: YouTubeExtractResult.SingleSong) : YouTubeExtractUiState
    data class Error(val message: String) : YouTubeExtractUiState
}

@HiltViewModel
class AudiofyViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: AudiofyRepository,
    private val localMediaScanner: LocalMediaScanner,
    private val mediaDeleteHelper: MediaDeleteHelper,
    private val spotifyEmbedClient: SpotifyEmbedClient,
    private val spotifyExportFileParser: SpotifyExportFileParser,
    private val spotifyChartsClient: SpotifyChartsClient,
    private val recommendationRepository: RecommendationRepository,
    private val youtubeAudioResolver: YouTubeAudioResolver,
    private val lyricsClient: LyricsClient,
    private val importManager: ImportManager,
    private val playbackController: PlaybackController,
    private val preferences: AudiofyPreferences,
    private val feedbackClient: FeedbackClient,
    private val updateChecker: UpdateChecker,
    private val updateInstaller: UpdateInstaller,
    private val songFinder: SongFinder,
    private val searchDiscoveryRepository: SearchDiscoveryRepository,
    private val exploreFeedRepository: ExploreFeedRepository,
    private val rowFeedRepository: RowFeedRepository,
    private val nowPlayingRecsRepository: NowPlayingRecsRepository,
    private val categoryFeedRepository: CategoryFeedRepository,
    private val smartSearch: SmartSearch,
    private val libraryBackup: com.audiofy.app.data.backup.LibraryBackupManager
) : ViewModel() {

    // ---- Song finder (identify the exact song used in a reel / Short / saved video) ----
    private val _finderInput = MutableStateFlow("")
    val finderInput: StateFlow<String> = _finderInput.asStateFlow()
    private val _finderState = MutableStateFlow<FinderState>(FinderState.Idle)
    val finderState: StateFlow<FinderState> = _finderState.asStateFlow()
    private var finderJob: kotlinx.coroutines.Job? = null

    fun updateFinderInput(text: String) { _finderInput.value = text }

    fun clearFinder() {
        finderJob?.cancel()
        _finderInput.value = ""
        _finderState.value = FinderState.Idle
    }

    fun findSongFromLink(text: String = _finderInput.value) {
        val input = text.trim()
        if (input.isBlank()) {
            _finderState.value = FinderState.Failed("Paste a YouTube Short or Instagram reel link first.")
            return
        }
        _finderInput.value = input
        runFinder { onStage -> songFinder.findFromLink(input, onStage) }
    }

    fun findSongFromVideo(uri: android.net.Uri) {
        _searchEngineMode.value = SearchEngineMode.FINDER
        runFinder { onStage -> songFinder.findFromVideo(uri, onStage) }
    }

    private fun runFinder(block: suspend ((String) -> Unit) -> FinderOutcome) {
        finderJob?.cancel()
        finderJob = viewModelScope.launch {
            val job = coroutineContext[kotlinx.coroutines.Job]
            _finderState.value = FinderState.Working("Starting…")
            _finderState.value = try {
                // Blocking network work can return after this job was cancelled (Clear / a newer find):
                // only the live job may report progress, or it would overwrite the newer state.
                when (val outcome = block { stage ->
                    if (job?.isActive == true) _finderState.value = FinderState.Working(stage)
                }) {
                    is FinderResult -> FinderState.Found(outcome)
                    is FinderNoMatch -> FinderState.NoMatch(outcome)
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: SongFinder.FinderException) {
                FinderState.Failed(e.message ?: SongFinder.NO_MATCH)
            } catch (e: Exception) {
                FinderState.Failed("Something went wrong while finding the song. Check your connection and try again.")
            }
        }
    }

    /** Uses the identified title/artist/cover (clean metadata) with the matched YouTube audio. */
    private fun finderItem(result: FinderResult, cand: RankedCandidate) = cand.item.copy(
        title = result.song.title,
        subtitle = result.song.artist.ifBlank { cand.item.subtitle },
        coverUrl = result.song.coverUrl.ifBlank { cand.item.coverUrl }
    )

    fun previewFinderCandidate(result: FinderResult, cand: RankedCandidate) {
        val item = finderItem(result, cand)
        previewOnlineSong(
            PreviewTrackRequest(
                id = item.id, title = item.title, artist = item.subtitle, album = result.song.album.ifBlank { "Preview" },
                coverUrl = item.coverUrl, durationMs = item.durationMs, sourceUrl = item.sourceUrl
            )
        )
    }

    fun downloadFinderCandidate(result: FinderResult, cand: RankedCandidate) = downloadOnlineTrack(finderItem(result, cand))

    /** "Possible songs from the caption" (not verified): play / save them as they are. */
    fun previewFinderSuggestion(item: OnlineSearchItem) {
        previewOnlineSong(
            PreviewTrackRequest(
                id = item.id, title = item.title, artist = item.subtitle, album = "Preview",
                coverUrl = item.coverUrl, durationMs = item.durationMs, sourceUrl = item.sourceUrl
            )
        )
    }

    fun downloadFinderSuggestion(item: OnlineSearchItem) = downloadOnlineTrack(item)

    /** "Type words you heard": hands the words to YouTube search. */
    fun searchWordsHeard(words: String) {
        val query = words.trim()
        if (query.isBlank()) return
        _searchEngineMode.value = SearchEngineMode.YOUTUBE
        _youtubeUrlInput.value = query
        submitYouTubeSearchOrLink(query)
    }


    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages = _uiMessages.asSharedFlow()

    // ---- Growth: feedback, crash reports, update check, review prompt ----
    /** Links the UI should open in the browser (fallback feedback page, update download, …). */
    private val _openUrl = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val openUrl = _openUrl.asSharedFlow()

    private val _availableUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val availableUpdate: StateFlow<AvailableUpdate?> = _availableUpdate.asStateFlow()

    private val _pendingCrash = MutableStateFlow(CrashReporter.pending(appContext))
    val pendingCrash: StateFlow<String?> = _pendingCrash.asStateFlow()

    private val _showReviewPrompt = MutableStateFlow(false)
    val showReviewPrompt: StateFlow<Boolean> = _showReviewPrompt.asStateFlow()

    private val _feedbackSending = MutableStateFlow(false)
    val feedbackSending: StateFlow<Boolean> = _feedbackSending.asStateFlow()

    private val _pendingMediaDeleteRequest = MutableStateFlow<Pair<IntentSender, List<TrackEntity>>?>(null)
    val pendingMediaDeleteRequest: StateFlow<Pair<IntentSender, List<TrackEntity>>?> =
        _pendingMediaDeleteRequest.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState
    val playbackPositionMs: StateFlow<Long> = playbackController.positionMs
    val playbackDurationMs: StateFlow<Long> = playbackController.durationMs
    val equalizerState: StateFlow<EqualizerState> = playbackController.equalizerManager.state
    val scanState: StateFlow<ScanProgressState> = localMediaScanner.scanState
    val scannerSettings: StateFlow<ScannerSettings> = preferences.settings

    val allTracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedTracks: StateFlow<List<TrackEntity>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val localTracks: StateFlow<List<TrackEntity>> = repository.localTracks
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


    private val _sortOrder = MutableStateFlow(SortOrder.RECENTLY_ADDED)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    /** Type-ahead chips for the Songs / YouTube field. */
    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    // Live search: each keystroke cancels the previous (debounced) search, so an older, slower
    // response can never overwrite newer results. Small per-mode caches make backspacing instant.
    private var songsSearchJob: Job? = null
    private var youtubeSearchJob: Job? = null
    private var suggestionJob: Job? = null
    private val songsSearchCache = android.util.LruCache<String, OnlineSearchResults>(30)
    private val youtubeSearchCache = android.util.LruCache<String, OnlineSearchResults>(30)

    private val _spotifyUrlInput = MutableStateFlow("")
    val spotifyUrlInput: StateFlow<String> = _spotifyUrlInput.asStateFlow()

    private val _spotifyPreview = MutableStateFlow<SpotifyPreviewState>(SpotifyPreviewState.Idle)
    val spotifyPreview: StateFlow<SpotifyPreviewState> = _spotifyPreview.asStateFlow()

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _onlineSearchState = MutableStateFlow(OnlineSearchUiState())
    val onlineSearchState: StateFlow<OnlineSearchUiState> = _onlineSearchState.asStateFlow()

    private val _searchEngineMode = MutableStateFlow(SearchEngineMode.SPOTIFY)
    val searchEngineMode: StateFlow<SearchEngineMode> = _searchEngineMode.asStateFlow()

    private val _youtubeSearchState = MutableStateFlow(OnlineSearchUiState())
    val youtubeSearchState: StateFlow<OnlineSearchUiState> = _youtubeSearchState.asStateFlow()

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

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private var exploreLoadedOnce = false
    private var previewResolveJob: Job? = null

    val sortedAllTracks: StateFlow<List<TrackEntity>> = combine(allTracks, _sortOrder) { list, order ->
        sortTracks(list, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortedDownloadedTracks: StateFlow<List<TrackEntity>> = combine(downloadedTracks, _sortOrder) { list, order ->
        sortTracks(list, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortedLocalTracks: StateFlow<List<TrackEntity>> = combine(localTracks, _sortOrder) { list, order ->
        sortTracks(list, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedBySpotifyId: StateFlow<Map<String, TrackEntity>> = downloadedTracks
        .map { list -> list.mapNotNull { t -> t.spotifyTrackId?.let { id -> id to t } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val activeDownloadIds: StateFlow<Set<String>> = activeDownloadJobs
        .map { list -> list.map { it.spotifyTrackId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init {
        // Automatically fetch synced lyrics whenever active track changes
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { a, b -> a?.trackId == b?.trackId && a?.title == b?.title }
                .collect { track ->
                    if (track == null) {
                        _lyricsState.value = LyricsUiState()
                    } else {
                        preferences.incrementSongsPlayed()
                        refreshReviewPrompt()
                        loadLyrics(track, forceRefresh = false)
                    }
                }
        }
        viewModelScope.launch {
            playbackController.messages.collect { _uiMessages.tryEmit(it) }
        }
        viewModelScope.launch {
            // A streamed song that got downloaded: its playlist entries switch to the file
            repository.allTracks
                .map { it.size }
                .distinctUntilChanged()
                .collect { runCatching { repository.reconcileDownloadedStreams() } }
        }
        viewModelScope.launch {
            repository.allTracks.collect { allTracksSnapshot = it }
        }
    }

    init {
        recommendationRepository.start()
        updateInstaller.cleanUp() // remove any APK left over from a finished update
        preferences.firstOpenAt // records the first launch date for the review prompt
        refreshReviewPrompt()
        if (System.currentTimeMillis() - preferences.lastUpdateCheckAt > UPDATE_CHECK_INTERVAL_MS) {
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        viewModelScope.launch {
            val update = updateChecker.check()
            preferences.lastUpdateCheckAt = System.currentTimeMillis()
            when {
                update == null -> if (manual) _uiMessages.tryEmit("You're on the latest version (${BuildConfig.VERSION_NAME})")
                manual || update.version != preferences.dismissedUpdateVersion -> _availableUpdate.value = update
            }
        }
    }

    val updateState: StateFlow<UpdateState> = updateInstaller.state

    /** Downloads, verifies and installs the update inside the app. */
    fun startUpdate() {
        val update = _availableUpdate.value ?: return
        viewModelScope.launch { updateInstaller.downloadAndInstall(update) }
    }

    /** Opens Android's "Install unknown apps" switch for Audiofy (needed once). */
    fun openInstallPermissionSettings() {
        updateInstaller.reset()
        runCatching { appContext.startActivity(updateInstaller.permissionSettingsIntent()) }
    }

    fun clearUpdateError() = updateInstaller.reset()

    /** Downloads the update in the browser instead: no extra permission for Audiofy. */
    fun updateViaBrowser() {
        updateInstaller.reset()
        _availableUpdate.value?.let { _openUrl.tryEmit(it.downloadUrl) }
    }

    fun dismissUpdate() {
        _availableUpdate.value?.let { preferences.dismissedUpdateVersion = it.version }
        _availableUpdate.value = null
    }

    fun sendFeedback(report: FeedbackReport, onSent: () -> Unit = {}) {
        if (_feedbackSending.value) return
        viewModelScope.launch {
            _feedbackSending.value = true
            val result = feedbackClient.send(report.copy(themeId = preferences.themeId.value))
            _feedbackSending.value = false
            if (report.type == FeedbackType.REVIEW) {
                preferences.markReviewed()
                _showReviewPrompt.value = false
            }
            when (result) {
                FeedbackResult.Sent -> _uiMessages.tryEmit("Thanks! Your feedback was sent.")
                is FeedbackResult.OpenInBrowser -> _openUrl.tryEmit(result.url)
            }
            onSent()
        }
    }

    fun sendCrashReport(note: String) {
        val log = _pendingCrash.value ?: return
        CrashReporter.clear(appContext)
        _pendingCrash.value = null
        sendFeedback(FeedbackReport(type = FeedbackType.CRASH, message = note, crashLog = log))
    }

    fun discardCrashReport() {
        CrashReporter.clear(appContext)
        _pendingCrash.value = null
    }

    fun dismissReviewPrompt() {
        preferences.dismissReviewPrompt()
        _showReviewPrompt.value = false
    }

    private fun refreshReviewPrompt() {
        _showReviewPrompt.value = ReviewPromptPolicy.shouldShow(
            firstOpenAt = preferences.firstOpenAt,
            now = System.currentTimeMillis(),
            songsPlayed = preferences.songsPlayed,
            dismissals = preferences.reviewDismissals,
            lastDismissedAt = preferences.reviewLastDismissedAt,
            alreadyReviewed = preferences.hasReviewed
        )
    }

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

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun updateSpotifyUrlInput(url: String) {
        _spotifyUrlInput.value = url
    }

    fun handleIncomingSpotifyShare(sharedText: String) {
        ShareLinkCodec.extractLink(sharedText)?.let { link ->
            openSharedLink(link)
            return
        }
        // Reels and Shorts go to Song finder: the user wants the song *in* the clip
        val clip = Regex("""https?://\S+""").find(sharedText)?.value
        if (clip != null && (clip.contains("/shorts/") || (clip.contains("instagram.com") && songFinder.isSupportedLink(clip)))) {
            _searchEngineMode.value = SearchEngineMode.FINDER
            findSongFromLink(clip)
            return
        }
        val spotifyToken = SpotifyEmbedClient.extractFirstSpotifyToken(sharedText)
        if (spotifyToken != null) {
            _searchEngineMode.value = SearchEngineMode.SPOTIFY
            _spotifyUrlInput.value = spotifyToken
            fetchSpotifyPreview(spotifyToken)
            return
        }
        val ytUrl = YouTubeAudioResolver.extractFirstYouTubeUrl(sharedText)
        if (ytUrl != null) {
            _searchEngineMode.value = SearchEngineMode.YOUTUBE
            _youtubeUrlInput.value = ytUrl
            submitYouTubeSearchOrLink(ytUrl)
        }
    }

    fun setSearchEngineMode(mode: SearchEngineMode) {
        _searchEngineMode.value = mode
        clearSuggestions()
    }

    // ---- Share links (playlists and songs) ----
    /** Text to hand to Android's share sheet. */
    private val _shareText = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val shareText = _shareText.asSharedFlow()

    /** Shows a shared playlist/song in the Search tab's preview, ready for "Download all". */
    fun openSharedLink(link: String) {
        val collection = ShareLinkCodec.decode(link)
        _searchEngineMode.value = SearchEngineMode.SPOTIFY
        _spotifyPreview.value = if (collection != null) {
            SpotifyPreviewState.Ready(ShareLinkCodec.toMetadata(collection, link))
        } else {
            SpotifyPreviewState.Error("This share link looks broken. Ask your friend to share it again.")
        }
    }

    fun sharePlaylist(playlistId: String) {
        viewModelScope.launch {
            val playlist = repository.observePlaylist(playlistId).first()
            val tracks = repository.observePlaylistTracks(playlistId).first()
            if (tracks.isEmpty()) {
                _uiMessages.tryEmit("Add some songs before sharing this playlist")
                return@launch
            }
            val name = playlist?.name ?: "My playlist"
            val link = ShareLinkCodec.encode(
                SharedCollection(isPlaylist = true, name = name, songs = tracks.map { it.toSharedSong() })
            )
            if (tracks.size > ShareLinkCodec.MAX_SONGS) {
                _uiMessages.tryEmit("Shared the first ${ShareLinkCodec.MAX_SONGS} songs")
            }
            val count = minOf(tracks.size, ShareLinkCodec.MAX_SONGS)
            _shareText.tryEmit("🎧 \"$name\" · $count song${if (count == 1) "" else "s"}. Open it in Audiofy: $link")
        }
    }

    fun shareTrack(track: TrackEntity) {
        val link = ShareLinkCodec.encode(
            SharedCollection(isPlaylist = false, name = track.title, songs = listOf(track.toSharedSong()))
        )
        _shareText.tryEmit("🎧 ${track.title} by ${track.artist}. Open it in Audiofy: $link")
    }

    private fun TrackEntity.toSharedSong() = SharedSong(
        title = title,
        artist = artist,
        durationMs = durationMs,
        videoId = listOf(trackId, spotifyTrackId.orEmpty())
            .firstOrNull { it.startsWith("yt_") && it.length == 14 }
            ?.removePrefix("yt_")
            ?: YouTubeAudioResolver.extractVideoId(sourceUrl)
    )

    fun fetchSpotifyPreview(url: String = _spotifyUrlInput.value) {
        val target = url.trim()
        if (ShareLinkCodec.isShareLink(target)) {
            openSharedLink(ShareLinkCodec.extractLink(target) ?: target)
            return
        }
        if (target.isBlank()) {
            _spotifyPreview.value = SpotifyPreviewState.Error("Paste a song, album or playlist link.")
            return
        }
        viewModelScope.launch {
            _spotifyPreview.value = SpotifyPreviewState.Loading
            runCatching {
                extractSpotifyMetadataWithFallback(target)
            }.onSuccess { meta ->
                _spotifyPreview.value = SpotifyPreviewState.Ready(meta)
            }.onFailure { err ->
                _spotifyPreview.value = SpotifyPreviewState.Error(
                    err.message ?: "Couldn't read that link."
                )
            }
        }
    }

    private suspend fun extractSpotifyMetadataWithFallback(rawUrl: String): SpotifyMetadata =
        spotifyEmbedClient.extractMetadata(rawUrl)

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
                val msg = if (metadata.type != com.audiofy.app.data.model.SpotifyEntityType.TRACK || metadata.tracks.size > 1) {
                    "Created playlist \"${metadata.title}\" (${metadata.tracks.size} tracks) & downloading..."
                } else {
                    "Downloading \"${metadata.title}\"..."
                }
                _uiMessages.tryEmit(msg)
            }.onFailure { err ->
                _uiMessages.tryEmit("Import failed: ${err.message}")
            }
        }
    }

    fun resyncSpotifyPlaylist(playlistUrl: String) {
        viewModelScope.launch {
            runCatching {
                val shared = if (ShareLinkCodec.isShareLink(playlistUrl)) ShareLinkCodec.decode(playlistUrl) else null
                val meta = if (shared != null) {
                    ShareLinkCodec.toMetadata(shared, playlistUrl)
                } else if (YouTubeAudioResolver.isYouTubeUrl(playlistUrl)) {
                    withContext(Dispatchers.IO) {
                        youtubeAudioResolver.extractCatalogPlaylistMetadata(playlistUrl)
                    }
                } else {
                    spotifyEmbedClient.extractMetadata(playlistUrl)
                }
                importManager.enqueueSpotifyImport(meta)
                meta
            }.onSuccess { meta ->
                _uiMessages.tryEmit("Syncing ${meta.tracks.size} tracks for \"${meta.title}\"")
            }.onFailure { err ->
                _uiMessages.tryEmit("Sync failed: ${err.message}")
            }
        }
    }

    fun cancelDownload(jobId: String) {
        viewModelScope.launch {
            repository.cancelDownload(jobId)
            _uiMessages.tryEmit("Download cancelled")
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) = preferences.setWifiOnlyDownloads(enabled)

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

    /**
     * One song tapped on its own (Home, Explore, Search): it plays, then similar songs follow.
     * Playlists and All songs use [playQueue] / [playPlaylist] and play in order instead.
     */
    @Suppress("UNUSED_PARAMETER")
    fun playTrack(track: TrackEntity, queue: List<TrackEntity> = listOf(track)) {
        playbackController.playRadio(track)
    }

    /** Streams any song (not downloaded) and keeps similar songs coming after it. */
    fun streamTrack(track: TrackEntity) {
        playbackController.playRadio(if (StreamTracks.isStream(track)) StreamTracks.upgradeLegacy(track) else track)
    }

    /** Latest downloaded library, for matching online songs to files you already have. */
    @Volatile private var allTracksSnapshot: List<TrackEntity> = emptyList()

    // ---- Liked Songs (heart) ----
    /** Liked songs, matched by id (stream or download) and by title + artist. */
    val likedSongs: StateFlow<LikedSet> = repository.likedTracks
        .map { LikedSet.of(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LikedSet())

    fun toggleLiked(track: TrackEntity) {
        viewModelScope.launch {
            val nowLiked = runCatching { repository.toggleLiked(track) }.getOrNull() ?: return@launch
            _uiMessages.tryEmit(if (nowLiked) "Added to Liked Songs" else "Removed from Liked Songs")
        }
    }

    /** Downloads any song: a streamed one, or an online result. */
    fun downloadTrack(track: TrackEntity) {
        val req = if (StreamTracks.isStream(track)) StreamTracks.toPreviewRequest(track) else return
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = req.title,
                artist = req.artist,
                trackId = req.id,
                durationMs = req.durationMs,
                coverUrl = req.coverUrl,
                sourceUrl = req.sourceUrl
            )
            _uiMessages.tryEmit("Downloading \"${req.title}\"...")
        }
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0, shuffle: Boolean = false) {
        playbackController.playQueue(tracks, startIndex, shuffle)
    }

    fun playPlaylist(playlistId: String, shuffle: Boolean) {
        viewModelScope.launch {
            val tracks = repository.observePlaylistTracks(playlistId).first()
            if (tracks.isEmpty()) {
                _uiMessages.tryEmit("This playlist has no songs yet")
            } else {
                playbackController.playQueue(tracks, 0, shuffle)
            }
        }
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

    /** Creates a user playlist, optionally pre-filled with one or many songs (in the given order). */
    fun createPlaylist(
        name: String,
        description: String = "",
        initialTrackIds: List<String> = emptyList(),
        /** Songs to save first (streamed songs aren't in the database yet). */
        initialTracks: List<TrackEntity> = emptyList()
    ) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description)
            if (initialTracks.isNotEmpty()) repository.addTrackEntitiesToPlaylist(id, initialTracks.distinctBy { it.trackId })
            else if (initialTrackIds.isNotEmpty()) repository.addTracksToPlaylist(id, initialTrackIds.distinct())
            val songs = if (initialTrackIds.isEmpty()) "" else " with ${initialTrackIds.size} song${if (initialTrackIds.size == 1) "" else "s"}"
            _uiMessages.tryEmit("Playlist \"${name.trim()}\" created$songs")
        }
    }

    /** Adds songs (downloaded or streamed) to a playlist. */
    fun addTrackEntitiesToPlaylist(playlistId: String, tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repository.addTrackEntitiesToPlaylist(playlistId, tracks)
            _uiMessages.tryEmit("Added ${tracks.size} song${if (tracks.size == 1) "" else "s"} to playlist")
        }
    }

    fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlistId, trackIds)
            _uiMessages.tryEmit("Added ${trackIds.size} song${if (trackIds.size == 1) "" else "s"} to playlist")
        }
    }

    fun reorderPlaylist(playlistId: String, orderedTrackIds: List<String>) {
        viewModelScope.launch { repository.reorderPlaylist(playlistId, orderedTrackIds) }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.removeTracksFromPlaylist(playlistId, trackIds)
            _uiMessages.tryEmit("Removed ${trackIds.size} song${if (trackIds.size == 1) "" else "s"} from playlist")
        }
    }

    fun deleteTracks(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val result = mediaDeleteHelper.deleteTracksFromStorage(tracks)
            if (result.deletedTrackIds.isNotEmpty()) {
                repository.deleteTracksByIds(result.deletedTrackIds)
                playbackController.removeTracksFromQueue(result.deletedTrackIds.toSet())
            }
            if (result.pendingConfirmation != null && result.pendingTracks.isNotEmpty()) {
                _pendingMediaDeleteRequest.value = result.pendingConfirmation to result.pendingTracks
            } else if (result.deletedTrackIds.isNotEmpty()) {
                val n = result.deletedTrackIds.size
                _uiMessages.tryEmit("Deleted $n song${if (n == 1) "" else "s"}")
            } else {
                _uiMessages.tryEmit("Could not delete selected files from storage")
            }
        }
    }

    fun onMediaDeleteConsentResult(granted: Boolean) {
        val pending = _pendingMediaDeleteRequest.value ?: return
        _pendingMediaDeleteRequest.value = null
        if (!granted) {
            _uiMessages.tryEmit("Storage delete cancelled")
            return
        }
        val ids = pending.second.map { it.trackId }
        viewModelScope.launch {
            repository.deleteTracksByIds(ids)
            playbackController.removeTracksFromQueue(ids.toSet())
            _uiMessages.tryEmit("Deleted ${ids.size} song${if (ids.size == 1) "" else "s"}")
        }
    }

    private suspend fun loadLyrics(track: TrackEntity, forceRefresh: Boolean) {
        _lyricsState.value = LyricsUiState(isLoading = true, payload = null)
        val key = track.spotifyTrackId?.takeIf { it.isNotBlank() } ?: track.trackId
        val payload = runCatching {
            lyricsClient.fetchLyrics(
                trackKey = key,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                videoIdHint = listOf(track.trackId, track.spotifyTrackId.orEmpty())
                    .firstOrNull { it.startsWith("yt_") && it.length == 14 }
                    ?.removePrefix("yt_")
                    ?: YouTubeAudioResolver.extractVideoId(track.filePath),
                forceRefresh = forceRefresh
            )
        }.getOrNull()
        // Still the same song? (the user may have skipped while we looked)
        if (playbackState.value.currentTrack?.trackId == track.trackId) {
            _lyricsState.value = LyricsUiState(isLoading = false, payload = payload)
        }
    }

    /** Settings → Back up library: playlists, likes and taste into a file the user picked. */
    fun exportLibrary(uri: android.net.Uri) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = libraryBackup.export()
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                        ?: error("no file")
                }
            }.isSuccess
            _uiMessages.tryEmit(if (ok) "Library backed up" else "Couldn't save the backup")
        }
    }

    /** Settings → Restore library: playlists from a backup are added (nothing is deleted). */
    fun restoreLibrary(uri: android.net.Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val text = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("no file")
                }
                libraryBackup.restore(text)
            }
            _uiMessages.tryEmit(
                result.fold(
                    onSuccess = { s ->
                        "Restored ${s.playlists} playlist${if (s.playlists == 1) "" else "s"} (${s.songs} songs" +
                            (if (s.missing > 0) ", ${s.missing} not found" else "") + ")"
                    },
                    onFailure = { e -> (e as? IllegalArgumentException)?.message ?: "Couldn't read that backup" }
                )
            )
        }
    }

    /** "Wrong lyrics?": forget the saved lyrics of the playing song and look again. */
    fun refetchLyrics() {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch { loadLyrics(track, forceRefresh = true) }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            if (repository.deletePlaylist(playlistId)) {
                _uiMessages.tryEmit("Playlist deleted")
            } else {
                _uiMessages.tryEmit("Liked Songs can't be deleted")
            }
        }
    }

    private val _librarySort = MutableStateFlow(preferences.librarySort)
    val librarySort: StateFlow<String> = _librarySort.asStateFlow()
    private val _libraryGrid = MutableStateFlow(preferences.libraryGrid)
    val libraryGrid: StateFlow<Boolean> = _libraryGrid.asStateFlow()
    fun setLibrarySort(id: String) { preferences.librarySort = id; _librarySort.value = id }
    fun setLibraryGrid(grid: Boolean) { preferences.libraryGrid = grid; _libraryGrid.value = grid }

    val themeId: StateFlow<String> = preferences.themeId
    fun setThemeId(id: String) = preferences.setThemeId(id)

    val reduceEffects: StateFlow<Boolean> = preferences.reduceEffects
    fun setReduceEffects(enabled: Boolean) = preferences.setReduceEffects(enabled)

    fun setMinDurationSeconds(sec: Int) = preferences.setMinDurationSeconds(sec)
    fun setExcludeVoiceClips(exclude: Boolean) = preferences.setExcludeWhatsAppAndRecordings(exclude)
    fun setMaxConcurrentDownloads(workers: Int) = preferences.setMaxConcurrentDownloads(workers)

    /** Personalised Explore rows; re-ranked on every listen, refreshed from the network as taste changes. */
    val recommendations: StateFlow<RecommendationsState> = recommendationRepository.state

    /**
     * Player screen, under the lyrics: other versions of the playing song and different songs like it.
     * Fetched only while the player is on screen.
     */
    val nowPlayingRecs: StateFlow<NowPlayingRecs> = nowPlayingRecsRepository.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NowPlayingRecs())

    /** Search tab idle state: popular artists with photos. */
    val searchDiscovery: StateFlow<SearchDiscovery> = searchDiscoveryRepository.state

    /** Search tab became visible: fetch any missing artist photos (cached for 30 days). */
    fun onSearchShown() {
        searchDiscoveryRepository.setChartArtists(_exploreState.value.charts.topTracks.map { it.artist })
        searchDiscoveryRepository.refreshImages()
    }

    /** Explore's endless part: related songs and playlists, loaded page by page. */
    val exploreFeed: StateFlow<ExploreFeed> = exploreFeedRepository.state

    /** Explore → "View all": the row's songs, then endless more of the same kind. */
    val rowFeed: StateFlow<RowFeed> = rowFeedRepository.state

    /** Opens a row's "View all" list (by id, so it also works after the app was restored). */
    fun openExploreRow(rowId: String) {
        if (rowId.startsWith(CATEGORY_ROW_PREFIX)) {
            ExploreCategory.entries.firstOrNull { it.name == rowId.removePrefix(CATEGORY_ROW_PREFIX) }?.let(::openExploreCategory)
            return
        }
        recommendationRepository.state.value.rows.firstOrNull { it.id == rowId }?.let(rowFeedRepository::open)
    }

    /** Explore's category chips (Pop, Hip-Hop, Workout…) and the selected chip's songs and playlists. */
    val exploreCategories: StateFlow<CategoryFeedState> = categoryFeedRepository.state

    fun selectExploreCategory(category: ExploreCategory) = categoryFeedRepository.select(category)

    fun syncExploreCategoryChips() = categoryFeedRepository.syncChips()

    // ---- Taste picker (first open after 2.4, and Settings → Your music taste) ----
    val tasteOnboardingDone: StateFlow<Boolean> = preferences.tasteOnboardingDone
    val musicTaste: StateFlow<MusicTaste> = preferences.taste

    /** Picker finished: remember the taste (recommendations refetch on their own) and stop asking. */
    fun saveTaste(taste: MusicTaste) {
        preferences.setTaste(taste)
        preferences.markTasteOnboardingDone()
        categoryFeedRepository.syncChips()
        taste.exploreCategories.firstOrNull()?.let(categoryFeedRepository::prefetch)
    }

    /** Picker skipped: don't ask again (Settings still has it). */
    fun skipTasteOnboarding() = preferences.markTasteOnboardingDone()

    /** Settings → Your music taste: the same picker as an overlay. */
    private val _showTasteEditor = MutableStateFlow(false)
    val showTasteEditor: StateFlow<Boolean> = _showTasteEditor.asStateFlow()
    fun openTasteEditor() { _showTasteEditor.value = true }
    fun closeTasteEditor() { _showTasteEditor.value = false }

    /** Artist photos for the picker's grid (shared 30-day cache with Search's Popular Artists). */
    val artistImages: StateFlow<Map<String, String>> = searchDiscoveryRepository.artistImages
    fun fetchArtistImages(names: List<String>) = searchDiscoveryRepository.fetchImages(names)
    fun artistImageKey(name: String): String = searchDiscoveryRepository.imageKey(name)

    /** Home before personal rows exist: songs from the first category you picked. */
    fun prefetchHomeStarter() {
        preferences.taste.value.exploreCategories.firstOrNull()?.let(categoryFeedRepository::prefetch)
    }

    /** Home's "Your playlists": Liked Songs, then the ones you play most (max 6). */
    val homePlaylists: StateFlow<List<PlaylistWithCount>> = repository.homePlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun refreshExploreCategory() = categoryFeedRepository.refresh()

    /** A category's "View all": its songs, then endless more of that kind. */
    fun openExploreCategory(category: ExploreCategory) {
        val page = categoryFeedRepository.state.value.pages[category] ?: return
        rowFeedRepository.openList(
            id = exploreCategoryRowId(category),
            title = category.label,
            subtitle = "Top ${category.label} songs, then more like them",
            category = category.language,
            songs = page.songs,
            searches = category.songQueries
        )
    }

    fun loadMoreRow() = rowFeedRepository.loadMore()
    fun refreshRow() = rowFeedRepository.refresh()

    /** Explore scrolled near the end (or opened with an empty feed). */
    fun loadMoreExplore() = exploreFeedRepository.loadMore()

    /** Pull down / refresh button: new recommendations, new feed, fresh charts. */
    fun refreshExplore() = loadExplore(forceRefresh = true)

    fun loadExplore(forceRefresh: Boolean = false) {
        // The feed refresh also refetches the recommendations
        if (forceRefresh) exploreFeedRepository.refresh()
        val current = _exploreState.value
        if (exploreLoadedOnce && !forceRefresh && current.charts.topTracks.isNotEmpty()) return
        exploreLoadedOnce = true
        viewModelScope.launch {
            _exploreState.value = current.copy(isLoading = true, error = null)
            val chartsDeferred = async { runCatching { spotifyChartsClient.fetchGlobalCharts() } }
            val curatedDeferred = async { runCatching { spotifyChartsClient.fetchCuratedPlaylists() } }
            val chartsRes = chartsDeferred.await()
            val curatedRes = curatedDeferred.await()
            _exploreState.value = _exploreState.value.copy(
                isLoading = false,
                error = chartsRes.exceptionOrNull()?.message,
                charts = chartsRes.getOrDefault(_exploreState.value.charts),
                curatedPlaylists = curatedRes.getOrDefault(_exploreState.value.curatedPlaylists)
            )
        }
    }

    /** "Not interested" on a recommendation card. */
    fun notInterestedInRecommendation(item: ExploreTrackHighlight) {
        recommendationRepository.notInterested(item.title, item.artist)
        exploreFeedRepository.hide(item.title, item.artist)
        _uiMessages.tryEmit("Got it. You won't see \"${item.title}\" again.")
    }

    fun updateOnlineQuery(query: String) {
        _onlineSearchState.value = _onlineSearchState.value.copy(query = query)
        val trimmed = query.trim()
        when {
            trimmed.isBlank() -> {
                songsSearchJob?.cancel()
                _onlineSearchState.value = OnlineSearchUiState(query = query)
                clearSuggestions()
            }
            isLinkInput(trimmed) -> clearSuggestions() // links run on submit / paste only
            trimmed.length >= LIVE_SEARCH_MIN_CHARS -> {
                runSongsSearch(trimmed, debounce = true)
                requestSuggestions(trimmed)
            }
        }
    }

    fun performOnlineSearch(rawQuery: String = _onlineSearchState.value.query) {
        val query = rawQuery.trim()
        if (query.isBlank()) return
        clearSuggestions()

        if (ShareLinkCodec.isShareLink(query)) {
            openSharedLink(ShareLinkCodec.extractLink(query) ?: query)
            return
        }
        if (SpotifyEmbedClient.isSpotifyUrl(query)) {
            _spotifyUrlInput.value = query
            fetchSpotifyPreview(query)
            return
        }
        if (YouTubeAudioResolver.isYouTubeUrl(query)) {
            _searchEngineMode.value = SearchEngineMode.YOUTUBE
            _youtubeUrlInput.value = query
            submitYouTubeSearchOrLink(query)
            return
        }
        recordSearch(query)
        runSongsSearch(query, debounce = false)
    }

    /** Your past searches (newest first): shown first in the type-ahead, and they tune ranking. */
    private val _recentSearches = MutableStateFlow(smartSearch.recentSearches)
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private fun recordSearch(query: String) {
        smartSearch.recordSearch(query)
        _recentSearches.value = smartSearch.recentSearches
    }

    /** A song picked from search results: remembered (query + artist) so later searches rank for you. */
    private fun recordSearchPick(artist: String) {
        val query = if (_searchEngineMode.value == SearchEngineMode.YOUTUBE) _youtubeSearchState.value.query else _onlineSearchState.value.query
        if (query.isBlank()) return
        smartSearch.recordPick(query, artist)
        _recentSearches.value = smartSearch.recentSearches
    }

    fun previewSearchResult(request: PreviewTrackRequest) {
        recordSearchPick(request.artist)
        previewOnlineSong(request)
    }

    fun downloadSearchResult(item: OnlineSearchItem) {
        recordSearchPick(item.subtitle)
        downloadOnlineTrack(item)
    }

    /** Songs (YouTube Music catalog) search; debounced while typing, immediate on submit. */
    private fun runSongsSearch(query: String, debounce: Boolean) {
        songsSearchJob?.cancel()
        _spotifyPreview.value = SpotifyPreviewState.Idle
        // An explicit search shows its query in the field; while typing, the field keeps the raw text
        if (!debounce) _onlineSearchState.value = _onlineSearchState.value.copy(query = query)
        // Songs you already have come first, straight away (no network needed)
        val local = TextMatch.filter(allTracks.value, query) { listOf(it.title, it.artist, it.album) }
            .distinctBy { it.trackId }.take(LOCAL_MATCHES)
        _onlineSearchState.value = _onlineSearchState.value.copy(localMatches = local)
        songsSearchJob = viewModelScope.launch {
            runLiveSearch(
                query = query,
                debounce = debounce,
                cache = songsSearchCache,
                state = _onlineSearchState,
                // Completes a half-typed word and orders results for you (relevance, taste, history)
                search = { q -> smartSearch.searchSongs(q) }
            )
        }
    }

    fun updateYouTubeSearchQuery(query: String) {
        _youtubeUrlInput.value = query
        _youtubeSearchState.value = _youtubeSearchState.value.copy(query = query)
        val trimmed = query.trim()
        when {
            trimmed.isBlank() -> {
                youtubeSearchJob?.cancel()
                _youtubeSearchState.value = OnlineSearchUiState(query = query)
                clearSuggestions()
            }
            isLinkInput(trimmed) -> clearSuggestions()
            trimmed.length >= LIVE_SEARCH_MIN_CHARS -> {
                _youtubeExtractState.value = YouTubeExtractUiState.Idle
                runYouTubeSearch(trimmed, debounce = true)
                requestSuggestions(trimmed)
            }
        }
    }

    fun submitYouTubeSearchOrLink(rawInput: String = _youtubeUrlInput.value) {
        val trimmed = rawInput.trim()
        clearSuggestions()
        if (trimmed.isBlank()) {
            _youtubeExtractState.value = YouTubeExtractUiState.Error("Search a song or paste a video or playlist link.")
            return
        }

        if (YouTubeAudioResolver.isYouTubeUrl(trimmed)) {
            youtubeSearchJob?.cancel()
            _youtubeSearchState.value = _youtubeSearchState.value.copy(query = trimmed, isSearching = false, error = null)
            extractYouTubeLink(trimmed)
            return
        }

        // Keyword search directly on YouTube (VIDEOS + PLAYLISTS in parallel)
        _youtubeExtractState.value = YouTubeExtractUiState.Idle
        runYouTubeSearch(trimmed, debounce = false)
    }

    private fun runYouTubeSearch(query: String, debounce: Boolean) {
        youtubeSearchJob?.cancel()
        if (!debounce) _youtubeSearchState.value = _youtubeSearchState.value.copy(query = query)
        youtubeSearchJob = viewModelScope.launch {
            runLiveSearch(
                query = query,
                debounce = debounce,
                cache = youtubeSearchCache,
                state = _youtubeSearchState,
                search = { q -> smartSearch.rankYouTube(q, youtubeAudioResolver.searchYouTube(q)) }
            )
        }
    }

    /**
     * One live-search round: optional debounce, cache hit, else fetch. Previous results stay visible
     * while the next batch loads. Runs inside a job that the next keystroke cancels.
     */
    private suspend fun runLiveSearch(
        query: String,
        debounce: Boolean,
        cache: android.util.LruCache<String, OnlineSearchResults>,
        state: MutableStateFlow<OnlineSearchUiState>,
        search: suspend (String) -> OnlineSearchResults
    ) {
        if (debounce) kotlinx.coroutines.delay(LIVE_SEARCH_DEBOUNCE_MS)
        val key = query.lowercase()
        cache.get(key)?.let { cached ->
            state.value = state.value.copy(isSearching = false, results = cached, error = null, emptyMessage = noResultsError(cached, query))
            return
        }
        state.value = state.value.copy(isSearching = true, error = null, emptyMessage = null)
        try {
            val res = search(query)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (res.tracks.isNotEmpty() || res.playlists.isNotEmpty() || res.albums.isNotEmpty()) cache.put(key, res)
            state.value = state.value.copy(isSearching = false, results = res, error = null, emptyMessage = noResultsError(res, query))
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c // a newer keystroke took over: never write stale results
        } catch (e: Exception) {
            // A friendly reason, not the raw exception text
            state.value = state.value.copy(isSearching = false, error = "Couldn't search right now. Check your connection and try again.")
        }
    }

    private fun noResultsError(res: OnlineSearchResults, query: String): String? =
        if (res.tracks.isEmpty() && res.playlists.isEmpty() && res.albums.isEmpty()) "No results found for \"$query\"." else null

    private fun isLinkInput(text: String): Boolean =
        text.contains("://") || text.startsWith("www.", ignoreCase = true) ||
            SpotifyEmbedClient.isSpotifyUrl(text) || YouTubeAudioResolver.isYouTubeUrl(text) || ShareLinkCodec.isShareLink(text)

    private fun requestSuggestions(query: String) {
        suggestionJob?.cancel()
        suggestionJob = viewModelScope.launch {
            kotlinx.coroutines.delay(SUGGESTION_DEBOUNCE_MS)
            val list = if (_searchEngineMode.value == SearchEngineMode.YOUTUBE) {
                youtubeAudioResolver.suggest(query)
            } else {
                smartSearch.suggestions(query)
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            _searchSuggestions.value = list
        }
    }

    private fun clearSuggestions() {
        suggestionJob?.cancel()
        _searchSuggestions.value = emptyList()
    }

    /** A tapped suggestion chip: fill the field and search it straight away. */
    fun searchSuggestion(text: String) {
        when (_searchEngineMode.value) {
            SearchEngineMode.YOUTUBE -> {
                _youtubeUrlInput.value = text
                _youtubeSearchState.value = _youtubeSearchState.value.copy(query = text)
                submitYouTubeSearchOrLink(text)
            }
            else -> {
                _onlineSearchState.value = _onlineSearchState.value.copy(query = text)
                _spotifyUrlInput.value = text
                performOnlineSearch(text)
            }
        }
    }

    fun clearYouTubeSearch() {
        youtubeSearchJob?.cancel()
        clearSuggestions()
        _youtubeUrlInput.value = ""
        _youtubeSearchState.value = OnlineSearchUiState()
        _youtubeExtractState.value = YouTubeExtractUiState.Idle
    }

    fun openCollectionPreview(url: String, isSpotify: Boolean = true) {
        viewModelScope.launch {
            _collectionPreview.value = SpotifyPreviewState.Loading
            runCatching {
                if (isSpotify) {
                    extractSpotifyMetadataWithFallback(url)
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

    fun downloadExploreHighlight(item: ExploreTrackHighlight) {
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = item.title,
                artist = item.artist,
                trackId = item.id,
                durationMs = item.durationMs,
                coverUrl = item.coverUrl,
                sourceUrl = item.sourceUrl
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

    fun openLikedSongsWebImporter() {
        _webExplorerUrl.value = SpotifyExportFileParser.LIKED_COLLECTION_URL
    }

    fun importLikedSongsFromWebJson(rawJsonArray: String) {
        _webExplorerUrl.value = null
        viewModelScope.launch {
            _collectionPreview.value = SpotifyPreviewState.Loading
            runCatching {
                withContext(Dispatchers.Default) {
                    spotifyExportFileParser.parseWebExtractedJson(rawJsonArray)
                }
            }.onSuccess { meta ->
                _collectionPreview.value = SpotifyPreviewState.Ready(meta)
            }.onFailure { err ->
                _collectionPreview.value = SpotifyPreviewState.Error(
                    err.message ?: "Failed to extract Spotify Liked Songs."
                )
            }
        }
    }

    fun importLikedSongsFromFileUri(uri: Uri) {
        _webExplorerUrl.value = null
        viewModelScope.launch {
            _collectionPreview.value = SpotifyPreviewState.Loading
            runCatching {
                val rawText = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Could not read selected file.")
                }
                withContext(Dispatchers.Default) {
                    spotifyExportFileParser.parseExportContent(rawText)
                }
            }.onSuccess { meta ->
                _collectionPreview.value = SpotifyPreviewState.Ready(meta)
            }.onFailure { err ->
                _collectionPreview.value = SpotifyPreviewState.Error(
                    err.message ?: "Unsupported file. Choose Spotify YourLibrary.json or Exportify CSV."
                )
            }
        }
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
            _youtubeExtractState.value = YouTubeExtractUiState.Error("Paste a video or playlist link.")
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
                    err.message ?: "Couldn't load audio for that link."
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

    /** A song of an online playlist / album as a stream (or the downloaded file if you have it). */
    fun streamTrackOf(t: SpotifyTrackMeta, collection: SpotifyMetadata): TrackEntity {
        val stream = StreamTracks.build(
            rawId = t.trackId, title = t.title, artist = t.artist, album = collection.title,
            coverUrl = t.coverUrl.ifBlank { collection.coverUrl }, durationMs = t.durationMs,
            sourceUrl = t.trackUrl.ifBlank { t.uri }
        )
        return localCopyOf(stream) ?: stream
    }

    private fun localCopyOf(stream: TrackEntity): TrackEntity? {
        val library = allTracksSnapshot
        val wantedId = StreamTracks.downloadedIdFor(stream.trackId)
        return library.firstOrNull { it.trackId == wantedId || it.spotifyTrackId == StreamTracks.requestIdFor(stream.trackId) }
            ?: library.firstOrNull { LikedMatch.sameSong(it, stream) }
    }

    /** Plays an online playlist / album in order without downloading it. */
    fun streamCollection(collection: SpotifyMetadata, startIndex: Int) {
        val tracks = collection.tracks.map { streamTrackOf(it, collection) }
        if (tracks.isEmpty()) return
        playbackController.playQueue(tracks, startIndex.coerceIn(0, tracks.lastIndex), shuffle = false)
    }

    /** Streams an online song (search result, chart, Explore pick); similar songs follow it. */
    fun previewOnlineSong(request: PreviewTrackRequest) {
        playbackController.playRadio(StreamTracks.fromPreviewRequest(request))
    }

    fun downloadCurrentPreview() {
        val req = playbackState.value.previewRequest ?: return
        viewModelScope.launch {
            importManager.enqueueSingleTrack(
                title = req.title,
                artist = req.artist,
                trackId = req.id,
                durationMs = req.durationMs,
                coverUrl = req.coverUrl,
                sourceUrl = req.sourceUrl
            )
            _uiMessages.tryEmit("Downloading \"${req.title}\"...")
        }
    }

    fun sortTracks(tracks: List<TrackEntity>, order: SortOrder): List<TrackEntity> = when (order) {
        SortOrder.RECENTLY_ADDED -> tracks.sortedByDescending { it.dateAdded }
        SortOrder.TITLE_ASC -> tracks.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST_ASC -> tracks.sortedBy { it.artist.lowercase() }
        SortOrder.MOST_PLAYED -> tracks.sortedByDescending { it.playCount }
        SortOrder.DURATION_DESC -> tracks.sortedByDescending { it.durationMs }
    }
}

private const val UPDATE_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
/** Live search waits this long after the last keystroke before searching. */
private const val LIVE_SEARCH_DEBOUNCE_MS = 350L
private const val SUGGESTION_DEBOUNCE_MS = 200L
private const val LIVE_SEARCH_MIN_CHARS = 2
private const val CATEGORY_ROW_PREFIX = "chip_"
private const val LOCAL_MATCHES = 5

/** Row id of an Explore category's "View all" page. */
fun exploreCategoryRowId(category: ExploreCategory) = CATEGORY_ROW_PREFIX + category.name

/** The heart's lookup: liked song ids (stream prefixes stripped) and title + artist keys. */
@Immutable
data class LikedSet(val ids: Set<String> = emptySet(), val songKeys: Set<String> = emptySet()) {
    fun contains(track: TrackEntity?): Boolean {
        if (track == null) return false
        return normalize(track.trackId) in ids ||
            com.audiofy.app.data.recs.RecKeys.songKey(track.title, track.artist) in songKeys
    }

    companion object {
        private fun normalize(id: String) = StreamTracks.downloadedIdFor(id.removePrefix("preview_"))
        fun of(tracks: List<TrackEntity>) = LikedSet(
            ids = tracks.mapTo(HashSet()) { normalize(it.trackId) },
            songKeys = tracks.mapTo(HashSet()) { com.audiofy.app.data.recs.RecKeys.songKey(it.title, it.artist) }
        )
    }
}
