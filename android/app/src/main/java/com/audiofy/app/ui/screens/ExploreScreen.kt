package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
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
import com.audiofy.app.data.model.MusicBlogPost
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.theme.ObsidianBg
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

@Composable
fun ExploreScreen(
    state: ExploreUiState,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeSpotifyIds: Set<String>,
    onLoadExplore: (Boolean) -> Unit,
    onOpenSpotifyWebExplorer: () -> Unit,
    onOpenCollectionPreview: (String) -> Unit,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadChartTrack: (ChartTrackItem) -> Unit,
    onDownloadExploreHighlight: (ExploreTrackHighlight) -> Unit,
    onDownloadBlogPick: (MusicBlogPost) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadExplore(false)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleHeaderGlow.copy(alpha = 0.45f), ObsidianBg, ObsidianBg),
                    startY = 0f,
                    endY = 700f
                )
            ),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Explore Spotify", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = if (state.charts.chartDate.isNotBlank()) {
                            "Live Spotify Charts (${state.charts.chartDate}) & Playlists"
                        } else {
                            "Browse Spotify charts, playlists & import directly"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleSoft
                    )
                }
                IconButton(onClick = { onLoadExplore(true) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh explore", tint = TextSecondary)
                }
            }
        }

        // Open Spotify Web Explorer Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(listOf(PurpleDeep, ObsidianSurfaceElevated))
                    )
                    .border(1.dp, PurplePrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSpotifyWebExplorer)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PurplePrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Public, null, tint = TextPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Browse Spotify Directly",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Search or browse any Spotify playlist/song in-app & tap Import",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleBadgeText.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Curated Spotify Playlists Carousel
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Explore, null, tint = PurpleSoft, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Featured Spotify Playlists", style = MaterialTheme.typography.headlineMedium)
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.curatedPlaylists, key = { it.id }) { pl ->
                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .clickable { onOpenCollectionPreview(pl.spotifyUrl) }
                    ) {
                        ArtworkImage(
                            uri = pl.coverUrl.ifBlank { null },
                            contentDescription = pl.title,
                            modifier = Modifier.size(150.dp),
                            cornerRadius = 12.dp,
                            iconSize = 44.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = pl.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (pl.trackCount > 0) "${pl.trackCount} tracks • Tap to import" else pl.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleSoft,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Most Played on Spotify (All-Time Most Streamed Songs)
        if (state.mostPlayedOnSpotify.isNotEmpty() || state.isLoadingDiscovery) {
            item {
                ExploreHighlightCarousel(
                    title = "Most Played on Spotify",
                    subtitle = "All-time global stream leaders • Tap to preview",
                    items = state.mostPlayedOnSpotify,
                    isLoading = state.isLoadingDiscovery && state.mostPlayedOnSpotify.isEmpty(),
                    downloadedBySpotifyId = downloadedBySpotifyId,
                    downloadedTracks = downloadedTracks,
                    activeSpotifyIds = activeSpotifyIds,
                    albumLabel = "Most Played on Spotify",
                    onPreviewTrack = onPreviewTrack,
                    onDownloadHighlight = onDownloadExploreHighlight,
                    onPlayTrack = onPlayTrack
                )
            }
        }

        // All-Time Favorites
        if (state.allTimeFavorites.isNotEmpty()) {
            item {
                ExploreHighlightCarousel(
                    title = "All-Time Favorites",
                    subtitle = "Iconic classics from Spotify's top throwback playlists",
                    items = state.allTimeFavorites,
                    isLoading = false,
                    downloadedBySpotifyId = downloadedBySpotifyId,
                    downloadedTracks = downloadedTracks,
                    activeSpotifyIds = activeSpotifyIds,
                    albumLabel = "All-Time Favorites",
                    onPreviewTrack = onPreviewTrack,
                    onDownloadHighlight = onDownloadExploreHighlight,
                    onPlayTrack = onPlayTrack
                )
            }
        }

        // Underrated Gems
        if (state.underratedGems.isNotEmpty()) {
            item {
                ExploreHighlightCarousel(
                    title = "Underrated Gems",
                    subtitle = "Indie & under-the-radar picks curated from Spotify",
                    items = state.underratedGems,
                    isLoading = false,
                    downloadedBySpotifyId = downloadedBySpotifyId,
                    downloadedTracks = downloadedTracks,
                    activeSpotifyIds = activeSpotifyIds,
                    albumLabel = "Underrated Gems",
                    onPreviewTrack = onPreviewTrack,
                    onDownloadHighlight = onDownloadExploreHighlight,
                    onPlayTrack = onPlayTrack
                )
            }
        }

        // Popular Music Blogs Picks
        if (state.blogHighlights.isNotEmpty()) {
            item {
                MusicBlogsCarousel(
                    posts = state.blogHighlights,
                    onPreviewPost = { post ->
                        onPreviewTrack(
                            PreviewTrackRequest(
                                id = post.id,
                                title = post.trackTitle.ifBlank { post.headline },
                                artist = post.artistName.ifBlank { post.sourceName },
                                album = "${post.sourceName} Blog Pick",
                                coverUrl = post.coverUrl
                            )
                        )
                    },
                    onDownloadPost = onDownloadBlogPick
                )
            }
        }

        // Top Albums Carousel (from Spotify Charts)
        if (state.charts.topAlbums.isNotEmpty()) {
            item {
                Text(
                    text = "Global Top Albums",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.charts.topAlbums.take(20), key = { it.albumId }) { alb ->
                        Column(
                            modifier = Modifier
                                .width(142.dp)
                                .clickable { onOpenCollectionPreview(alb.spotifyUrl) }
                        ) {
                            ArtworkImage(
                                uri = alb.coverUrl,
                                contentDescription = alb.title,
                                modifier = Modifier.size(142.dp),
                                cornerRadius = 10.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "#${alb.rank} ${alb.title}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = alb.artist,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Global Top 50 Songs Chart
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Spotify Global Top 50",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                if (state.isLoading) {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
        }

        if (state.error != null && state.charts.topTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text("Could not load live Spotify charts: ${state.error}", color = StatusError, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { onLoadExplore(true) }) {
                        Text("Retry", color = PurpleSoft)
                    }
                }
            }
        }

        items(state.charts.topTracks, key = { "chart_${it.trackId}_${it.rank}" }) { item ->
            val localMatch = downloadedBySpotifyId[item.trackId]
            val isQueued = item.trackId in activeSpotifyIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (localMatch != null) {
                            onPlayTrack(localMatch, downloadedTracks)
                        } else {
                            onPreviewTrack(
                                PreviewTrackRequest(
                                    id = item.trackId,
                                    title = item.title,
                                    artist = item.artist,
                                    album = "Spotify Global Top 50",
                                    coverUrl = item.coverUrl,
                                    sourceUrl = item.spotifyUrl
                                )
                            )
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.rank}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.rank <= 3) PurpleGlow else TextSecondary,
                    modifier = Modifier.width(28.dp)
                )
                ArtworkImage(
                    uri = item.coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier.size(50.dp),
                    cornerRadius = 8.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (localMatch != null) PurpleSoft else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when {
                    localMatch != null -> {
                        IconButton(onClick = { onPlayTrack(localMatch, downloadedTracks) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = PurpleGlow)
                        }
                    }
                    isQueued -> {
                        CircularProgressIndicator(
                            color = PurpleGlow,
                            modifier = Modifier.padding(12.dp).size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    else -> {
                        IconButton(onClick = { onDownloadChartTrack(item) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft)
                        }
                    }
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
    onDownloadSingleTrack: (SpotifyTrackMeta, String) -> Unit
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
                    Text("Scraping Spotify metadata...", color = TextPrimary)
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
                        Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (allSelected) {
                                "Import All (${meta.tracks.size} tracks) to Audiofy"
                            } else {
                                "Import Selected (${selectedIndices.size} tracks)"
                            },
                            color = TextPrimary,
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
                                    .clickable { onPreviewTrack(track, meta.title) }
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
                                IconButton(onClick = { onPreviewTrack(track, meta.title) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview track", tint = PurpleGlow)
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

@Composable
private fun ExploreHighlightCarousel(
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
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.headlineMedium)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = PurpleSoft)
            }
            if (isLoading) {
                CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
        Spacer(Modifier.height(8.dp))

        if (items.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { "${albumLabel}_${it.id}" }) { song ->
                    val localMatch = downloadedBySpotifyId[song.id]
                    val isQueued = song.id in activeSpotifyIds
                    Column(
                        modifier = Modifier
                            .width(152.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .clickable {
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
                            .padding(8.dp)
                    ) {
                        Box {
                            ArtworkImage(
                                uri = song.coverUrl.ifBlank { null },
                                contentDescription = song.title,
                                modifier = Modifier.size(136.dp),
                                cornerRadius = 8.dp
                            )
                            Text(
                                text = song.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = PurpleBadgeText,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(PurpleDeep.copy(alpha = 0.9f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianBg.copy(alpha = 0.85f))
                                    .clickable(enabled = !isQueued) {
                                        if (localMatch != null) onPlayTrack(localMatch, downloadedTracks)
                                        else onDownloadHighlight(song)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    isQueued -> CircularProgressIndicator(
                                        color = PurpleGlow,
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    localMatch != null -> Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = PurpleGlow,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    else -> Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = "Download",
                                        tint = PurpleSoft,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (song.rank > 0 && title.startsWith("Most Played")) "#${song.rank} ${song.title}" else song.title,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicBlogsCarousel(
    posts: List<MusicBlogPost>,
    onPreviewPost: (MusicBlogPost) -> Unit,
    onDownloadPost: (MusicBlogPost) -> Unit
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("Popular Music Blogs", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Fresh picks from Stereogum, Pitchfork, NME & Consequence",
                style = MaterialTheme.typography.bodySmall,
                color = PurpleSoft
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(posts, key = { it.id }) { post ->
                Column(
                    modifier = Modifier
                        .width(236.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurfaceElevated)
                        .border(1.dp, PurplePrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onPreviewPost(post) }
                        .padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(
                            uri = post.coverUrl.ifBlank { null },
                            contentDescription = post.trackTitle.ifBlank { post.headline },
                            modifier = Modifier.size(56.dp),
                            cornerRadius = 8.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = post.sourceName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = PurpleBadgeText,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PurpleDeep)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = post.trackTitle.ifBlank { post.headline },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (post.artistName.isNotBlank()) {
                                Text(
                                    text = post.artistName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PurpleSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = post.headline,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.publishedLabel.ifBlank { "Tap to preview" },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        IconButton(
                            onClick = { onDownloadPost(post) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = "Download blog pick",
                                tint = PurpleSoft,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
