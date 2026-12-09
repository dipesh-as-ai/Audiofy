package com.audiofy.app.ui.screens

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.audiofy.app.data.recs.RecRow
import com.audiofy.app.data.home.HomeRecs
import com.audiofy.app.data.recs.CategoryFeedState
import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.NowPlayingRecsPicker
import com.audiofy.app.playback.RadioCandidate
import com.audiofy.app.data.recs.RowFeed
import androidx.compose.foundation.layout.statusBarsPadding
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.components.LikeButton
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.recs.FeedItem
import com.audiofy.app.data.recs.ExploreFeed
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.ChartTrackItem
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.recs.RecommendationsState
import com.audiofy.app.data.recs.ScoredRec
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurpleHeaderGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import com.audiofy.app.ui.viewmodel.ExploreUiState
import com.audiofy.app.ui.viewmodel.SpotifyPreviewState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.audiofy.app.ui.glass.ArtTile
import com.audiofy.app.ui.glass.GlassCard
import com.audiofy.app.ui.glass.GlassCircleButton
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.glass.GlassPlayBubble
import com.audiofy.app.ui.glass.ScreenHeader
import com.audiofy.app.ui.glass.SectionHeader
import com.audiofy.app.ui.glass.glass
import com.audiofy.app.ui.theme.Aqua

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeSpotifyIds: Set<String>,
    onLoadExplore: (Boolean) -> Unit,
    onOpenCollectionPreview: (String) -> Unit,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadChartTrack: (ChartTrackItem) -> Unit,
    onDownloadExploreHighlight: (ExploreTrackHighlight) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    recommendations: RecommendationsState = RecommendationsState(),
    heavyRotation: List<TrackEntity> = emptyList(),
    onNotInterested: (ExploreTrackHighlight) -> Unit = {},
    feed: ExploreFeed = ExploreFeed(),
    onLoadMore: () -> Unit = {},
    onRefresh: () -> Unit = { onLoadExplore(true) },
    onStreamTrack: (TrackEntity) -> Unit = {},
    onDownloadTrack: (TrackEntity) -> Unit = {},
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit = {},
    songActions: SongActions? = null,
    /** "View all" on a row: endless songs like that row. */
    onViewAllRow: ((RecRow) -> Unit)? = null,
    categoryFeed: CategoryFeedState = CategoryFeedState(),
    onSelectCategory: (ExploreCategory) -> Unit = {},
    onRefreshCategory: () -> Unit = {},
    onSyncCategoryChips: () -> Unit = {},
    onViewAllCategory: ((ExploreCategory) -> Unit)? = null
) {
    val selectedCategory = categoryFeed.selected
    val forYou = selectedCategory == ExploreCategory.FOR_YOU
    // Fully personalised once there is enough listening; charts only as the cold-start fallback
    val personalised = !recommendations.isColdStart && recommendations.rows.isNotEmpty()
    val showCharts = !personalised && !(recommendations.hasLoaded && !recommendations.isColdStart && recommendations.isRefreshing)
    val palette = Aqua

    LaunchedEffect(Unit) {
        onLoadExplore(false)
    }
    // Chips follow your listening: the languages you play come right after "For you"
    LaunchedEffect(recommendations.categories) { onSyncCategoryChips() }

    // Pull down to refresh: new recommendations and a new endless feed
    val pullState = rememberPullToRefreshState()
    if (pullState.isRefreshing) {
        LaunchedEffect(Unit) { if (forYou) onRefresh() else onRefreshCategory() }
    }
    val refreshing = if (forYou) feed.isRefreshing else categoryFeed.page.isLoading
    LaunchedEffect(refreshing) {
        if (refreshing) pullState.startRefresh() else pullState.endRefresh()
    }

    // Endless: load the next page when the list gets within a few rows of the end
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_WITHIN
        }
    }
    LaunchedEffect(nearEnd, feed.items.size, refreshing, forYou) {
        if (nearEnd && !refreshing && forYou) onLoadMore()
    }
    val ownedIds = remember(downloadedTracks) { downloadedTracks.mapTo(HashSet()) { it.trackId } }

    Box(Modifier.fillMaxSize().nestedScroll(pullState.nestedScrollConnection)) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "Explore",
                subtitle = when {
                    personalised -> "Picked for you from what you listen to"
                    recommendations.isRefreshing -> "Finding songs for you…"
                    state.charts.chartDate.isNotBlank() -> "Live charts (${state.charts.chartDate}) & playlists"
                    else -> "Charts and playlists, ready to download"
                }
            ) {
                GlassCircleButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh explore",
                    onClick = { onLoadExplore(true) },
                    spinning = recommendations.isRefreshing || state.isLoading
                )
            }
        }

        item(key = "category_chips") {
            CategoryChips(chips = categoryFeed.chips, selected = selectedCategory, onSelect = onSelectCategory)
        }

        if (!forYou) {
            categoryPage(
                category = selectedCategory,
                feed = categoryFeed,
                downloadedTracks = downloadedTracks,
                downloadedBySpotifyId = downloadedBySpotifyId,
                activeSpotifyIds = activeSpotifyIds,
                ownedIds = ownedIds,
                onPreviewTrack = onPreviewTrack,
                onDownloadHighlight = onDownloadExploreHighlight,
                onPlayTrack = onPlayTrack,
                onNotInterested = onNotInterested,
                onStreamTrack = onStreamTrack,
                onDownloadTrack = onDownloadTrack,
                onOpenOnlineCollection = onOpenOnlineCollection,
                onRetry = onRefreshCategory,
                songActions = songActions,
                onViewAll = onViewAllCategory
            )
        } else {
        if (personalised) {
            // Rows Home already shows go last, so Explore opens with different songs
            val onHome = HomeRecs.of(recommendations.rows).let { h -> (h.madeForYou + listOfNotNull(h.newSongs, h.similar)).map { it.id }.toSet() }
            val (homeRows, otherRows) = recommendations.rows.partition { it.id in onHome }
            (otherRows + homeRows).forEach { row ->
                item(key = "rec_${row.id}") {
                    ExploreHighlightCarousel(
                        title = row.title,
                        subtitle = row.subtitle,
                        icon = when {
                            row.id.startsWith("now_") -> Icons.Rounded.GraphicEq
                            row.id.startsWith("cat_") || row.id.startsWith("more_cat_") -> Icons.Rounded.WaterDrop
                            else -> Icons.Rounded.Waves
                        },
                        items = row.items.map { it.toHighlight(row.badge.ifBlank { badgeFor(row.id) }) },
                        isLoading = false,
                        downloadedBySpotifyId = downloadedBySpotifyId,
                        downloadedTracks = downloadedTracks,
                        activeSpotifyIds = activeSpotifyIds,
                        albumLabel = row.title,
                        onPreviewTrack = onPreviewTrack,
                        onDownloadHighlight = onDownloadExploreHighlight,
                        onPlayTrack = onPlayTrack,
                        onNotInterested = onNotInterested,
                        songActions = songActions,
                        onViewAll = onViewAllRow?.let { open -> { open(row) } }
                    )
                }
            }
            if (heavyRotation.size >= 3) {
                item(key = "heavy_rotation") {
                    HeavyRotationRow(tracks = heavyRotation, onPlayTrack = onPlayTrack)
                }
            }
        } else if (!showCharts) {
            item(key = "recs_loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = palette.accentGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Finding songs for you…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (showCharts && recommendations.hasLoaded) {
            item(key = "cold_start_hint") {
                GlassCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    corner = 22.dp,
                    water = 0.18f,
                    seed = 5,
                    contentPadding = 14.dp
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accentGlow, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (recommendations.isColdStart) {
                            "Play a few songs and this page learns your taste. Until then, here's what's popular."
                        } else {
                            "Your picks are on the way. Meanwhile, here's what's popular (tap refresh to try again)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }
            }
        }

        if (showCharts) {
            // Curated Spotify playlists
            item(key = "featured") {
                SectionHeader(title = "Featured playlists", icon = Icons.Rounded.Explore, subtitle = "Tap one to look inside and import")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(state.curatedPlaylists, key = { it.id }) { pl ->
                        Column(Modifier.width(146.dp)) {
                            ArtTile(
                                artUri = pl.coverUrl.ifBlank { null },
                                contentDescription = pl.title,
                                modifier = Modifier.size(146.dp),
                                corner = 20.dp,
                                seed = pl.id.hashCode(),
                                onClick = { onOpenCollectionPreview(pl.spotifyUrl) }
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(pl.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = if (pl.trackCount > 0) "${pl.trackCount} tracks  •  Tap to import" else pl.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Top albums (Spotify charts)
            if (state.charts.topAlbums.isNotEmpty()) {
                item(key = "top_albums") {
                    SectionHeader(title = "Global Top Albums", icon = Icons.Rounded.Album)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(state.charts.topAlbums.take(20), key = { it.albumId }) { alb ->
                            Column(Modifier.width(136.dp)) {
                                ArtTile(
                                    artUri = alb.coverUrl,
                                    contentDescription = alb.title,
                                    modifier = Modifier.size(136.dp),
                                    corner = 20.dp,
                                    badge = "#${alb.rank}",
                                    seed = alb.albumId.hashCode(),
                                    onClick = { onOpenCollectionPreview(alb.spotifyUrl) }
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(alb.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(alb.artist, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Global Top 50 songs
            item(key = "top50_header") {
                Box {
                    SectionHeader(title = "Global Top 50", icon = Icons.Rounded.GraphicEq)
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            color = palette.accentGlow,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 22.dp, top = 10.dp).size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            if (state.error != null && state.charts.topTracks.isEmpty()) {
                item(key = "charts_error") {
                    GlassCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        corner = 22.dp,
                        water = 0.15f,
                        contentPadding = 14.dp
                    ) {
                        Text(
                            "Couldn't load live charts: ${state.error}",
                            color = palette.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        GlassPill(text = "Retry", onClick = { onLoadExplore(true) }, selected = true, height = 40.dp)
                    }
                }
            }

            itemsIndexed(state.charts.topTracks, key = { _, it -> "chart_${it.trackId}_${it.rank}" }) { index, item ->
                val localMatch = downloadedBySpotifyId[item.trackId]
                val isQueued = item.trackId in activeSpotifyIds
                ChartRow(
                    item = item,
                    showDivider = index > 0,
                    localMatch = localMatch,
                    isQueued = isQueued,
                    onClick = {
                        if (localMatch != null) {
                            onPlayTrack(localMatch, downloadedTracks)
                        } else {
                            onPreviewTrack(
                                PreviewTrackRequest(
                                    id = item.trackId,
                                    title = item.title,
                                    artist = item.artist,
                                    album = "Global Top 50",
                                    coverUrl = item.coverUrl,
                                    sourceUrl = item.spotifyUrl
                                )
                            )
                        }
                    },
                    onPlay = { localMatch?.let { onPlayTrack(it, downloadedTracks) } },
                    onDownload = { onDownloadChartTrack(item) }
                )
            }
        } // showCharts

        // ---- Endless feed: related songs and playlists, forever ----
        feed.items.forEach { entry ->
            when (entry) {
                is FeedItem.Header -> item(key = entry.key, contentType = "feed_header") {
                    SectionHeader(title = entry.title, icon = Icons.Rounded.Waves, subtitle = entry.subtitle)
                }
                is FeedItem.Song -> item(key = entry.key, contentType = "feed_song") {
                    val track = entry.track
                    val downloadedId = StreamTracks.downloadedIdFor(track.trackId)
                    FeedSongRow(
                        track = track,
                        isDownloaded = downloadedId in ownedIds,
                        isQueued = StreamTracks.requestIdFor(track.trackId) in activeSpotifyIds || downloadedId in activeSpotifyIds,
                        isLiked = songActions?.isLiked?.invoke(track) == true,
                        onClick = { onStreamTrack(track) },
                        onToggleLike = songActions?.let { a -> { a.onToggleLike(track) } },
                        onAddToPlaylist = songActions?.let { a -> { a.onAddToPlaylist(track) } },
                        onDownload = { onDownloadTrack(track) }
                    )
                }
                is FeedItem.Collections -> item(key = entry.key, contentType = "feed_collections") {
                    FeedCollectionsRow(entry, onOpen = onOpenOnlineCollection)
                }
            }
        }
        item(key = "feed_footer", contentType = "feed_footer") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                if (feed.isLoadingMore || feed.isRefreshing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = palette.accentGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Finding more songs…", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    GlassPill(text = "Show more", onClick = onLoadMore, icon = Icons.Rounded.Refresh, height = 40.dp)
                }
            }
        }
        } // For you
    }
    // Only while pulling or refreshing (at rest it would peek out above the list)
    if (pullState.progress > 0f || pullState.isRefreshing) {
        PullToRefreshContainer(
            state = pullState,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
            containerColor = palette.surfaceElevated,
            contentColor = palette.accentGlow
        )
    }
    } // Box
}

private const val LOAD_MORE_WITHIN = 6
private const val CATEGORY_CAROUSEL_SONGS = 15

/** The category chips under Explore's title: For you, Pop, Hip-Hop, Bollywood, Workout… */
@Composable
private fun CategoryChips(chips: List<ExploreCategory>, selected: ExploreCategory, onSelect: (ExploreCategory) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(chips, key = { it.name }) { cat ->
            GlassPill(text = cat.label, onClick = { onSelect(cat) }, selected = cat == selected, height = 38.dp)
        }
    }
}

/**
 * A category chip's page: top songs (a row, "View all" opens an endless list), playlists, then the
 * rest of the songs as a list. Slowed / sped-up copies never show here.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.categoryPage(
    category: ExploreCategory,
    feed: CategoryFeedState,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeSpotifyIds: Set<String>,
    ownedIds: Set<String>,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadHighlight: (ExploreTrackHighlight) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onNotInterested: (ExploreTrackHighlight) -> Unit,
    onStreamTrack: (TrackEntity) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit,
    onOpenOnlineCollection: (OnlineSearchItem) -> Unit,
    onRetry: () -> Unit,
    songActions: SongActions?,
    onViewAll: ((ExploreCategory) -> Unit)?
) {
    val page = feed.page
    item(key = "cat_top_${category.name}") {
        ExploreHighlightCarousel(
            title = "Top ${category.label} songs",
            subtitle = if (page.isLoading && page.songs.isEmpty()) "Finding ${category.label} songs…" else "Popular right now",
            icon = Icons.Rounded.GraphicEq,
            items = page.songs.take(CATEGORY_CAROUSEL_SONGS).map { NowPlayingRecsPicker.toHighlight(it, category.label) },
            isLoading = page.isLoading,
            downloadedBySpotifyId = downloadedBySpotifyId,
            downloadedTracks = downloadedTracks,
            activeSpotifyIds = activeSpotifyIds,
            albumLabel = category.label,
            onPreviewTrack = onPreviewTrack,
            onDownloadHighlight = onDownloadHighlight,
            onPlayTrack = onPlayTrack,
            onNotInterested = onNotInterested,
            songActions = songActions,
            onViewAll = if (page.songs.isNotEmpty()) onViewAll?.let { open -> { open(category) } } else null
        )
    }
    if (page.error != null && page.songs.isEmpty() && !page.isLoading) {
        item(key = "cat_error_${category.name}") {
            GlassCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                corner = 22.dp,
                water = 0.15f,
                contentPadding = 14.dp
            ) {
                Text(page.error, color = Aqua.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                GlassPill(text = "Retry", onClick = onRetry, selected = true, height = 40.dp)
            }
        }
    }
    if (page.playlists.isNotEmpty()) {
        item(key = "cat_playlists_${category.name}") {
            FeedCollectionsRow(
                FeedItem.Collections("cat_pl_${category.name}", "${category.label} playlists", "Stream them or import them", page.playlists),
                onOpen = onOpenOnlineCollection
            )
        }
    }
    val more = page.songs.drop(CATEGORY_CAROUSEL_SONGS)
    if (more.isNotEmpty()) {
        item(key = "cat_more_h_${category.name}") {
            SectionHeader(title = "More ${category.label}", icon = Icons.Rounded.Waves, subtitle = "Tap a song to play it, similar songs follow")
        }
        items(more, key = { "cat_more_${category.name}_${it.videoId}" }) { c: RadioCandidate ->
            val track = StreamTracks.fromVideo(c.videoId, c.title, c.artist, c.thumbnailUrl, c.durationMs)
            val downloadedId = StreamTracks.downloadedIdFor(track.trackId)
            FeedSongRow(
                track = track,
                isDownloaded = downloadedId in ownedIds,
                isQueued = StreamTracks.requestIdFor(track.trackId) in activeSpotifyIds || downloadedId in activeSpotifyIds,
                isLiked = songActions?.isLiked?.invoke(track) == true,
                onClick = { onStreamTrack(track) },
                onToggleLike = songActions?.let { a -> { a.onToggleLike(track) } },
                onAddToPlaylist = songActions?.let { a -> { a.onAddToPlaylist(track) } },
                onDownload = { onDownloadTrack(track) }
            )
        }
    }
}

/**
 * Explore → "View all": the row's songs, then more and more of the same kind as you scroll.
 * Tap a song to play it (similar songs follow); Play all plays the list in order.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreRowScreen(
    feed: RowFeed,
    title: String,
    downloadedTracks: List<TrackEntity>,
    activeSpotifyIds: Set<String>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onStreamTrack: (TrackEntity) -> Unit,
    onPlayAll: (List<TrackEntity>) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit,
    songActions: SongActions?
) {
    val palette = Aqua
    val pullState = rememberPullToRefreshState()
    if (pullState.isRefreshing) {
        LaunchedEffect(Unit) { onRefresh() }
    }
    LaunchedEffect(feed.isRefreshing) {
        if (feed.isRefreshing) pullState.startRefresh() else pullState.endRefresh()
    }
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_WITHIN
        }
    }
    LaunchedEffect(nearEnd, feed.tracks.size, feed.isRefreshing) {
        if (nearEnd && !feed.isRefreshing) onLoadMore()
    }
    val ownedIds = remember(downloadedTracks) { downloadedTracks.mapTo(HashSet()) { it.trackId } }

    Box(Modifier.fillMaxSize().nestedScroll(pullState.nestedScrollConnection)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "row_top") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = onBack)
                    Spacer(Modifier.weight(1f))
                    if (feed.tracks.isNotEmpty()) {
                        GlassPill(text = "Play all", onClick = { onPlayAll(feed.tracks) }, icon = Icons.Rounded.PlayArrow, selected = true, height = 42.dp)
                    }
                }
                ScreenHeader(
                    title = feed.title.ifBlank { title },
                    subtitle = listOfNotNull(feed.category?.label, "More keeps coming as you scroll").joinToString("  •  ")
                )
            }
            itemsIndexed(feed.tracks, key = { _, t -> "row_${t.trackId}" }, contentType = { _, _ -> "row_song" }) { _, track ->
                val downloadedId = StreamTracks.downloadedIdFor(track.trackId)
                FeedSongRow(
                    track = track,
                    isDownloaded = downloadedId in ownedIds,
                    isQueued = StreamTracks.requestIdFor(track.trackId) in activeSpotifyIds || downloadedId in activeSpotifyIds,
                    isLiked = songActions?.isLiked?.invoke(track) == true,
                    onClick = { onStreamTrack(track) },
                    onToggleLike = songActions?.let { a -> { a.onToggleLike(track) } },
                    onAddToPlaylist = songActions?.let { a -> { a.onAddToPlaylist(track) } },
                    onDownload = { onDownloadTrack(track) }
                )
            }
            item(key = "row_footer") {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        feed.isLoadingMore || feed.isRefreshing -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(color = palette.accentGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Finding more songs…", style = MaterialTheme.typography.bodyMedium)
                        }
                        feed.rowId.isEmpty() -> Text(
                            "This list isn't available any more. Go back and pick a row in Explore.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        else -> GlassPill(text = "Show more", onClick = onLoadMore, icon = Icons.Rounded.Refresh, height = 40.dp)
                    }
                }
            }
        }
        if (pullState.progress > 0f || pullState.isRefreshing) {
            PullToRefreshContainer(
                state = pullState,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
                containerColor = palette.surfaceElevated,
                contentColor = palette.accentGlow
            )
        }
    }
}

/** A song in the endless feed: tap to stream; heart, add to playlist and download are optional. */
@Composable
private fun FeedSongRow(
    track: TrackEntity,
    isDownloaded: Boolean,
    isQueued: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onDownload: () -> Unit
) {
    val palette = Aqua
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = track.artworkUri,
            contentDescription = track.title,
            modifier = Modifier.size(50.dp),
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dur = if (track.durationMs > 0) "  •  ${formatTimeMs(track.durationMs)}" else ""
            Text("${track.artist}$dur", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onToggleLike != null) LikeButton(isLiked, onToggleLike, size = 22.dp)
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Add to playlist", tint = palette.textPrimary)
            }
        }
        when {
            isDownloaded -> Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Downloaded",
                tint = palette.accentSoft,
                modifier = Modifier.padding(12.dp).size(22.dp)
            )
            isQueued -> CircularProgressIndicator(
                color = palette.accentGlow,
                modifier = Modifier.padding(12.dp).size(20.dp),
                strokeWidth = 2.dp
            )
            else -> IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.Download, contentDescription = "Download", tint = palette.accentSoft)
            }
        }
    }
}

/** Playlists and albums in the endless feed; tapping opens the tracklist (stream or import). */
@Composable
private fun FeedCollectionsRow(row: FeedItem.Collections, onOpen: (OnlineSearchItem) -> Unit) {
    Column {
        SectionHeader(title = row.title, icon = Icons.Rounded.Explore, subtitle = row.subtitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(row.items, key = { it.sourceUrl }) { pl ->
                Column(Modifier.width(140.dp)) {
                    ArtTile(
                        artUri = pl.coverUrl.ifBlank { null },
                        contentDescription = pl.title,
                        modifier = Modifier.size(140.dp),
                        corner = 20.dp,
                        seed = pl.sourceUrl.hashCode(),
                        onClick = { onOpen(pl) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(pl.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pl.subtitle, style = MaterialTheme.typography.bodySmall, color = Aqua.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** One Global Top 50 row: rank, art, title/artist and play / queued / download. */
@Composable
private fun ChartRow(
    item: ChartTrackItem,
    showDivider: Boolean,
    localMatch: TrackEntity?,
    isQueued: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val palette = Aqua
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (showDivider) Modifier.drawBehind {
                    drawLine(palette.divider, Offset(16.dp.toPx(), 0f), Offset(size.width - 16.dp.toPx(), 0f), strokeWidth = 1f)
                } else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${item.rank}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (item.rank <= 3) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (item.rank <= 3) palette.accentGlow else palette.textSecondary,
            modifier = Modifier.width(30.dp)
        )
        ArtworkImage(
            uri = item.coverUrl,
            contentDescription = item.title,
            modifier = Modifier.size(50.dp),
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (localMatch != null) palette.accentSoft else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(item.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when {
            localMatch != null -> GlassPlayBubble(onClick = onPlay, size = 36.dp)
            isQueued -> QueuedBubble(size = 36.dp)
            else -> GlassPlayBubble(onClick = onDownload, size = 36.dp, icon = Icons.Rounded.Download, contentDescription = "Download")
        }
    }
}

/** Glass bubble with a spinner, for songs already downloading. */
@Composable
private fun QueuedBubble(size: Dp) {
    Box(
        modifier = Modifier.size(size).glass(CircleShape, water = 0f, bubbles = false),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = Aqua.accentGlow, modifier = Modifier.size(size * 0.45f), strokeWidth = 2.dp)
    }
}

private fun badgeFor(rowId: String): String = when {
    rowId == "made_for_you" -> "For you"
    rowId.startsWith("because_") -> "Radio"
    rowId.startsWith("more_") -> "Top song"
    rowId == "discover" -> "New artist"
    else -> "Pick"
}

/** A row's songs as cards (Explore and Home), each with the row's badge. */
internal fun RecRow.toHighlights(): List<ExploreTrackHighlight> = items.map { it.toHighlight(badge.ifBlank { badgeFor(id) }) }

/** A recommendation as an Explore card: preview streams the exact video, download keeps it. */
private fun ScoredRec.toHighlight(badge: String): ExploreTrackHighlight {
    val c = candidate
    return ExploreTrackHighlight(
        id = "yt_${c.videoId}",
        title = c.title,
        artist = c.artist,
        badgeLabel = badge,
        subtitle = c.artist,
        coverUrl = c.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${c.videoId}/hqdefault.jpg" },
        durationMs = c.durationMs,
        sourceUrl = "https://www.youtube.com/watch?v=${c.videoId}"
    )
}

/** Songs the user plays the most (already on the phone): one tap plays them, works offline. */
@Composable
private fun HeavyRotationRow(tracks: List<TrackEntity>, onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit) {
    Column {
        SectionHeader(
            title = "Your heavy rotation",
            icon = Icons.Rounded.Repeat,
            subtitle = "The songs you keep coming back to"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(tracks.take(15), key = { "heavy_${it.trackId}" }) { track ->
                Column(Modifier.width(132.dp)) {
                    ArtTile(
                        artUri = track.artworkUri,
                        contentDescription = track.title,
                        modifier = Modifier.size(132.dp),
                        corner = 20.dp,
                        seed = track.trackId.hashCode(),
                        onClick = { onPlayTrack(track, tracks) }
                    ) {
                        GlassPlayBubble(onClick = { onPlayTrack(track, tracks) }, size = 34.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Aqua.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPreviewBottomSheet(
    previewState: SpotifyPreviewState,
    onDismiss: () -> Unit,
    onImportAll: (SpotifyMetadata) -> Unit,
    onPreviewTrack: (SpotifyTrackMeta, String) -> Unit,
    onDownloadSingleTrack: (SpotifyTrackMeta, String) -> Unit,
    /** Streams the whole list in order, starting at a position (no download needed). */
    onPlayAll: ((SpotifyMetadata, Int) -> Unit)? = null,
    onAddTrackToPlaylist: ((SpotifyTrackMeta, SpotifyMetadata) -> Unit)? = null
) {
    if (previewState is SpotifyPreviewState.Idle) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface
    ) {
        when (previewState) {
            SpotifyPreviewState.Idle -> Unit
            SpotifyPreviewState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Loading tracklist…", color = TextPrimary)
                }
            }
            is SpotifyPreviewState.Error -> {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Could not load preview", style = MaterialTheme.typography.titleLarge, color = StatusError)
                    Spacer(Modifier.height(6.dp))
                    Text(previewState.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                }
            }
            is SpotifyPreviewState.Ready -> {
                val meta = previewState.metadata
                var selectedIndices by remember(meta.id, meta.tracks.size) {
                    mutableStateOf(meta.tracks.map { it.index }.toSet())
                }
                val allSelected = selectedIndices.size == meta.tracks.size && meta.tracks.isNotEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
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
                            Text(
                                text = meta.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${meta.tracks.size} tracks" + if (meta.subtitle.isNotBlank()) " • ${meta.subtitle}" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedIndices.size} of ${meta.tracks.size} selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleSoft,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedIndices = if (allSelected) emptySet() else meta.tracks.map { it.index }.toSet()
                            }
                        ) {
                            Text(if (allSelected) "Deselect All" else "Select All", color = PurpleGlow)
                        }
                    }

                    if (onPlayAll != null && meta.tracks.isNotEmpty()) {
                        Button(
                            onClick = { onPlayAll(meta, 0) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = OnAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Play without downloading", color = OnAccent, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Button(
                        onClick = {
                            val chosen = meta.tracks.filter { it.index in selectedIndices }
                                .mapIndexed { i, t -> t.copy(index = i + 1) }
                            onImportAll(meta.copy(tracks = chosen))
                        },
                        enabled = selectedIndices.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = OnAccent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (allSelected) {
                                "Import All (${meta.tracks.size} tracks) to Audiofy"
                            } else {
                                "Import Selected (${selectedIndices.size} tracks)"
                            },
                            color = OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                    ) {
                        items(meta.tracks, key = { "${it.index}_${it.trackId}" }) { track ->
                            val isSelected = track.index in selectedIndices
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (onPlayAll != null) onPlayAll(meta, meta.tracks.indexOf(track).coerceAtLeast(0))
                                        else onPreviewTrack(track, meta.title)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        selectedIndices = if (isSelected) {
                                            selectedIndices - track.index
                                        } else {
                                            selectedIndices + track.index
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (isSelected) "Selected" else "Deselected",
                                        tint = if (isSelected) PurpleGlow else TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                ArtworkImage(
                                    uri = track.coverUrl.ifBlank { meta.coverUrl },
                                    contentDescription = track.title,
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 6.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${track.artist} • ${track.durationStr}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                if (onAddTrackToPlaylist != null) {
                                    IconButton(onClick = { onAddTrackToPlaylist(track, meta) }) {
                                        Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Add to playlist", tint = PurpleGlow)
                                    }
                                } else {
                                    IconButton(onClick = { onPreviewTrack(track, meta.title) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play track", tint = PurpleGlow)
                                    }
                                }
                                IconButton(onClick = { onDownloadSingleTrack(track, meta.title) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download track", tint = PurpleSoft)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** A row of song cards (also used under the player's lyrics). A blank badge shows no badge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExploreHighlightCarousel(
    title: String,
    subtitle: String,
    items: List<ExploreTrackHighlight>,
    isLoading: Boolean,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    downloadedTracks: List<TrackEntity>,
    activeSpotifyIds: Set<String>,
    albumLabel: String,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadHighlight: (ExploreTrackHighlight) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onNotInterested: ((ExploreTrackHighlight) -> Unit)? = null,
    icon: ImageVector = Icons.Rounded.Waves,
    songActions: SongActions? = null,
    onViewAll: (() -> Unit)? = null
) {
    var menuForId by remember { mutableStateOf<String?>(null) }
    val palette = Aqua
    // Dark mockup: art + text share one chrome frame. Light: art tile, text underneath.
    val framed = !palette.isLight
    // Unframed (light): small bottom corners so the press clip never cuts the text lines
    val cardShape = if (framed) RoundedCornerShape(22.dp) else RoundedCornerShape(18.dp, 18.dp, 6.dp, 6.dp)
    Column {
        Box {
            SectionHeader(
                title = title, icon = icon, subtitle = subtitle,
                actionLabel = if (onViewAll != null) "View all" else null, onAction = onViewAll
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = palette.accentGlow,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 22.dp, top = 10.dp).size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        }

        if (items.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { "${albumLabel}_${it.id}" }) { song ->
                    val localMatch = downloadedBySpotifyId[song.id]
                    val isQueued = song.id in activeSpotifyIds
                    val open = {
                        if (localMatch != null) {
                            onPlayTrack(localMatch, downloadedTracks)
                        } else {
                            onPreviewTrack(
                                PreviewTrackRequest(
                                    id = song.id,
                                    title = song.title,
                                    artist = song.artist,
                                    album = albumLabel,
                                    coverUrl = song.coverUrl,
                                    durationMs = song.durationMs,
                                    sourceUrl = song.sourceUrl
                                )
                            )
                        }
                    }
                    val asTrack = localMatch ?: StreamTracks.build(
                        song.id, song.title, song.artist, "", song.coverUrl, song.durationMs, song.sourceUrl
                    )
                    val longPress: (() -> Unit)? = if ((onNotInterested != null && localMatch == null) || songActions != null) {
                        { menuForId = song.id }
                    } else null
                    Box {
                        Column(
                            modifier = Modifier
                                .width(if (framed) 140.dp else 132.dp)
                                .then(
                                    if (framed) Modifier.glass(cardShape, water = 0f, bubbles = false, seed = song.id.hashCode(), pressable = true)
                                    else Modifier
                                )
                                .clip(cardShape)
                                .combinedClickable(onClick = open, onLongClick = longPress)
                                .padding(if (framed) 6.dp else 0.dp)
                        ) {
                            ArtTile(
                                artUri = song.coverUrl.ifBlank { null },
                                contentDescription = song.title,
                                modifier = Modifier.size(if (framed) 128.dp else 132.dp),
                                corner = 18.dp,
                                badge = song.badgeLabel.ifBlank { null },
                                seed = song.id.hashCode(),
                                pressable = !framed
                            ) {
                                when {
                                    isQueued -> QueuedBubble(size = 34.dp)
                                    localMatch != null -> GlassPlayBubble(
                                        onClick = { onPlayTrack(localMatch, downloadedTracks) },
                                        size = 34.dp
                                    )
                                    else -> GlassPlayBubble(
                                        onClick = { onDownloadHighlight(song) },
                                        size = 34.dp,
                                        icon = Icons.Rounded.Download,
                                        contentDescription = "Download"
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.padding(horizontal = if (framed) 4.dp else 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = if (song.rank > 0 && title.startsWith("Most Played")) "#${song.rank} ${song.title}" else song.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (songActions != null) {
                                    LikeButton(
                                        liked = songActions.isLiked(asTrack),
                                        onToggle = { songActions.onToggleLike(asTrack) },
                                        size = 18.dp
                                    )
                                }
                            }
                            if (framed) Spacer(Modifier.height(4.dp))
                        }
                        DropdownMenu(
                            expanded = menuForId == song.id,
                            onDismissRequest = { menuForId = null },
                            modifier = Modifier.background(palette.surfaceElevated)
                        ) {
                            if (songActions != null) {
                                DropdownMenuItem(
                                    text = { Text("Add to playlist", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = palette.textSecondary) },
                                    onClick = {
                                        menuForId = null
                                        songActions.onAddToPlaylist(asTrack)
                                    }
                                )
                            }
                            if (onNotInterested != null && localMatch == null) DropdownMenuItem(
                                text = { Text("Not interested", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = palette.textSecondary) },
                                onClick = {
                                    menuForId = null
                                    onNotInterested?.invoke(song)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
