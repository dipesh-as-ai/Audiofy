package com.audiofy.app

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.LibraryFilter
import com.audiofy.app.ui.components.AddToPlaylistDialog
import com.audiofy.app.ui.components.CreatePlaylistDialog
import com.audiofy.app.ui.components.MiniPlayerBar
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
import com.audiofy.app.ui.theme.AudiofyTheme
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.viewmodel.AudiofyViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.net.URLDecoder
import java.net.URLEncoder

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: AudiofyViewModel by viewModels()
    private val pendingSharedSpotifyUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianSurface.toArgb())
        )
        extractSpotifyIntent(intent)

        setContent {
            AudiofyTheme {
                AudiofyRoot(
                    viewModel = viewModel,
                    pendingSharedUrl = pendingSharedSpotifyUrl.value,
                    onConsumeSharedUrl = { pendingSharedSpotifyUrl.value = null }
                )
            }
        }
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

        if (SpotifyEmbedClient.isSpotifyUrl(candidate) || YouTubeAudioResolver.isYouTubeUrl(candidate)) {
            pendingSharedSpotifyUrl.value = candidate
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val IMPORT_SEARCH = "import_search"
    const val LIBRARY = "library"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val COLLECTION_DETAIL = "collection/{type}/{value}/{label}"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"

    fun playlist(id: String) = "playlist/${encode(id)}"
    fun collection(type: String, value: String, label: String = value) =
        "collection/${encode(type)}/${encode(value)}/${encode(label)}"

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")
}

private fun decodeArg(v: String?): String =
    v?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()

@Composable
fun AudiofyRoot(
    viewModel: AudiofyViewModel,
    pendingSharedUrl: String?,
    onConsumeSharedUrl: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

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

    LaunchedEffect(pendingSharedUrl) {
        if (!pendingSharedUrl.isNullOrBlank()) {
            viewModel.handleIncomingSpotifyShare(pendingSharedUrl)
            navController.navigate(Routes.IMPORT_SEARCH) {
                launchSingleTop = true
            }
            onConsumeSharedUrl()
        }
    }

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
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
    val collectionPreview by viewModel.collectionPreview.collectAsStateWithLifecycle()
    val webExplorerUrl by viewModel.webExplorerUrl.collectAsStateWithLifecycle()
    val showYouTubeExtractor by viewModel.showYouTubeExtractor.collectAsStateWithLifecycle()
    val youtubeUrlInput by viewModel.youtubeUrlInput.collectAsStateWithLifecycle()
    val youtubeExtractState by viewModel.youtubeExtractState.collectAsStateWithLifecycle()

    var nowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackForPlaylistDialog by remember { mutableStateOf<TrackEntity?>(null) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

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
                    val currentTrack = playbackState.currentTrack
                    if (currentTrack != null) {
                        MiniPlayerBar(
                            track = currentTrack,
                            isPlaying = playbackState.isPlaying,
                            positionMs = playbackState.positionMs,
                            durationMs = playbackState.durationMs,
                            onExpand = { nowPlayingExpanded = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onToggleFavorite = { viewModel.toggleFavorite(currentTrack) }
                        )
                    }

                    NavigationBar(containerColor = ObsidianSurface) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.HOME,
                            onClick = {
                                navController.navigate(Routes.HOME) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                            label = { Text("Home") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PurpleGlow,
                                selectedTextColor = TextPrimary,
                                indicatorColor = PurplePrimary.copy(alpha = 0.22f),
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            )
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.EXPLORE,
                            onClick = {
                                navController.navigate(Routes.EXPLORE) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Rounded.Explore, contentDescription = "Explore") },
                            label = { Text("Explore") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PurpleGlow,
                                selectedTextColor = TextPrimary,
                                indicatorColor = PurplePrimary.copy(alpha = 0.22f),
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            )
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.IMPORT_SEARCH,
                            onClick = {
                                navController.navigate(Routes.IMPORT_SEARCH) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                            label = { Text("Search") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PurpleGlow,
                                selectedTextColor = TextPrimary,
                                indicatorColor = PurplePrimary.copy(alpha = 0.22f),
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            )
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.LIBRARY,
                            onClick = {
                                navController.navigate(Routes.LIBRARY) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = "Library") },
                            label = { Text("Library") },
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
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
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
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onOpenPlaylist = { navController.navigate(Routes.playlist(it)) },
                            onOpenAlbum = { navController.navigate(Routes.collection("album", it)) },
                            onOpenDownloadedTab = {
                                viewModel.setLibraryFilter(LibraryFilter.DOWNLOADED)
                                navController.navigate(Routes.LIBRARY)
                            },
                            onOpenDownloadsScreen = { navController.navigate(Routes.DOWNLOADS) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                        )
                    }

                    composable(Routes.EXPLORE) {
                        ExploreScreen(
                            state = exploreState,
                            downloadedTracks = downloadedTracks,
                            activeDownloads = activeDownloads,
                            onLoadExplore = viewModel::loadExplore,
                            onOpenSpotifyWebExplorer = { viewModel.openSpotifyWebExplorer(null) },
                            onOpenCollectionPreview = { url -> viewModel.openCollectionPreview(url, isSpotify = true) },
                            onDownloadChartTrack = viewModel::downloadChartTrack,
                            onPlayTrack = viewModel::playTrack
                        )
                    }

                    composable(Routes.IMPORT_SEARCH) {
                        SearchImportScreen(
                            onlineSearchState = onlineSearchState,
                            hasSpotifyApiKeys = scannerSettings.hasSpotifyApiCredentials,
                            onOnlineQueryChange = viewModel::updateOnlineQuery,
                            onPerformOnlineSearch = viewModel::performOnlineSearch,
                            onOpenYouTubeExtractor = { query ->
                                val prefill = if (YouTubeAudioResolver.isYouTubeUrl(query)) query else ""
                                viewModel.openYouTubeExtractor(prefill)
                            },
                            onDownloadOnlineTrack = viewModel::downloadOnlineTrack,
                            onOpenOnlineCollection = { item ->
                                viewModel.openCollectionPreview(item.sourceUrl, isSpotify = item.isSpotifyNative)
                            },
                            downloadedTracks = downloadedTracks,
                            spotifyUrlInput = spotifyUrlInput,
                            onSpotifyUrlChange = viewModel::updateSpotifyUrlInput,
                            onFetchPreview = viewModel::fetchSpotifyPreview,
                            onClearPreview = viewModel::clearSpotifyPreview,
                            onStartImport = viewModel::startSpotifyImport,
                            previewState = spotifyPreview,
                            activeDownloads = activeDownloads,
                            onOpenDownloadsScreen = { navController.navigate(Routes.DOWNLOADS) },
                            searchQuery = searchQuery,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            searchResults = searchResults,
                            currentPlayingTrackId = playbackState.currentTrack?.trackId,
                            onPlayTrack = viewModel::playTrack,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it }
                        )
                    }

                    composable(Routes.LIBRARY) {
                        LibraryScreen(
                            activeFilter = libraryFilter,
                            onFilterChange = viewModel::setLibraryFilter,
                            sortOrder = sortOrder,
                            onSortOrderChange = viewModel::setSortOrder,
                            allTracks = viewModel.sortTracks(allTracks, sortOrder),
                            downloadedTracks = viewModel.sortTracks(downloadedTracks, sortOrder),
                            localTracks = viewModel.sortTracks(localTracks, sortOrder),
                            playlists = allPlaylists,
                            importedPlaylists = importedPlaylists,
                            artists = artists,
                            albums = albums,
                            folders = folders,
                            activeDownloads = activeDownloads,
                            currentPlayingTrackId = playbackState.currentTrack?.trackId,
                            onPlayTrack = viewModel::playTrack,
                            onPlayQueue = { list, shuffle -> viewModel.playQueue(list, 0, shuffle) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                            onOpenPlaylist = { navController.navigate(Routes.playlist(it)) },
                            onOpenArtist = { navController.navigate(Routes.collection("artist", it)) },
                            onOpenAlbum = { navController.navigate(Routes.collection("album", it)) },
                            onOpenFolder = { path, name -> navController.navigate(Routes.collection("folder", path, name)) },
                            onOpenDownloadsScreen = { navController.navigate(Routes.DOWNLOADS) }
                        )
                    }

                    composable(
                        route = Routes.PLAYLIST_DETAIL,
                        arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                    ) { entry ->
                        val playlistId = decodeArg(entry.arguments?.getString("playlistId"))
                        val playlist by viewModel.observePlaylist(playlistId).collectAsStateWithLifecycle(initialValue = null)
                        val tracks by viewModel.observePlaylistTracks(playlistId).collectAsStateWithLifecycle(initialValue = emptyList())
                        PlaylistDetailScreen(
                            playlist = playlist,
                            tracks = tracks,
                            currentPlayingTrackId = playbackState.currentTrack?.trackId,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = viewModel::playQueue,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onRemoveFromPlaylist = { trackId -> viewModel.removeTrackFromPlaylist(playlistId, trackId) },
                            onResyncSpotify = viewModel::resyncSpotifyPlaylist,
                            onDeletePlaylist = {
                                viewModel.deletePlaylist(playlistId)
                                navController.popBackStack()
                            }
                        )
                    }

                    composable(
                        route = Routes.COLLECTION_DETAIL,
                        arguments = listOf(
                            navArgument("type") { type = NavType.StringType },
                            navArgument("value") { type = NavType.StringType },
                            navArgument("label") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val type = decodeArg(entry.arguments?.getString("type"))
                        val value = decodeArg(entry.arguments?.getString("value"))
                        val label = decodeArg(entry.arguments?.getString("label"))
                        val flow = remember(type, value) {
                            when (type) {
                                "artist" -> viewModel.observeTracksForArtist(value)
                                "album" -> viewModel.observeTracksForAlbum(value)
                                else -> viewModel.observeTracksForFolder(value)
                            }
                        }
                        val tracks by flow.collectAsStateWithLifecycle(initialValue = emptyList())
                        CollectionDetailScreen(
                            title = label,
                            subtitle = "${type.replaceFirstChar { it.uppercase() }} • ${tracks.size} songs",
                            tracks = tracks,
                            currentPlayingTrackId = playbackState.currentTrack?.trackId,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = viewModel::playQueue,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it }
                        )
                    }

                    composable(Routes.DOWNLOADS) {
                        DownloadsScreen(
                            jobs = allDownloadJobs,
                            isIgnoringBatteryOptimizations = isIgnoringBattery,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted,
                            onBack = { navController.popBackStack() },
                            onRetryJob = viewModel::retryDownloadJob,
                            onRetryAllFailed = viewModel::retryAllFailedDownloads,
                            onClearCompleted = viewModel::clearCompletedDownloads
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = scannerSettings,
                            scanState = scanState,
                            isIgnoringBatteryOptimizations = isIgnoringBattery,
                            onRequestBatteryUnrestricted = requestBatteryUnrestricted,
                            onMinDurationChange = viewModel::setMinDurationSeconds,
                            onExcludeVoiceChange = viewModel::setExcludeVoiceClips,
                            onConcurrencyChange = viewModel::setMaxConcurrentDownloads,
                            onSaveSpotifyCredentials = viewModel::setSpotifyCredentials,
                            onRescanNow = viewModel::rescanStorage,
                            onBack = { navController.popBackStack() }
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
            NowPlayingScreen(
                state = playbackState,
                equalizerState = equalizerState,
                onDismiss = { nowPlayingExpanded = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onSeekTo = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onToggleFavorite = viewModel::toggleFavorite,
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
                onImportSpotifyUrl = viewModel::importFromWebExplorer
            )
        }
    }

    CollectionPreviewBottomSheet(
        previewState = collectionPreview,
        onDismiss = viewModel::dismissCollectionPreview,
        onImportAll = viewModel::importFromCollectionPreview,
        onDownloadSingleTrack = { track, _ -> viewModel.downloadPreviewSingleTrack(track) }
    )

    YouTubeExtractorBottomSheet(
        visible = showYouTubeExtractor,
        urlInput = youtubeUrlInput,
        extractState = youtubeExtractState,
        onUrlChange = viewModel::updateYouTubeUrlInput,
        onExtract = viewModel::extractYouTubeLink,
        onDownloadSong = viewModel::downloadExtractedYouTubeSong,
        onLoadPlaylist = viewModel::loadPlaylistFromYouTubeSong,
        onDismiss = viewModel::closeYouTubeExtractor
    )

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
