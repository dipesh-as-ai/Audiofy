package com.audiofy.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.DeleteTracksConfirmDialog
import com.audiofy.app.ui.components.MultiSelectActionBar
import com.audiofy.app.ui.components.TrackRow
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
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import java.util.Calendar

@Composable
fun HomeScreen(
    hasStoragePermission: Boolean,
    onRequestStoragePermission: () -> Unit,
    isScanning: Boolean,
    onRescanStorage: () -> Unit,
    downloadedTracks: List<TrackEntity>,
    recentlyPlayed: List<TrackEntity>,
    importedPlaylists: List<PlaylistWithCount>,
    allPlaylists: List<PlaylistWithCount>,
    albums: List<AlbumSummary>,
    activeDownloads: List<DownloadJobEntity>,
    currentPlayingTrackId: String?,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onDeleteTracks: (List<TrackEntity>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenDownloadedTab: () -> Unit,
    onOpenDownloadsScreen: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val homePreviewDownloads = downloadedTracks.take(5)
    val selectionMode = selectedTrackIds.isNotEmpty() && homePreviewDownloads.isNotEmpty()

    BackHandler(enabled = selectedTrackIds.isNotEmpty()) {
        selectedTrackIds = emptySet()
    }
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PurpleHeaderGlow.copy(alpha = 0.42f), ObsidianBg, ObsidianBg),
                    startY = 0f,
                    endY = 650f
                )
            ),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Obsidian Audio • Spotify & Local",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleSoft
                    )
                }

                if (activeDownloads.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PurpleDeep)
                            .border(1.dp, PurplePrimary.copy(alpha = 0.5f), CircleShape)
                            .clickable(onClick = onOpenDownloadsScreen)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Active downloads",
                            tint = PurpleSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${activeDownloads.size}",
                            color = PurpleBadgeText,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else {
                    IconButton(onClick = onOpenDownloadsScreen) {
                        Icon(Icons.Rounded.Download, contentDescription = "Downloads", tint = TextSecondary)
                    }
                }

                IconButton(onClick = onRescanStorage) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Scan storage",
                        tint = if (isScanning) PurpleGlow else TextSecondary
                    )
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextSecondary)
                }
            }
        }

        if (!hasStoragePermission) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PurpleDeep.copy(alpha = 0.7f))
                        .border(1.dp, PurplePrimary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FolderOpen, null, tint = PurpleSoft)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Detect Music on Internal Storage",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Grant audio access so Audiofy can auto-detect and organize MP3/M4A songs from your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleBadgeText
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onRequestStoragePermission,
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Text("Allow Audio Access", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // 2-Column Spotify-style Quick Picks Grid
        val quickPlaylists = allPlaylists.take(6)
        if (quickPlaylists.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    quickPlaylists.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { pl ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianSurfaceElevated)
                                        .clickable { onOpenPlaylist(pl.playlist.playlistId) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkImage(
                                        uri = pl.playlist.coverImagePath,
                                        contentDescription = pl.playlist.name,
                                        modifier = Modifier.size(54.dp),
                                        cornerRadius = 0.dp
                                    )
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Imported Spotify Playlists Carousel
        if (importedPlaylists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Imported Playlists",
                    actionLabel = "See all",
                    onAction = onOpenDownloadedTab
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(importedPlaylists, key = { it.playlist.playlistId }) { pl ->
                        Column(
                            modifier = Modifier
                                .width(146.dp)
                                .clickable { onOpenPlaylist(pl.playlist.playlistId) }
                        ) {
                            ArtworkImage(
                                uri = pl.playlist.coverImagePath,
                                contentDescription = pl.playlist.name,
                                modifier = Modifier.size(146.dp),
                                cornerRadius = 10.dp,
                                iconSize = 40.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = pl.playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sourceLabel = if (pl.playlist.source == PlaylistSource.YOUTUBE_IMPORT) "YouTube" else "Spotify"
                            Text(
                                text = "${pl.trackCount} songs • $sourceLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleSoft,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        // Downloaded Songs Section
        if (downloadedTracks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Downloaded Songs",
                    actionLabel = "See all (${downloadedTracks.size})",
                    onAction = onOpenDownloadedTab
                )
            }
            if (selectionMode) {
                item {
                    MultiSelectActionBar(
                        selectedCount = selectedTrackIds.count { id -> homePreviewDownloads.any { it.trackId == id } },
                        totalCount = homePreviewDownloads.size,
                        deleteLabel = "Delete",
                        onSelectAll = { selectedTrackIds = homePreviewDownloads.map { it.trackId }.toSet() },
                        onClearSelection = { selectedTrackIds = emptySet() },
                        onDeleteSelected = { showDeleteConfirm = true }
                    )
                }
            }
            items(homePreviewDownloads, key = { "dl_${it.trackId}" }) { track ->
                val isSelected = track.trackId in selectedTrackIds
                TrackRow(
                    track = track,
                    isPlaying = track.trackId == currentPlayingTrackId,
                    selectionMode = selectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (selectionMode) {
                            selectedTrackIds = if (isSelected) {
                                selectedTrackIds - track.trackId
                            } else {
                                selectedTrackIds + track.trackId
                            }
                        } else {
                            onPlayTrack(track, downloadedTracks)
                        }
                    },
                    onLongClick = {
                        selectedTrackIds = selectedTrackIds + track.trackId
                    },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }

        // Recently Played Carousel
        if (recentlyPlayed.isNotEmpty()) {
            item {
                SectionHeader(title = "Jump Back In")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentlyPlayed, key = { "rp_${it.trackId}" }) { track ->
                        Column(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable { onPlayTrack(track, recentlyPlayed) }
                        ) {
                            Box {
                                ArtworkImage(
                                    uri = track.artworkUri,
                                    contentDescription = track.title,
                                    modifier = Modifier.size(132.dp),
                                    cornerRadius = 10.dp,
                                    iconSize = 36.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(PurplePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        // Local Albums Carousel
        if (albums.isNotEmpty()) {
            item {
                SectionHeader(title = "Device Albums")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(albums.take(15), key = { it.albumName }) { album ->
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clickable { onOpenAlbum(album.albumName) }
                        ) {
                            ArtworkImage(
                                uri = album.artworkUri,
                                contentDescription = album.albumName,
                                modifier = Modifier.size(136.dp),
                                cornerRadius = 10.dp,
                                iconSize = 36.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.albumName,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.artistName} • ${album.trackCount}",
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

    if (showDeleteConfirm) {
        val toDelete = homePreviewDownloads.filter { it.trackId in selectedTrackIds }
        if (toDelete.isEmpty()) {
            showDeleteConfirm = false
        } else {
            DeleteTracksConfirmDialog(
                count = toDelete.size,
                onDismiss = { showDeleteConfirm = false },
                onConfirm = {
                    showDeleteConfirm = false
                    selectedTrackIds = emptySet()
                    onDeleteTracks(toDelete)
                }
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = PurpleSoft, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
