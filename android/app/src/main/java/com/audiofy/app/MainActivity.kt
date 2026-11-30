package com.audiofy.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.LibraryFilter
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.ui.components.AddToPlaylistDialog
import com.audiofy.app.ui.components.CreatePlaylistDialog
import com.audiofy.app.ui.components.MiniPlayerBar
import com.audiofy.app.ui.navigation.AppDestination
import com.audiofy.app.ui.navigation.BottomTab
import com.audiofy.app.ui.navigation.rememberAudiofyNavState
import com.audiofy.app.ui.screens.CollectionDetailScreen
import com.audiofy.app.ui.screens.CollectionPreviewBottomSheet
import com.audiofy.app.ui.screens.DownloadsScreen
import com.audiofy.app.ui.screens.ExploreScreen
import com.audiofy.app.ui.screens.HomeScreen
import com.audiofy.app.ui.screens.LibraryScreen
import com.audiofy.app.ui.screens.NowPlayingScreen
import com.audiofy.app.ui.screens.PlaylistDetailScreen
import com.audiofy.app.ui.screens.SearchImportScreen
import com.audiofy.app.ui.screens.SettingsScreen
import com.audiofy.app.ui.screens.SpotifyWebExplorerOverlay
import com.audiofy.app.ui.screens.YouTubeExtractorBottomSheet
import com.audiofy.app.ui.screens.PlaylistsScreen
import com.audiofy.app.ui.components.CrashReportDialog
import com.audiofy.app.ui.components.FeedbackSheet
import com.audiofy.app.ui.components.ReviewPromptCard
import com.audiofy.app.ui.components.UpdateBanner
import com.audiofy.app.ui.components.WhatsNewSheet
import com.audiofy.app.ui.components.InstallPermissionDialog
import com.audiofy.app.data.update.UpdateState
import com.audiofy.app.data.feedback.FeedbackClient
import com.audiofy.app.data.share.ShareLinkCodec
import com.audiofy.app.data.feedback.FeedbackReport
import com.audiofy.app.data.feedback.FeedbackType
import com.audiofy.app.ui.theme.AudiofyTheme
import com.audiofy.app.ui.theme.AudiofyPalette
import com.audiofy.app.ui.theme.AudiofyPalettes
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.viewmodel.AudiofyViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: AudiofyViewModel by viewModels()
    private val pendingSharedSpotifyUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars(AudiofyPalettes.byId(viewModel.themeId.value))
        extractSpotifyIntent(intent)

        setContent {
            val themeId by viewModel.themeId.collectAsStateWithLifecycle()
            val palette = AudiofyPalettes.byId(themeId)
            LaunchedEffect(palette) { applySystemBars(palette) }
            AudiofyTheme(palette = palette) {
                AudiofyRoot(
                    viewModel = viewModel,
                    pendingSharedUrl = pendingSharedSpotifyUrl.value,
                    onConsumeSharedUrl = { pendingSharedSpotifyUrl.value = null }
                )
            }
        }
    }

    private fun applySystemBars(palette: AudiofyPalette) {
        val status = palette.bg.toArgb()
        val nav = palette.surface.toArgb()
        enableEdgeToEdge(
            statusBarStyle = if (palette.isLight) SystemBarStyle.light(status, status) else SystemBarStyle.dark(status),
            navigationBarStyle = if (palette.isLight) SystemBarStyle.light(nav, nav) else SystemBarStyle.dark(nav)
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSpotifyIntent(intent)
    }

    private fun extractSpotifyIntent(intent: Intent?) {
        if (intent == null) return
        val candidate = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return

        if (ShareLinkCodec.isShareLink(candidate) || ShareLinkCodec.extractLink(candidate) != null ||
            SpotifyEmbedClient.isSpotifyUrl(candidate) || YouTubeAudioResolver.isYouTubeUrl(candidate)
        ) {
            pendingSharedSpotifyUrl.value = candidate
        }
    }
}

@Composable
fun AudiofyRoot(
    viewModel: AudiofyViewModel,
    pendingSharedUrl: String?,
    onConsumeSharedUrl: () -> Unit
) {
    val context = LocalContext.current
    val navState = rememberAudiofyNavState()
    val themeId by viewModel.themeId.collectAsStateWithLifecycle()
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    val mediaDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onMediaDeleteConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    val likedExportFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLikedSongsFromFileUri(uri)
        }
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var isIgnoringBattery by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true)
    }

    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isIgnoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }

    @SuppressLint("BatteryLife")
    val requestBatteryUnrestricted: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            batteryLauncher.launch(intent)
        }.onFailure {
            runCatching {
                batteryLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[audioPermission] == true || hasAudioPermission
        hasAudioPermission = granted
        if (granted) {
            viewModel.onStoragePermissionGranted()
        }
    }

    LaunchedEffect(Unit) {
        if (hasAudioPermission) {
            viewModel.onStoragePermissionGranted()
        }
        val missing = buildList {
            if (!hasAudioPermission) add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Growth: feedback sheet, update banner, review prompt, crash report
    var feedbackRequest by remember { mutableStateOf<Pair<FeedbackType, Int>?>(null) }
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val pendingCrash by viewModel.pendingCrash.collectAsStateWithLifecycle()
    val showReviewPrompt by viewModel.showReviewPrompt.collectAsStateWithLifecycle()
    val feedbackSending by viewModel.feedbackSending.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val finderInput by viewModel.finderInput.collectAsStateWithLifecycle()
    val finderState by viewModel.finderState.collectAsStateWithLifecycle()
    val finderVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.findSongFromVideo(uri)
    }
    var showWhatsNew by remember { mutableStateOf(false) }
    val openLink: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    LaunchedEffect(Unit) {
        viewModel.openUrl.collect { openLink(it) }
    }
    LaunchedEffect(Unit) {
        viewModel.shareText.collect { text ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching {
                context.startActivity(Intent.createChooser(send, "Share with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    LaunchedEffect(pendingSharedUrl) {
        if (!pendingSharedUrl.isNullOrBlank()) {
            viewModel.handleIncomingSpotifyShare(pendingSharedUrl)
            navState.switchToTabAndResetRoot(BottomTab.SEARCH)
            onConsumeSharedUrl()
        }
    }

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()
    val allTracks by viewModel.sortedAllTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.sortedDownloadedTracks.collectAsStateWithLifecycle()
    val localTracks by viewModel.sortedLocalTracks.collectAsStateWithLifecycle()
    val downloadedBySpotifyId by viewModel.downloadedBySpotifyId.collectAsStateWithLifecycle()
    val activeDownloadIds by viewModel.activeDownloadIds.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val importedPlaylists by viewModel.importedPlaylists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val allDownloadJobs by viewModel.allDownloadJobs.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloadJobs.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.filteredSearchTracks.collectAsStateWithLifecycle()
    val spotifyUrlInput by viewModel.spotifyUrlInput.collectAsStateWithLifecycle()
    val spotifyPreview by viewModel.spotifyPreview.collectAsStateWithLifecycle()
    val exploreState by viewModel.exploreState.collectAsStateWithLifecycle()
    val onlineSearchState by viewModel.onlineSearchState.collectAsStateWithLifecycle()
    val searchEngineMode by viewModel.searchEngineMode.collectAsStateWithLifecycle()
    val youtubeSearchState by viewModel.youtubeSearchState.collectAsStateWithLifecycle()
    val collectionPreview by viewModel.collectionPreview.collectAsStateWithLifecycle()
    val webExplorerUrl by viewModel.webExplorerUrl.collectAsStateWithLifecycle()
    val showYouTubeExtractor by viewModel.showYouTubeExtractor.collectAsStateWithLifecycle()
    val youtubeUrlInput by viewModel.youtubeUrlInput.collectAsStateWithLifecycle()
    val youtubeExtractState by viewModel.youtubeExtractState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val pendingMediaDeleteRequest by viewModel.pendingMediaDeleteRequest.collectAsStateWithLifecycle()

    LaunchedEffect(pendingMediaDeleteRequest) {
        val pending = pendingMediaDeleteRequest ?: return@LaunchedEffect
        runCatching {
            mediaDeleteLauncher.launch(IntentSenderRequest.Builder(pending.first).build())
        }.onFailure {
            viewModel.onMediaDeleteConsentResult(false)
        }
    }

    var nowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackForPlaylistDialog by remember { mutableStateOf<TrackEntity?>(null) }

    // System Back Priority:
    // 1. Tab back stack / tab history (lowest priority among our BackHandlers)
    BackHandler(enabled = navState.shouldInterceptSystemBack()) {
        navState.handleSystemBack()
    }
    // 2. Expanded Now Playing sheet (inner BackHandler inside NowPlayingScreen handles FullScreenLyrics first)
    BackHandler(enabled = nowPlayingExpanded && playbackState.currentTrack != null) {
        nowPlayingExpanded = false
    }
    // 3. Open playlist creation/selection dialogs
    BackHandler(enabled = showCreatePlaylistDialog || trackForPlaylistDialog != null) {
        showCreatePlaylistDialog = false
        trackForPlaylistDialog = null
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .background(ObsidianSurface)
                        .navigationBarsPadding()
                ) {
                    availableUpdate?.let { update ->
                        UpdateBanner(
                            update = update,
                            state = updateState,
                            onUpdate = viewModel::startUpdate,
                            onWhatsNew = { showWhatsNew = true },
                            onDismiss = viewModel::dismissUpdate
                        )
                    }
                    if (showReviewPrompt && availableUpdate == null) {
                        ReviewPromptCard(
                            onRate = { stars -> feedbackRequest = FeedbackType.REVIEW to stars },
                            onDismiss = viewModel::dismissReviewPrompt
                        )
                    }
                    val currentTrack = playbackState.currentTrack
                    if (currentTrack != null) {
                        val previewId = playbackState.previewRequest?.id
                        val isPreviewDownloaded = previewId != null && downloadedBySpotifyId.containsKey(previewId)
                        val isPreviewDownloading = previewId != null && previewId in activeDownloadIds
                        MiniPlayerBar(
                            track = currentTrack,
                            isPlaying = playbackState.isPlaying,
                            isPreviewMode = playbackState.isPreviewMode,
                            isResolvingPreview = playbackState.isResolvingPreview,
                            isPreviewDownloaded = isPreviewDownloaded,
                            isPreviewDownloading = isPreviewDownloading,
                            positionMsFlow = viewModel.playbackPositionMs,
                            durationMsFlow = viewModel.playbackDurationMs,
                            onExpand = { nowPlayingExpanded = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onDownloadPreview = viewModel::downloadCurrentPreview
                        )
                    }

                    NavigationBar(containerColor = ObsidianSurface) {
                        BottomTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                BottomTab.HOME -> Icons.Rounded.Home
                                BottomTab.EXPLORE -> Icons.Rounded.Explore
                                BottomTab.SEARCH -> Icons.Rounded.Search
                                BottomTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
                                BottomTab.LIBRARY -> Icons.Rounded.LibraryMusic
                            }
                            NavigationBarItem(
                                selected = navState.selectedTab == tab,
                                onClick = { navState.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PurpleGlow,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = PurplePrimary.copy(alpha = 0.22f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val activeDest = navState.currentDestination
                saveableStateHolder.SaveableStateProvider("${navState.selectedTab.name}:${activeDest.saveKey}") {
                    when (activeDest) {
                        is AppDestination.TabRoot -> when (activeDest.tab) {
                            BottomTab.HOME -> HomeScreen(
                                hasStoragePermission = hasAudioPermission,
                                onRequestStoragePermission = {
                                    permissionLauncher.launch(arrayOf(audioPermission))
                                },
                                isScanning = scanState.isScanning,
                                onRescanStorage = viewModel::rescanStorage,
                                downloadedTracks = downloadedTracks,
                                recentlyPlayed = recentlyPlayed,
                                importedPlaylists = importedPlaylists,
                                allPlaylists = allPlaylists,
                                albums = albums,
                                activeDownloads = activeDownloads,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onPlayTrack = viewModel::playTrack,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { trackForPlaylistDialog = it },
                                onDeleteTracks = viewModel::deleteTracks,
                                onShareTrack = viewModel::shareTrack,
                                onOpenPlaylist = { navState.navigateInActiveTab(AppDestination.PlaylistDetail(it)) },
                                onOpenAlbum = { navState.navigateInActiveTab(AppDestination.CollectionDetail("album", it, it)) },
                                onOpenDownloadedTab = {
                                    viewModel.setLibraryFilter(LibraryFilter.DOWNLOADED)
                                    navState.switchToTabAndResetRoot(BottomTab.LIBRARY)
                                },
                                onOpenDownloadsScreen = { navState.navigateInActiveTab(AppDestination.Downloads) },
                                onOpenSettings = { navState.navigateInActiveTab(AppDestination.Settings) }
                            )

                            BottomTab.EXPLORE -> ExploreScreen(
                                state = exploreState,
                                downloadedTracks = downloadedTracks,
                                downloadedBySpotifyId = downloadedBySpotifyId,
                                activeSpotifyIds = activeDownloadIds,
                                onLoadExplore = viewModel::loadExplore,
                                onOpenCollectionPreview = { url -> viewModel.openCollectionPreview(url, isSpotify = true) },
                                onPreviewTrack = viewModel::previewOnlineSong,
                                onDownloadChartTrack = viewModel::downloadChartTrack,
                                onDownloadExploreHighlight = viewModel::downloadExploreHighlight,
                                onDownloadBlogPick = viewModel::downloadBlogPick,
                                onPlayTrack = viewModel::playTrack
                            )

                            BottomTab.SEARCH -> SearchImportScreen(
                                searchEngineMode = searchEngineMode,
                                onSearchEngineModeChange = viewModel::setSearchEngineMode,
                                onlineSearchState = onlineSearchState,
                                youtubeSearchState = youtubeSearchState,
                                youtubeUrlInput = youtubeUrlInput,
                                youtubeExtractState = youtubeExtractState,
                                onOnlineQueryChange = viewModel::updateOnlineQuery,
                                onPerformOnlineSearch = viewModel::performOnlineSearch,
                                onOpenLikedSongsWeb = viewModel::openLikedSongsWebImporter,
                                onPickLikedSongsFile = {
                                    likedExportFileLauncher.launch(arrayOf("*/*"))
                                },
                                onYouTubeQueryChange = viewModel::updateYouTubeSearchQuery,
                                onSubmitYouTubeSearchOrLink = viewModel::submitYouTubeSearchOrLink,
                                onClearYouTubeSearch = viewModel::clearYouTubeSearch,
                                onPreviewYouTubeSong = { song ->
                                    viewModel.previewOnlineSong(
                                        PreviewTrackRequest(
                                            id = song.trackId,
                                            title = song.title,
                                            artist = song.artist,
                                            album = "Preview",
                                            coverUrl = song.thumbnailUrl,
                                            durationMs = song.durationMs,
                                            sourceUrl = song.watchUrl
                                        )
                                    )
                                },
                                onDownloadYouTubeSong = viewModel::downloadExtractedYouTubeSong,
                                onLoadYouTubePlaylist = viewModel::loadPlaylistFromYouTubeSong,
                                onPreviewOnlineTrack = viewModel::previewOnlineSong,
                                onDownloadOnlineTrack = viewModel::downloadOnlineTrack,
                                onOpenOnlineCollection = { item ->
                                    viewModel.openCollectionPreview(item.sourceUrl, isSpotify = item.isSpotifyNative)
                                },
                                downloadedTracks = downloadedTracks,
                                downloadedBySpotifyId = downloadedBySpotifyId,
                                activeDownloadIds = activeDownloadIds,
                                spotifyUrlInput = spotifyUrlInput,
                                onSpotifyUrlChange = viewModel::updateSpotifyUrlInput,
                                onClearSpotifyPreview = viewModel::clearSpotifyPreview,
                                onStartSpotifyImport = viewModel::startSpotifyImport,
                                onPreviewSpotifyTrack = { track, albumName ->
                                    viewModel.previewOnlineSong(
                                        PreviewTrackRequest(
                                            id = track.trackId,
                                            title = track.title,
                                            artist = track.artist,
                                            album = albumName,
                                            coverUrl = track.coverUrl,
                                            durationMs = track.durationMs,
                                            sourceUrl = track.trackUrl.ifBlank { track.uri },
                                            spotifyPreviewUrl = track.previewUrl
                                        )
                                    )
                                },
                                onDownloadSpotifySingleTrack = viewModel::downloadPreviewSingleTrack,
                                spotifyLinkPreviewState = spotifyPreview,
                                activeDownloads = activeDownloads,
                                onOpenDownloadsScreen = { navState.navigateInActiveTab(AppDestination.Downloads) },
                                localSearchQuery = searchQuery,
                                onLocalSearchQueryChange = viewModel::setSearchQuery,
                                localSearchResults = searchResults,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onPlayTrack = viewModel::playTrack,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { trackForPlaylistDialog = it },
                                finderInput = finderInput,
                                finderState = finderState,
                                onFinderInputChange = viewModel::updateFinderInput,
                                onFindSong = viewModel::findSongFromLink,
                                onClearFinder = viewModel::clearFinder,
                                onPickFinderVideo = { finderVideoPicker.launch("video/*") },
                                onPreviewFinderCandidate = viewModel::previewFinderCandidate,
                                onDownloadFinderCandidate = viewModel::downloadFinderCandidate
                            )

                            BottomTab.PLAYLISTS -> PlaylistsScreen(
                                playlists = allPlaylists,
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onOpenPlaylist = { navState.navigateInActiveTab(AppDestination.PlaylistDetail(it)) },
                                onPlayPlaylist = viewModel::playPlaylist
                            )

                            BottomTab.LIBRARY -> LibraryScreen(
                                activeFilter = libraryFilter,
                                onFilterChange = viewModel::setLibraryFilter,
                                sortOrder = sortOrder,
                                onSortOrderChange = viewModel::setSortOrder,
                                allTracks = allTracks,
                                downloadedTracks = downloadedTracks,
                                localTracks = localTracks,
                                playlists = allPlaylists,
                                importedPlaylists = importedPlaylists,
                                artists = artists,
                                albums = albums,
                                folders = folders,
                                activeDownloads = activeDownloads,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onPlayTrack = viewModel::playTrack,
                                onPlayQueue = { list, shuffle -> viewModel.playQueue(list, 0, shuffle) },
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { trackForPlaylistDialog = it },
                                onDeleteTracks = viewModel::deleteTracks,
                                onShareTrack = viewModel::shareTrack,
                                onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                onOpenPlaylist = { navState.navigateInActiveTab(AppDestination.PlaylistDetail(it)) },
                                onOpenArtist = { navState.navigateInActiveTab(AppDestination.CollectionDetail("artist", it, it)) },
                                onOpenAlbum = { navState.navigateInActiveTab(AppDestination.CollectionDetail("album", it, it)) },
                                onOpenFolder = { path, name -> navState.navigateInActiveTab(AppDestination.CollectionDetail("folder", path, name)) },
                                onOpenDownloadsScreen = { navState.navigateInActiveTab(AppDestination.Downloads) }
                            )
                        }

                        is AppDestination.PlaylistDetail -> {
                            val playlist by viewModel.observePlaylist(activeDest.playlistId)
                                .collectAsStateWithLifecycle(initialValue = null)
                            val tracks by viewModel.observePlaylistTracks(activeDest.playlistId)
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            PlaylistDetailScreen(
                                playlist = playlist,
                                tracks = tracks,
                                allLibraryTracks = allTracks,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onBack = { navState.popCurrentScreen() },
                                onPlayQueue = viewModel::playQueue,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { trackForPlaylistDialog = it },
                                onAddTracksToThisPlaylist = { ids ->
                                    viewModel.addTracksToPlaylist(activeDest.playlistId, ids)
                                },
                                onRemoveFromPlaylist = { trackId ->
                                    viewModel.removeTrackFromPlaylist(activeDest.playlistId, trackId)
                                },
                                onRemoveTracksFromPlaylist = { ids ->
                                    viewModel.removeTracksFromPlaylist(activeDest.playlistId, ids)
                                },
                                onResyncSpotify = viewModel::resyncSpotifyPlaylist,
                                onDeletePlaylist = {
                                    viewModel.deletePlaylist(activeDest.playlistId)
                                    navState.popCurrentScreen()
                                },
                                onReorder = { ids -> viewModel.reorderPlaylist(activeDest.playlistId, ids) },
                                onSharePlaylist = { viewModel.sharePlaylist(activeDest.playlistId) },
                                onShareTrack = viewModel::shareTrack
                            )
                        }

                        is AppDestination.CollectionDetail -> {
                            val flow = remember(activeDest.type, activeDest.value) {
                                when (activeDest.type) {
                                    "artist" -> viewModel.observeTracksForArtist(activeDest.value)
                                    "album" -> viewModel.observeTracksForAlbum(activeDest.value)
                                    else -> viewModel.observeTracksForFolder(activeDest.value)
                                }
                            }
                            val tracks by flow.collectAsStateWithLifecycle(initialValue = emptyList())
                            CollectionDetailScreen(
                                title = activeDest.label,
                                subtitle = "${activeDest.type.replaceFirstChar { it.uppercase() }} • ${tracks.size} songs",
                                tracks = tracks,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onBack = { navState.popCurrentScreen() },
                                onPlayQueue = viewModel::playQueue,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { trackForPlaylistDialog = it },
                                onDeleteTracks = viewModel::deleteTracks,
                                onShareTrack = viewModel::shareTrack
                            )
                        }

                        AppDestination.Downloads -> DownloadsScreen(
                            jobs = allDownloadJobs,
                            isIgnoringBatteryOptimizations = isIgnoringBattery,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted,
                            onBack = { navState.popCurrentScreen() },
                            onRetryJob = viewModel::retryDownloadJob,
                            onRetryAllFailed = viewModel::retryAllFailedDownloads,
                            onClearCompleted = viewModel::clearCompletedDownloads
                        )

                        AppDestination.Settings -> SettingsScreen(
                            settings = scannerSettings,
                            scanState = scanState,
                            isIgnoringBatteryOptimizations = isIgnoringBattery,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted,
                            onMinDurationChange = viewModel::setMinDurationSeconds,
                            onExcludeVoiceChange = viewModel::setExcludeVoiceClips,
                            onConcurrencyChange = viewModel::setMaxConcurrentDownloads,
                            onRescanNow = viewModel::rescanStorage,
                            selectedThemeId = themeId,
                            onThemeChange = viewModel::setThemeId,
                            onOpenFeedback = { type -> feedbackRequest = type to 0 },
                            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                            onOpenLink = openLink,
                            onBack = { navState.popCurrentScreen() }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = nowPlayingExpanded && playbackState.currentTrack != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            val previewId = playbackState.previewRequest?.id
            val isPreviewDownloaded = previewId != null && downloadedBySpotifyId.containsKey(previewId)
            val isPreviewDownloading = previewId != null && previewId in activeDownloadIds
            NowPlayingScreen(
                state = playbackState,
                positionMsFlow = viewModel.playbackPositionMs,
                durationMsFlow = viewModel.playbackDurationMs,
                lyricsState = lyricsState,
                isPreviewDownloaded = isPreviewDownloaded,
                isPreviewDownloading = isPreviewDownloading,
                equalizerState = equalizerState,
                onDismiss = { nowPlayingExpanded = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onSeekTo = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onDownloadPreview = viewModel::downloadCurrentPreview,
                onShareTrack = viewModel::shareTrack,
                onSkipToQueueIndex = viewModel::skipToQueueIndex,
                onSetSleepTimer = viewModel::setSleepTimer,
                onEqualizerEnabled = viewModel::setEqualizerEnabled,
                onEqualizerBandChange = viewModel::setEqualizerBand,
                onEqualizerPreset = viewModel::useEqualizerPreset
            )
        }

        val activeWebUrl = webExplorerUrl
        if (activeWebUrl != null) {
            SpotifyWebExplorerOverlay(
                initialUrl = activeWebUrl,
                onClose = viewModel::closeSpotifyWebExplorer,
                onImportSpotifyUrl = viewModel::importFromWebExplorer,
                onImportLikedTracksJson = viewModel::importLikedSongsFromWebJson,
                onPickLikedExportFile = { likedExportFileLauncher.launch(arrayOf("*/*")) }
            )
        }
    }

    CollectionPreviewBottomSheet(
        previewState = collectionPreview,
        onDismiss = viewModel::dismissCollectionPreview,
        onImportAll = viewModel::importFromCollectionPreview,
        onPreviewTrack = { track, albumName ->
            viewModel.previewOnlineSong(
                PreviewTrackRequest(
                    id = track.trackId,
                    title = track.title,
                    artist = track.artist,
                    album = albumName,
                    coverUrl = track.coverUrl,
                    durationMs = track.durationMs,
                    sourceUrl = track.trackUrl.ifBlank { track.uri },
                    spotifyPreviewUrl = track.previewUrl
                )
            )
        },
        onDownloadSingleTrack = { track, _ -> viewModel.downloadPreviewSingleTrack(track) }
    )

    YouTubeExtractorBottomSheet(
        visible = showYouTubeExtractor,
        urlInput = youtubeUrlInput,
        extractState = youtubeExtractState,
        onUrlChange = viewModel::updateYouTubeUrlInput,
        onExtract = viewModel::extractYouTubeLink,
        onPreviewSong = { song ->
            viewModel.previewOnlineSong(
                PreviewTrackRequest(
                    id = song.trackId,
                    title = song.title,
                    artist = song.artist,
                    album = "Preview",
                    coverUrl = song.thumbnailUrl,
                    durationMs = song.durationMs,
                    sourceUrl = song.watchUrl
                )
            )
        },
        onDownloadSong = viewModel::downloadExtractedYouTubeSong,
        onLoadPlaylist = viewModel::loadPlaylistFromYouTubeSong,
        onDismiss = viewModel::closeYouTubeExtractor
    )

    feedbackRequest?.let { (type, stars) ->
        FeedbackSheet(
            initialType = type,
            initialRating = stars,
            sending = feedbackSending,
            onSend = { report -> viewModel.sendFeedback(report) { feedbackRequest = null } },
            onOpenGithub = {
                openLink(FeedbackClient.githubIssueUrl(FeedbackReport(type = type), FeedbackClient.deviceInfo()))
                feedbackRequest = null
            },
            onDismiss = { feedbackRequest = null }
        )
    }

    val updateForSheet = availableUpdate
    if (showWhatsNew && updateForSheet != null) {
        WhatsNewSheet(
            update = updateForSheet,
            onUpdate = {
                showWhatsNew = false
                viewModel.startUpdate()
            },
            onDismiss = { showWhatsNew = false }
        )
    }

    if (updateState is UpdateState.NeedsPermission) {
        InstallPermissionDialog(
            onOpenSettings = viewModel::openInstallPermissionSettings,
            onDismiss = viewModel::clearUpdateError
        )
    }

    if (pendingCrash != null) {
        CrashReportDialog(
            onSend = viewModel::sendCrashReport,
            onDismiss = viewModel::discardCrashReport
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name, desc ->
                viewModel.createPlaylist(name, desc, trackForPlaylistDialog?.trackId)
                trackForPlaylistDialog = null
                showCreatePlaylistDialog = false
            }
        )
    }

    val pendingTrack = trackForPlaylistDialog
    if (pendingTrack != null && !showCreatePlaylistDialog) {
        AddToPlaylistDialog(
            track = pendingTrack,
            playlists = allPlaylists,
            onDismiss = { trackForPlaylistDialog = null },
            onSelectPlaylist = { plId ->
                viewModel.addTrackToPlaylist(plId, pendingTrack)
                trackForPlaylistDialog = null
            },
            onCreateNew = { showCreatePlaylistDialog = true }
        )
    }
}
