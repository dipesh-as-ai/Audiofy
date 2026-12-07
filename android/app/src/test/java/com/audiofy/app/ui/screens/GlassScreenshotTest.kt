package com.audiofy.app.ui.screens

import com.audiofy.app.data.recs.RowFeed
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.recs.FeedItem
import com.audiofy.app.data.recs.ExploreFeed
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.recs.RecCandidate
import com.audiofy.app.data.recs.RecRow
import com.audiofy.app.data.recs.RecommendationsState
import com.audiofy.app.data.recs.ScoredRec
import com.audiofy.app.ui.viewmodel.ExploreUiState
import com.audiofy.app.ui.viewmodel.OnlineSearchUiState
import com.audiofy.app.ui.viewmodel.SearchEngineMode
import com.audiofy.app.ui.viewmodel.SpotifyPreviewState
import com.audiofy.app.ui.viewmodel.YouTubeExtractUiState
import com.audiofy.app.data.finder.FinderState
import com.audiofy.app.data.search.PopularArtist
import com.audiofy.app.data.search.SearchDiscovery
import com.audiofy.app.ui.components.MiniPlayerBar
import com.audiofy.app.ui.glass.AquaBackground
import com.audiofy.app.ui.glass.Effects
import com.audiofy.app.ui.glass.GlassNavBar
import com.audiofy.app.ui.glass.NavItem
import com.audiofy.app.ui.theme.AudiofyPalette
import com.audiofy.app.ui.theme.AudiofyPalettes
import com.audiofy.app.ui.theme.AudiofyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the 2.0 glass screens to PNG on the JVM, to compare side by side with the mockups in
 * `Ui reference/`. Opt-in (slow): `./gradlew testDebugUnitTest -Pscreenshots=true --tests '*GlassScreenshotTest*'`.
 * Output: app/build/screenshots/<name>.png
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xxhdpi")
class GlassScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File(System.getProperty("screenshotsDir") ?: "build/screenshots")

    @Before
    fun onlyWhenAsked() {
        assumeTrue("screenshots disabled", System.getProperty("screenshots") == "true")
        outDir.mkdirs()
        // Robolectric can't draw hardware bitmaps: give Coil a software-bitmap loader
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(context).allowHardware(false).crossfade(false).build())
    }

    @Test fun homeLight() = shot("home_light", AudiofyPalettes.GlassPaper, 0) { Home() }
    @Test fun homeDark() = shot("home_dark", AudiofyPalettes.GlassMidnight, 0) { Home() }

    @Composable
    private fun Home() {
        HomeScreen(
            hasStoragePermission = true,
            onRequestStoragePermission = {},
            isScanning = false,
            onRescanStorage = {},
            homePlaylists = Sample.playlists.take(6),
            recentlyPlayed = Sample.downloads.take(4),
            activeDownloads = emptyList(),
            recommendations = RecommendationsState(
                rows = listOf(
                    RecRow("cat_HINDI", "Hindi for you", "New Hindi songs picked from what you play", Sample.recs("h")),
                    RecRow("new_for_you", "New songs for you", "Latest from the artists you love", Sample.recs("n"), "New"),
                    RecRow("because_x", "Because you played Kesariya", "Hindi  •  Arijit Singh", Sample.recs("b"))
                ),
                isColdStart = false,
                hasLoaded = true
            ),
            starterTitle = null,
            starterSongs = emptyList(),
            starterLoading = false,
            downloadedTracks = Sample.downloads,
            downloadedBySpotifyId = emptyMap(),
            activeDownloadIds = emptySet(),
            onPlayTrack = { _, _ -> },
            onPreviewTrack = {},
            onDownloadHighlight = {},
            onNotInterested = {},
            onOpenPlaylist = {},
            onOpenDownloadsScreen = {},
            onOpenSettings = {}
        )
    }

    @Test fun exploreLight() = shot("explore_light", AudiofyPalettes.GlassPaper, 1) { Explore() }
    @Test fun exploreDark() = shot("explore_dark", AudiofyPalettes.GlassMidnight, 1) { Explore() }

    @Test fun homeSolidForest() = shot("home_solid_forest", AudiofyPalettes.SolidForest, 0) { Home() }
    @Test fun exploreSolidForest() = shot("explore_solid_forest", AudiofyPalettes.SolidForest, 1) { Explore(feedFirst = true) }
    @Test fun homeSolidMidnight() = shot("home_solid_midnight", AudiofyPalettes.SolidMidnight, 0) { Home() }
    @Test fun exploreSolidMidnight() = shot("explore_solid_midnight", AudiofyPalettes.SolidMidnight, 1) { Explore(feedFirst = true) }
    @Test fun settingsSolid() = shot("settings_solid", AudiofyPalettes.SolidForest, 0) { Settings("solid_forest") }
    @Test fun viewAllDark() = shot("view_all_dark", AudiofyPalettes.GlassMidnight, 1) {
        ExploreRowScreen(
            feed = RowFeed(
                rowId = "cat_HINDI", title = "Hindi for you", category = com.audiofy.app.data.recs.SongCategory.HINDI,
                tracks = (1..12).map { StreamTracks.fromVideo("vid0000000${it % 10}".take(10) + it, "Hindi Song $it", "Singer $it", "", 200_000) },
                isLoadingMore = true
            ),
            title = "Hindi for you", downloadedTracks = emptyList(), activeSpotifyIds = emptySet(),
            onBack = {}, onLoadMore = {}, onRefresh = {}, onStreamTrack = {}, onPlayAll = {}, onDownloadTrack = {},
            songActions = songActions
        )
    }

    @Test fun exploreFeedDark() = shot("explore_feed_dark", AudiofyPalettes.GlassMidnight, 1) { Explore(feedFirst = true) }
    @Test fun exploreFeedPaper() = shot("explore_feed_paper", AudiofyPalettes.GlassPaper, 1) { Explore(feedFirst = true) }

    private val songActions = SongActions(isLiked = { it.title.endsWith("1") }, onToggleLike = {}, onAddToPlaylist = {})

    private fun sampleFeed() = ExploreFeed(
        items = buildList {
            add(FeedItem.Header("h1", "Because you like Kesariya", "Arijit Singh"))
            (1..4).forEach { i ->
                add(FeedItem.Song("s$i", StreamTracks.fromVideo("vid0000000$i", "Related Song $i", "Artist $i", "", 200_000L + i * 1000)))
            }
            add(
                FeedItem.Collections(
                    "c1", "Playlists like Arijit Singh", "Stream them or import them",
                    (1..4).map { i -> OnlineSearchItem(id = "pl$i", title = "Mix $i", subtitle = "Playlist", coverUrl = "", entityType = SpotifyEntityType.PLAYLIST, sourceUrl = "https://music.youtube.com/playlist?list=PL$i") }
                )
            )
        },
        isLoadingMore = true
    )

    @Composable
    private fun Explore(feedFirst: Boolean = false) {
        ExploreScreen(
            state = ExploreUiState(),
            downloadedTracks = Sample.downloads,
            downloadedBySpotifyId = emptyMap(),
            activeSpotifyIds = emptySet(),
            onLoadExplore = {},
            onOpenCollectionPreview = {},
            onPreviewTrack = {},
            onDownloadChartTrack = {},
            onDownloadExploreHighlight = {},
            onPlayTrack = { _, _ -> },
            recommendations = RecommendationsState(
                rows = listOf(
                    RecRow("made_for_you", "Made for you", "A mix picked from what you play most", Sample.recs("m")),
                    RecRow(
                        "because_x", "Because you played The Hills x The Color Violet x Creepin (TikTok Remix)",
                        "by darkvidez", Sample.recs("b")
                    )
                ),
                isColdStart = false,
                hasLoaded = true
            ).let { if (feedFirst) it.copy(rows = it.rows.take(1)) else it },
            heavyRotation = if (feedFirst) emptyList() else Sample.downloads,
            feed = sampleFeed(),
            songActions = songActions,
            onViewAllRow = {}
        )
    }

    @Test fun searchLight() = shot("search_light", AudiofyPalettes.GlassPaper, 2) { Search() }
    @Test fun searchDark() = shot("search_dark", AudiofyPalettes.GlassMidnight, 2) { Search() }

    @Composable
    private fun Search() {
        SearchImportScreen(
            searchEngineMode = SearchEngineMode.SPOTIFY,
            onSearchEngineModeChange = {},
            onlineSearchState = OnlineSearchUiState(),
            youtubeSearchState = OnlineSearchUiState(),
            youtubeUrlInput = "",
            youtubeExtractState = YouTubeExtractUiState.Idle,
            onOnlineQueryChange = {},
            onPerformOnlineSearch = {},
            onOpenLikedSongsWeb = {},
            onPickLikedSongsFile = {},
            onYouTubeQueryChange = {},
            onSubmitYouTubeSearchOrLink = {},
            onClearYouTubeSearch = {},
            onPreviewYouTubeSong = {},
            onDownloadYouTubeSong = {},
            onLoadYouTubePlaylist = {},
            onPreviewOnlineTrack = {},
            onDownloadOnlineTrack = {},
            onOpenOnlineCollection = {},
            downloadedTracks = Sample.downloads,
            downloadedBySpotifyId = emptyMap(),
            activeDownloadIds = emptySet(),
            spotifyUrlInput = "",
            onSpotifyUrlChange = {},
            onClearSpotifyPreview = {},
            onStartSpotifyImport = {},
            onPreviewSpotifyTrack = { _, _ -> },
            onDownloadSpotifySingleTrack = {},
            spotifyLinkPreviewState = SpotifyPreviewState.Idle,
            activeDownloads = emptyList(),
            onOpenDownloadsScreen = {},
            onPlayTrack = { _, _ -> },
            finderInput = "",
            finderState = FinderState.Idle,
            onFinderInputChange = {},
            onFindSong = {},
            onClearFinder = {},
            onPickFinderVideo = {},
            onPreviewFinderCandidate = { _, _ -> },
            onDownloadFinderCandidate = { _, _ -> },
            discovery = SearchDiscovery(
                artists = Sample.downloads.take(4).map { PopularArtist(it.artist, it.artworkUri) }
            )
        )
    }

    @Test fun libraryLight() = shot("library_light", AudiofyPalettes.GlassPaper, 3) { Library() }
    @Test fun libraryDark() = shot("library_dark", AudiofyPalettes.GlassMidnight, 3) { Library() }

    @Composable
    private fun Library() {
        YourLibraryScreen(
            playlists = Sample.playlists,
            allTracks = Sample.downloads,
            sort = LibrarySort.RECENTS,
            isGrid = false,
            onSortChange = {},
            onGridChange = {},
            onCreatePlaylist = {},
            onOpenCollection = { _, _, _ -> },
            onOpenPlaylist = {},
            onPlayPlaylist = { _, _ -> },
            onPlayAllSongs = {}
        )
    }

    @Test fun settingsLight() = shot("settings_light", AudiofyPalettes.GlassPaper, 0) { Settings("glass_paper") }
    @Test fun settingsDark() = shot("settings_dark", AudiofyPalettes.GlassMidnight, 0) { Settings("glass_midnight") }

    @Composable
    private fun Settings(themeId: String) {
        SettingsScreen(
            settings = com.audiofy.app.data.local.ScannerSettings(),
            scanState = com.audiofy.app.data.storage.ScanProgressState(lastScanCount = 630),
            isIgnoringBatteryOptimizations = true,
            onRequestBatteryUnrestricted = {},
            onMinDurationChange = {},
            onExcludeVoiceChange = {},
            onConcurrencyChange = {},
            onRescanNow = {},
            selectedThemeId = themeId, // dark case: a stored 1.x id must still show as selected
            onThemeChange = {},
            onOpenFeedback = {},
            onCheckUpdates = {},
            onOpenLink = {},
            onBack = {}
        )
    }

    @Test fun homePurple() = shot("home_purple", AudiofyPalettes.GlassPurple, 0) { Home() }
    @Test fun searchPaper() = shot("search_paper", AudiofyPalettes.GlassPaper, 2) { Search() }
    @Test fun libraryForest() = shot("library_forest", AudiofyPalettes.GlassForest, 3) { Library() }
    @Test fun exploreMidnight() = shot("explore_midnight", AudiofyPalettes.GlassMidnight, 1) { Explore() }
    @Test fun homeMint() = shot("home_mint", AudiofyPalettes.GlassMint, 0) { Home() }
    @Test fun settingsCalm() = shot("settings_purple", AudiofyPalettes.GlassPurple, 0) { Settings("glass_purple") }

    /** Frame sequence (water flow + press fill/drain on a quick pick) for a GIF. */
    @Test fun animHome() = sequence("anim_home", AudiofyPalettes.GlassPaper) { Home() }
    @Test fun animSearchDark() = sequence("anim_search_dark", AudiofyPalettes.GlassMidnight, tab = 2) { Search() }

    private fun sequence(name: String, palette: AudiofyPalette, tab: Int = 0, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { Frame(palette, tab, content) }
        settle()
        val target = if (tab == 0) compose.onAllNodesWithText("Liked Songs")[0] else compose.onAllNodesWithContentDescription("Import Spotify liked songs")[0]
        repeat(36) { i ->
            when (i) {
                8 -> target.performTouchInput { down(center) }
                22 -> target.performTouchInput { up() }
            }
            compose.mainClock.advanceTimeBy(80)
            shadowOf(Looper.getMainLooper()).idle()
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            File(outDir, "${name}_%02d.png".format(i)).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    // ---- harness ----

    private fun shot(name: String, palette: AudiofyPalette, tab: Int, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false // the mini player's water animates forever
        compose.setContent { Frame(palette, tab, content) }
        settle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Let Coil deliver artwork from disk (real threads → main looper). */
    private fun settle() {
        repeat(40) {
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    @Composable
    private fun Frame(palette: AudiofyPalette, tab: Int, content: @Composable () -> Unit) {
        AudiofyTheme(palette = palette, effects = Effects.Full) {
            Box(Modifier.fillMaxSize()) {
                AquaBackground()
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(28.dp)) // status bar
                    Box(Modifier.weight(1f)) { content() }
                    MiniPlayerBar(
                        track = Sample.downloads.first(),
                        isPlaying = true,
                        isPreviewMode = true,
                        isResolvingPreview = false,
                        isPreviewDownloaded = true,
                        isPreviewDownloading = false,
                        positionMsFlow = MutableStateFlow(92_000L),
                        durationMsFlow = MutableStateFlow(169_000L),
                        onExpand = {},
                        onTogglePlayPause = {},
                        onDownloadPreview = {}
                    )
                    GlassNavBar(
                        items = listOf(
                            NavItem("Home", Icons.Outlined.Home, Icons.Rounded.Home),
                            NavItem("Explore", Icons.Outlined.Explore, Icons.Rounded.Explore),
                            NavItem("Search", Icons.Rounded.Search, Icons.Rounded.Search),
                            NavItem("Library", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic)
                        ),
                        selectedIndex = tab,
                        onSelect = {}
                    )
                    Spacer(Modifier.height(16.dp)) // gesture bar
                }
            }
        }
    }

    /** Sample library with generated cover art (colourful gradients) so tiles look real. */
    private object Sample {
        private val dir = File(System.getProperty("java.io.tmpdir"), "audiofy_shots_art").apply { mkdirs() }

        private fun art(name: String, a: Int, b: Int): String {
            val f = File(dir, "$name.png")
            if (!f.exists()) {
                val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val p = Paint().apply { shader = LinearGradient(0f, 0f, 300f, 300f, a, b, Shader.TileMode.CLAMP) }
                c.drawRect(0f, 0f, 300f, 300f, p)
                val dot = Paint().apply { color = 0x55FFFFFF; isAntiAlias = true }
                c.drawCircle(210f, 110f, 70f, dot)
                c.drawCircle(90f, 220f, 40f, dot)
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            return f.toURI().toString()
        }

        private fun track(id: String, title: String, artist: String, ms: Long, a: Int, b: Int) = TrackEntity(
            trackId = id, title = title, artist = artist, album = "Singles", durationMs = ms,
            filePath = "/x/$id.m4a", artworkUri = art(id, a, b), source = TrackSource.YOUTUBE_IMPORT
        )

        val downloads = listOf(
            track("t1", "Good For You x One Of The Girls", "colersy", 169_000, 0xFF2B1B17.toInt(), 0xFF8C5A4A.toInt()),
            track("t2", "Broken Glass", "Altare", 198_000, 0xFF7B4FD6.toInt(), 0xFFF3A6C8.toInt()),
            track("t3", "daylight (sped up)", "sorry idk", 151_000, 0xFFF59E0B.toInt(), 0xFF1E3A8A.toInt()),
            track("t4", "MONTAGEM", "hansika", 142_000, 0xFF0EA5E9.toInt(), 0xFF111827.toInt()),
            track("t5", "parano (Remix)", "Ryanded & HVREM", 133_000, 0xFFB91C1C.toInt(), 0xFF450A0A.toInt())
        )

        fun recs(prefix: String) = downloads.mapIndexed { i, t ->
            ScoredRec(
                candidate = RecCandidate(
                    videoId = "$prefix$i", title = t.title, artist = t.artist,
                    thumbnailUrl = t.artworkUri.orEmpty(), origin = RecCandidate.RADIO, sourceKey = "s", rank = i
                ),
                songKey = "$prefix$i", score = 1.0, sourceKeys = emptySet()
            )
        }

        private fun playlist(id: String, name: String, count: Int, a: Int, b: Int) = PlaylistWithCount(
            playlist = PlaylistEntity(playlistId = id, name = name, coverImagePath = art(id, a, b), source = PlaylistSource.SPOTIFY_IMPORT),
            trackCount = count,
            totalDurationMs = count * 200_000L
        )

        val playlists = listOf(
            playlist("p1", "Liked Songs", 291, 0xFF38BDF8.toInt(), 0xFFFACC15.toInt()),
            playlist("p2", "Party Songs 2018", 39, 0xFFF97316.toInt(), 0xFF6D28D9.toInt()),
            playlist("p3", "New Phonk Songs 2025/2026", 87, 0xFFDB2777.toInt(), 0xFF111827.toInt())
        )
    }
}
