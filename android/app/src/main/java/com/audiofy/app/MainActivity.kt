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
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.ui.graphics.Color
import com.audiofy.app.ui.glass.AquaBackground
import com.audiofy.app.ui.glass.GlassNavBar
import com.audiofy.app.ui.glass.NavItem
import com.audiofy.app.ui.glass.rememberEffects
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
import com.audiofy.app.ui.screens.NowPlayingScreen
import com.audiofy.app.ui.screens.PlaylistDetailScreen
import com.audiofy.app.ui.screens.SearchImportScreen
import com.audiofy.app.ui.screens.SongActions
import com.audiofy.app.data.recs.RowFeed
import com.audiofy.app.ui.screens.ExploreRowScreen
import com.audiofy.app.ui.screens.YourLibraryScreen
import com.audiofy.app.ui.screens.LibrarySort
import com.audiofy.app.ui.screens.SettingsScreen
import com.audiofy.app.ui.screens.SpotifyWebExplorerOverlay
import com.audiofy.app.ui.screens.YouTubeExtractorBottomSheet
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
import com.audiofy.app.data.taste.MusicTaste
import com.audiofy.app.data.taste.TasteOption
import com.audiofy.app.ui.screens.TasteOnboardingScreen
import com.audiofy.app.data.recs.NowPlayingRecsPicker
import com.audiofy.app.ui.viewmodel.exploreCategoryRowId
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
            val reduceEffects by viewModel.reduceEffects.collectAsStateWithLifecycle()
            LaunchedEffect(palette) { applySystemBars(palette) }
            val tasteOnboardingDone by viewModel.tasteOnboardingDone.collectAsStateWithLifecycle()
            AudiofyTheme(palette = palette, effects = rememberEffects(reduceEffects)) {
                if (!tasteOnboardingDone) {
                    // First open (new installs and updates alike): ask what they listen to, once.
                    // The app (and its permission prompts) starts after this.
                    TastePicker(
                        viewModel = viewModel,
                        fromSettings = false,
                        onDone = viewModel::saveTaste,
                        onClose = viewModel::skipTasteOnboarding
                    )
                } else {
                    AudiofyRoot(
                        viewModel = viewModel,
                        pendingSharedUrl = pendingSharedSpotifyUrl.value,
                        onConsumeSharedUrl = { pendingSharedSpotifyUrl.value = null }
                    )
                }
            }
        }
    }

    /** Transparent bars: the water background runs under the status and navigation bars. */
    private fun applySystemBars(palette: AudiofyPalette) {
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (palette.isLight) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear),
            navigationBarStyle = if (palette.isLight) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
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

    // Settings → Backup: the user picks where the file goes / which file to restore
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportLibrary(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restoreLibrary(uri)
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    // Android 8–9 save downloads to the public Music folder with the File API: that needs write access
    val needsWritePermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
    val storagePermissions = if (needsWritePermission) {
        arrayOf(audioPermission, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    } else {
        arrayOf(audioPermission)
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
            if (needsWritePermission &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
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
    val librarySort by viewModel.librarySort.collectAsStateWithLifecycle()
    val libraryGrid by viewModel.libraryGrid.collectAsStateWithLifecycle()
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
    val downloadedBySpotifyId by viewModel.downloadedBySpotifyId.collectAsStateWithLifecycle()
    val activeDownloadIds by viewModel.activeDownloadIds.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val importedPlaylists by viewModel.importedPlaylists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val allDownloadJobs by viewModel.allDownloadJobs.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloadJobs.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val spotifyUrlInput by viewModel.spotifyUrlInput.collectAsStateWithLifecycle()
    val spotifyPreview by viewModel.spotifyPreview.collectAsStateWithLifecycle()
    val exploreState by viewModel.exploreState.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val searchDiscovery by viewModel.searchDiscovery.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val exploreFeed by viewModel.exploreFeed.collectAsStateWithLifecycle()
    val exploreCategories by viewModel.exploreCategories.collectAsStateWithLifecycle()
    val homePlaylists by viewModel.homePlaylists.collectAsStateWithLifecycle()
    val libraryArtists by viewModel.artists.collectAsStateWithLifecycle()
    val musicTaste by viewModel.musicTaste.collectAsStateWithLifecycle()
    val reduceEffectsSetting by viewModel.reduceEffects.collectAsStateWithLifecycle()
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
    // Songs waiting for "Add to playlist" (one from a ⋮ menu, or many from multi-select)
    var tracksForPlaylistDialog by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
    // Heart / add-to-playlist on any song in Search and Explore (streamed or downloaded)
    val songActions = remember(likedSongs) {
        SongActions(
            isLiked = { likedSongs.contains(it) },
            onToggleLike = viewModel::toggleLiked,
            onAddToPlaylist = { tracksForPlaylistDialog = listOf(it) }
        )
    }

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
    BackHandler(enabled = showCreatePlaylistDialog || tracksForPlaylistDialog.isNotEmpty()) {
        showCreatePlaylistDialog = false
        tracksForPlaylistDialog = emptyList()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AquaBackground()
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column(
                    modifier = Modifier.navigationBarsPadding()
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
                            onDownloadPreview = viewModel::downloadCurrentPreview,
                            onAddToPlaylist = { tracksForPlaylistDialog = listOf(currentTrack) },
                            isLiked = likedSongs.contains(currentTrack),
                            onToggleLike = { viewModel.toggleLiked(currentTrack) },
                            onSkipNext = viewModel::skipNext
                        )
                    }

                    GlassNavBar(
                        items = BottomTab.entries.map { tab ->
                            when (tab) {
                                BottomTab.HOME -> NavItem(tab.label, Icons.Outlined.Home, Icons.Rounded.Home)
                                BottomTab.EXPLORE -> NavItem(tab.label, Icons.Outlined.Explore, Icons.Rounded.Explore)
                                BottomTab.SEARCH -> NavItem(tab.label, Icons.Rounded.Search, Icons.Rounded.Search)
                                BottomTab.LIBRARY -> NavItem(tab.label, Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic)
                            }
                        },
                        selectedIndex = navState.selectedTab.ordinal,
                        onSelect = { navState.selectTab(BottomTab.entries[it]) }
                    )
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
                            BottomTab.HOME -> {
                                // First-day songs: the first category picked in the taste picker
                                val starterCategory = musicTaste.exploreCategories.firstOrNull()
                                val starterPage = starterCategory?.let { exploreCategories.pages[it] }
                                HomeScreen(
                                    hasStoragePermission = hasAudioPermission,
                                    onRequestStoragePermission = {
                                        permissionLauncher.launch(storagePermissions)
                                    },
                                    isScanning = scanState.isScanning,
                                    onRescanStorage = viewModel::rescanStorage,
                                    homePlaylists = homePlaylists,
                                    recentlyPlayed = recentlyPlayed,
                                    activeDownloads = activeDownloads,
                                    recommendations = recommendations,
                                    starterTitle = starterCategory?.let { "Top ${it.label} songs" },
                                    starterSongs = starterPage?.songs.orEmpty().take(15)
                                        .map { NowPlayingRecsPicker.toHighlight(it, starterCategory?.label.orEmpty()) },
                                    starterLoading = starterPage?.isLoading == true,
                                    downloadedTracks = downloadedTracks,
                                    downloadedBySpotifyId = downloadedBySpotifyId,
                                    activeDownloadIds = activeDownloadIds,
                                    onPlayTrack = viewModel::playTrack,
                                    onPreviewTrack = viewModel::previewOnlineSong,
                                    onDownloadHighlight = viewModel::downloadExploreHighlight,
                                    onNotInterested = viewModel::notInterestedInRecommendation,
                                    onOpenPlaylist = { navState.navigateInActiveTab(AppDestination.PlaylistDetail(it)) },
                                    onOpenDownloadsScreen = { navState.navigateInActiveTab(AppDestination.Downloads) },
                                    onOpenSettings = { navState.navigateInActiveTab(AppDestination.Settings) },
                                    songActions = songActions,
                                    onViewAllRow = { row ->
                                        viewModel.openExploreRow(row.id)
                                        navState.navigateInActiveTab(AppDestination.ExploreRow(row.id, row.title))
                                    },
                                    onShown = viewModel::prefetchHomeStarter
                                )
                            }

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
                                onPlayTrack = viewModel::playTrack,
                                recommendations = recommendations,
                                onNotInterested = viewModel::notInterestedInRecommendation,
                                feed = exploreFeed,
                                onLoadMore = viewModel::loadMoreExplore,
                                onRefresh = viewModel::refreshExplore,
                                onStreamTrack = viewModel::streamTrack,
                                onDownloadTrack = viewModel::downloadTrack,
                                onOpenOnlineCollection = { item ->
                                    viewModel.openCollectionPreview(item.sourceUrl, isSpotify = item.isSpotifyNative)
                                },
                                songActions = songActions,
                                onViewAllRow = { row ->
                                    viewModel.openExploreRow(row.id)
                                    navState.navigateInActiveTab(AppDestination.ExploreRow(row.id, row.title))
                                },
                                categoryFeed = exploreCategories,
                                onSelectCategory = viewModel::selectExploreCategory,
                                onRefreshCategory = viewModel::refreshExploreCategory,
                                onSyncCategoryChips = viewModel::syncExploreCategoryChips,
                                onViewAllCategory = { category ->
                                    val rowId = exploreCategoryRowId(category)
                                    viewModel.openExploreRow(rowId)
                                    navState.navigateInActiveTab(AppDestination.ExploreRow(rowId, category.label))
                                }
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
                                onPreviewOnlineTrack = viewModel::previewSearchResult,
                                onDownloadOnlineTrack = viewModel::downloadSearchResult,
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
                                onPlayTrack = viewModel::playTrack,
                                searchSuggestions = searchSuggestions,
                                recentSearches = recentSearches,
                                onSuggestionClick = viewModel::searchSuggestion,
                                discovery = searchDiscovery,
                                onSearchShown = viewModel::onSearchShown,
                                songActions = songActions,
                                finderInput = finderInput,
                                finderState = finderState,
                                onFinderInputChange = viewModel::updateFinderInput,
                                onFindSong = viewModel::findSongFromLink,
                                onClearFinder = viewModel::clearFinder,
                                onPickFinderVideo = { finderVideoPicker.launch("video/*") },
                                onPreviewFinderCandidate = viewModel::previewFinderCandidate,
                                onDownloadFinderCandidate = viewModel::downloadFinderCandidate,
                                onPreviewFinderSuggestion = viewModel::previewFinderSuggestion,
                                onDownloadFinderSuggestion = viewModel::downloadFinderSuggestion,
                                onSearchWordsHeard = viewModel::searchWordsHeard
                            )

                            BottomTab.LIBRARY -> YourLibraryScreen(
                                playlists = allPlaylists,
                                allTracks = allTracks,
                                sort = LibrarySort.byId(librarySort),
                                isGrid = libraryGrid,
                                onSortChange = { viewModel.setLibrarySort(it.id) },
                                onGridChange = viewModel::setLibraryGrid,
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onOpenCollection = { type, value, label ->
                                    navState.navigateInActiveTab(AppDestination.CollectionDetail(type, value, label))
                                },
                                onOpenPlaylist = { navState.navigateInActiveTab(AppDestination.PlaylistDetail(it)) },
                                onPlayPlaylist = { id, shuffle -> viewModel.playPlaylist(id, shuffle) },
                                onPlayAllSongs = { shuffle -> viewModel.playQueue(allTracks, shuffle = shuffle) },
                                artists = libraryArtists,
                                albums = albums
                            )
                        }

                        is AppDestination.PlaylistDetail -> {
                            // Remember the flows: a new Flow on every recomposition restarts the
                            // collection and briefly empties the list, which cancelled drag-to-reorder
                            val playlistFlow = remember(activeDest.playlistId) { viewModel.observePlaylist(activeDest.playlistId) }
                            val tracksFlow = remember(activeDest.playlistId) { viewModel.observePlaylistTracks(activeDest.playlistId) }
                            val playlist by playlistFlow.collectAsStateWithLifecycle(initialValue = null)
                            val tracks by tracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                            PlaylistDetailScreen(
                                playlist = playlist,
                                tracks = tracks,
                                allLibraryTracks = allTracks,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onBack = { navState.popCurrentScreen() },
                                onPlayQueue = viewModel::playQueue,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { tracksForPlaylistDialog = listOf(it) },
                                onAddSelectedToPlaylist = { tracksForPlaylistDialog = it },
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
                                onShareTrack = viewModel::shareTrack,
                                onDownloadTrack = viewModel::downloadTrack
                            )
                        }

                        is AppDestination.CollectionDetail -> {
                            val flow = remember(activeDest.type, activeDest.value) {
                                when (activeDest.type) {
                                    "artist" -> viewModel.observeTracksForArtist(activeDest.value)
                                    "album" -> viewModel.observeTracksForAlbum(activeDest.value)
                                    "downloads" -> viewModel.sortedDownloadedTracks
                                    "local" -> viewModel.sortedLocalTracks
                                    "all" -> viewModel.sortedAllTracks
                                    else -> viewModel.observeTracksForFolder(activeDest.value)
                                }
                            }
                            val tracks by flow.collectAsStateWithLifecycle(initialValue = emptyList())
                            CollectionDetailScreen(
                                title = activeDest.label,
                                subtitle = when (activeDest.type) {
                                    "downloads", "local", "all" -> "Collection • ${tracks.size} songs"
                                    else -> "${activeDest.type.replaceFirstChar { it.uppercase() }} • ${tracks.size} songs"
                                },
                                tracks = tracks,
                                currentPlayingTrackId = playbackState.currentTrack?.trackId,
                                onBack = { navState.popCurrentScreen() },
                                onPlayQueue = viewModel::playQueue,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { tracksForPlaylistDialog = listOf(it) },
                                onAddSelectedToPlaylist = { tracksForPlaylistDialog = it },
                                onDeleteTracks = viewModel::deleteTracks,
                                onShareTrack = viewModel::shareTrack,
                                sortOrder = sortOrder.takeIf { activeDest.type in setOf("downloads", "local", "all") },
                                onSortChange = viewModel::setSortOrder
                            )
                        }

                        is AppDestination.ExploreRow -> {
                            val rowFeed by viewModel.rowFeed.collectAsStateWithLifecycle()
                            // After the app was restored, reopen the row from the current recommendations
                            LaunchedEffect(activeDest.rowId) {
                                if (rowFeed.rowId != activeDest.rowId) viewModel.openExploreRow(activeDest.rowId)
                            }
                            ExploreRowScreen(
                                feed = if (rowFeed.rowId == activeDest.rowId) rowFeed else RowFeed(),
                                title = activeDest.title,
                                downloadedTracks = downloadedTracks,
                                activeSpotifyIds = activeDownloadIds,
                                onBack = { navState.popCurrentScreen() },
                                onLoadMore = viewModel::loadMoreRow,
                                onRefresh = viewModel::refreshRow,
                                onStreamTrack = viewModel::streamTrack,
                                onPlayAll = { tracks -> viewModel.playQueue(tracks) },
                                onDownloadTrack = viewModel::downloadTrack,
                                songActions = songActions
                            )
                        }

                        AppDestination.Downloads -> DownloadsScreen(
                            jobs = allDownloadJobs,
                            isIgnoringBatteryOptimizations = isIgnoringBattery,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted,
                            onBack = { navState.popCurrentScreen() },
                            onRetryJob = viewModel::retryDownloadJob,
                            onRetryAllFailed = viewModel::retryAllFailedDownloads,
                            onClearCompleted = viewModel::clearCompletedDownloads,
                            onCancelJob = viewModel::cancelDownload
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
                            reduceEffects = reduceEffectsSetting,
                            onReduceEffectsChange = viewModel::setReduceEffects,
                            onOpenFeedback = { type -> feedbackRequest = type to 0 },
                            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                            onOpenLink = openLink,
                            onBack = { navState.popCurrentScreen() },
                            tasteSummary = tasteSummary(musicTaste),
                            onEditTaste = viewModel::openTasteEditor,
                            onBackupLibrary = { backupLauncher.launch("Audiofy backup ${java.time.LocalDate.now()}.json") },
                            onRestoreLibrary = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                            onWifiOnlyChange = viewModel::setWifiOnlyDownloads
                        )
                    }
                }
            }
        }

        // Settings → Your music taste
        val showTasteEditor by viewModel.showTasteEditor.collectAsStateWithLifecycle()
        if (showTasteEditor) {
            BackHandler { viewModel.closeTasteEditor() }
            TastePicker(
                viewModel = viewModel,
                fromSettings = true,
                onDone = { taste ->
                    viewModel.saveTaste(taste)
                    viewModel.closeTasteEditor()
                },
                onClose = viewModel::closeTasteEditor
            )
        }

        AnimatedVisibility(
            visible = nowPlayingExpanded && playbackState.currentTrack != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            val previewId = playbackState.previewRequest?.id
            val isPreviewDownloaded = previewId != null && downloadedBySpotifyId.containsKey(previewId)
            val isPreviewDownloading = previewId != null && previewId in activeDownloadIds
            // Collected only while the player is open, so recommendations load only then
            val nowPlayingRecs by viewModel.nowPlayingRecs.collectAsStateWithLifecycle()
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
                onEqualizerPreset = viewModel::useEqualizerPreset,
                isLiked = likedSongs.contains(playbackState.currentTrack),
                onToggleLike = { playbackState.currentTrack?.let(viewModel::toggleLiked) },
                recs = nowPlayingRecs,
                downloadedTracks = downloadedTracks,
                downloadedBySpotifyId = downloadedBySpotifyId,
                activeDownloadIds = activeDownloadIds,
                onPreviewTrack = viewModel::previewOnlineSong,
                onDownloadRec = viewModel::downloadExploreHighlight,
                onPlayTrack = viewModel::playTrack,
                onNotInterested = viewModel::notInterestedInRecommendation,
                songActions = songActions,
                onRefetchLyrics = viewModel::refetchLyrics
            )
        }

        // Messages ("Added to Liked Songs", "Sleep timer set") must show above the open player too
        if (nowPlayingExpanded && playbackState.currentTrack != null) {
            SnackbarHost(
                snackbarHostState,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(androidx.compose.ui.unit.Dp(16f))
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
        onDownloadSingleTrack = { track, _ -> viewModel.downloadPreviewSingleTrack(track) },
        onPlayAll = viewModel::streamCollection,
        onAddTrackToPlaylist = { track, meta -> tracksForPlaylistDialog = listOf(viewModel.streamTrackOf(track, meta)) }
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
            onUseBrowser = viewModel::updateViaBrowser,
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
                viewModel.createPlaylist(name, desc, initialTracks = tracksForPlaylistDialog)
                tracksForPlaylistDialog = emptyList()
                showCreatePlaylistDialog = false
            }
        )
    }

    val pendingTracks = tracksForPlaylistDialog
    if (pendingTracks.isNotEmpty() && !showCreatePlaylistDialog) {
        AddToPlaylistDialog(
            tracks = pendingTracks,
            playlists = allPlaylists,
            onDismiss = { tracksForPlaylistDialog = emptyList() },
            onSelectPlaylist = { plId ->
                viewModel.addTrackEntitiesToPlaylist(plId, pendingTracks)
                tracksForPlaylistDialog = emptyList()
            },
            onCreateNew = { showCreatePlaylistDialog = true }
        )
    }
}

/** The taste picker wired to the ViewModel (first open, and Settings → Your music taste). */
@Composable
private fun TastePicker(
    viewModel: AudiofyViewModel,
    fromSettings: Boolean,
    onDone: (MusicTaste) -> Unit,
    onClose: () -> Unit
) {
    val taste by viewModel.musicTaste.collectAsStateWithLifecycle()
    val images by viewModel.artistImages.collectAsStateWithLifecycle()
    TasteOnboardingScreen(
        initial = taste,
        artistImages = images,
        imageKey = viewModel::artistImageKey,
        onNeedImages = viewModel::fetchArtistImages,
        onDone = onDone,
        onSkip = onClose,
        fromSettings = fromSettings
    )
}

/** Settings line for the taste picker: "Bollywood / Hindi, Hip-Hop / Rap · 3 artists". */
private fun tasteSummary(taste: MusicTaste): String {
    if (taste.isEmpty) return ""
    val chips = TasteOption.entries.filter { it in taste.options }.joinToString(", ") { it.label }
    val artists = taste.artists.size.takeIf { it > 0 }?.let { " · $it artist${if (it == 1) "" else "s"}" }.orEmpty()
    return chips + artists
}
