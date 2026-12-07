package com.audiofy.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.audiofy.app.data.home.HomeRecs
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.recs.RecRow
import com.audiofy.app.data.recs.RecommendationsState
import com.audiofy.app.ui.glass.ArtTile
import com.audiofy.app.ui.glass.GlassCard
import com.audiofy.app.ui.glass.GlassCircleButton
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.glass.GlassPlayBubble
import com.audiofy.app.ui.glass.ScreenHeader
import com.audiofy.app.ui.glass.SectionHeader
import com.audiofy.app.ui.theme.Aqua

/**
 * Home: your 6 playlists on top, then songs picked for you (made for you, new songs from your
 * artists, songs like one you played), then Jump back in. Imported playlists, downloads and device
 * albums live in Library.
 */
@Composable
fun HomeScreen(
    hasStoragePermission: Boolean,
    onRequestStoragePermission: () -> Unit,
    isScanning: Boolean,
    onRescanStorage: () -> Unit,
    homePlaylists: List<PlaylistWithCount>,
    recentlyPlayed: List<TrackEntity>,
    activeDownloads: List<DownloadJobEntity>,
    recommendations: RecommendationsState,
    /** First-day songs (the first category picked in the taste picker) until personal rows exist. */
    starterTitle: String?,
    starterSongs: List<ExploreTrackHighlight>,
    starterLoading: Boolean,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeDownloadIds: Set<String>,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadHighlight: (ExploreTrackHighlight) -> Unit,
    onNotInterested: (ExploreTrackHighlight) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenDownloadsScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    songActions: SongActions? = null,
    onViewAllRow: ((RecRow) -> Unit)? = null,
    /** Home became visible (lets first-day songs load). */
    onShown: () -> Unit = {}
) {
    val homeRecs = remember(recommendations.rows) { HomeRecs.of(recommendations.rows) }
    LaunchedEffect(homeRecs.isEmpty) { if (homeRecs.isEmpty) onShown() }

    @Composable
    fun RecRowCarousel(row: RecRow, icon: ImageVector, title: String = row.title, subtitle: String = row.subtitle) {
        ExploreHighlightCarousel(
            title = title,
            subtitle = subtitle,
            icon = icon,
            items = row.toHighlights(),
            isLoading = false,
            downloadedBySpotifyId = downloadedBySpotifyId,
            downloadedTracks = downloadedTracks,
            activeSpotifyIds = activeDownloadIds,
            albumLabel = row.title,
            onPreviewTrack = onPreviewTrack,
            onDownloadHighlight = onDownloadHighlight,
            onPlayTrack = onPlayTrack,
            onNotInterested = onNotInterested,
            songActions = songActions,
            onViewAll = onViewAllRow?.let { open -> { open(row) } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "home_header") {
            ScreenHeader(title = "Home") {
                GlassCircleButton(
                    icon = Icons.Rounded.Download,
                    contentDescription = if (activeDownloads.isNotEmpty()) "Active downloads" else "Downloads",
                    onClick = onOpenDownloadsScreen,
                    badge = activeDownloads.size.takeIf { it > 0 }?.toString()
                )
                GlassCircleButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Scan storage",
                    onClick = onRescanStorage,
                    spinning = isScanning
                )
                GlassCircleButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    onClick = onOpenSettings
                )
            }
        }

        if (!hasStoragePermission) {
            item(key = "home_permission") {
                GlassCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentPadding = 16.dp,
                    seed = 5
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FolderOpen, null, tint = Aqua.accentGlow)
                            Spacer(Modifier.width(8.dp))
                            Text("Detect Music on Internal Storage", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Grant audio access so Audiofy can auto-detect and organize MP3/M4A songs from your device.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        GlassPill(text = "Allow Audio Access", onClick = onRequestStoragePermission, selected = true)
                    }
                }
            }
        }

        // Your playlists (max 6): 2-column glass pills with an icon, most played first
        if (homePlaylists.isNotEmpty()) {
            item(key = "home_quick") {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    homePlaylists.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { pl ->
                                // Light: white glass. Dark: liquid-silver chrome with dark text (mockup)
                                val chrome = !Aqua.isLight && Aqua.liquid
                                val onCard = if (chrome) Aqua.onPill else Aqua.textPrimary
                                GlassCard(
                                    modifier = Modifier.weight(1f).height(66.dp),
                                    corner = 22.dp,
                                    water = 0.3f,
                                    seed = pl.playlist.playlistId.hashCode(),
                                    onClick = { onOpenPlaylist(pl.playlist.playlistId) },
                                    contentPadding = 12.dp,
                                    selected = chrome
                                ) {
                                    Icon(
                                        quickPickIcon(pl.playlist.name),
                                        contentDescription = null,
                                        tint = if (chrome) onCard else Aqua.accentGlow,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 17.sp),
                                        color = onCard,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Songs picked for you
        homeRecs.madeForYou.forEachIndexed { i, row ->
            item(key = "home_made_${row.id}") {
                RecRowCarousel(
                    row = row,
                    icon = Icons.Rounded.AutoAwesome,
                    title = if (i == 0) "Made for you" else row.title,
                    subtitle = if (i == 0) row.title else row.subtitle
                )
            }
        }
        homeRecs.newSongs?.let { row ->
            item(key = "home_new") { RecRowCarousel(row = row, icon = Icons.Rounded.NewReleases) }
        }
        homeRecs.similar?.let { row ->
            item(key = "home_similar") { RecRowCarousel(row = row, icon = Icons.Rounded.Waves) }
        }

        // First day: no personal rows yet, so songs from the taste you picked (or a "finding" note)
        if (homeRecs.isEmpty) {
            if (starterTitle != null && (starterSongs.isNotEmpty() || starterLoading)) {
                item(key = "home_starter") {
                    ExploreHighlightCarousel(
                        title = starterTitle,
                        subtitle = "Picked from the taste you chose",
                        icon = Icons.Rounded.AutoAwesome,
                        items = starterSongs,
                        isLoading = starterLoading,
                        downloadedBySpotifyId = downloadedBySpotifyId,
                        downloadedTracks = downloadedTracks,
                        activeSpotifyIds = activeDownloadIds,
                        albumLabel = starterTitle,
                        onPreviewTrack = onPreviewTrack,
                        onDownloadHighlight = onDownloadHighlight,
                        onPlayTrack = onPlayTrack,
                        onNotInterested = onNotInterested,
                        songActions = songActions
                    )
                }
            } else if (recommendations.isRefreshing) {
                item(key = "home_finding") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = Aqua.accentGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Finding songs for you…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (recommendations.isColdStart && recommendations.hasLoaded) {
                item(key = "home_cold") {
                    GlassCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        corner = 22.dp,
                        water = 0.18f,
                        seed = 7,
                        contentPadding = 14.dp
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Aqua.accentGlow, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Play a few songs, or set your music taste in Settings, and songs picked for you show up here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aqua.textPrimary
                        )
                    }
                }
            }
        }

        if (recentlyPlayed.isNotEmpty()) {
            item(key = "home_recent") {
                SectionHeader(title = "Jump Back In", icon = Icons.Rounded.History)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(recentlyPlayed, key = { "rp_${it.trackId}" }) { track ->
                        Column(Modifier.width(136.dp)) {
                            ArtTile(
                                artUri = track.artworkUri,
                                contentDescription = track.title,
                                modifier = Modifier.size(136.dp),
                                corner = 20.dp,
                                seed = track.trackId.hashCode(),
                                onClick = { onPlayTrack(track, recentlyPlayed) }
                            ) {
                                GlassPlayBubble(onClick = { onPlayTrack(track, recentlyPlayed) }, size = 36.dp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "home_bottom_space") { Spacer(Modifier.fillMaxWidth().height(8.dp)) }
    }
}

/** Quick-pick icon from the playlist name: liked → heart, beat-heavy → waveform, else a note. */
internal fun quickPickIcon(name: String): ImageVector {
    val n = name.lowercase()
    return when {
        "like" in n || "fav" in n || "love" in n -> Icons.Outlined.FavoriteBorder
        listOf("phonk", "remix", "bass", "beat", "edm", "dj", "slowed", "reverb").any { it in n } -> Icons.Rounded.GraphicEq
        "all songs" in n || "library" in n -> Icons.Rounded.LibraryMusic
        else -> Icons.Rounded.MusicNote
    }
}
