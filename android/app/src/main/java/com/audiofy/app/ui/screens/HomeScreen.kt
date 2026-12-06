package com.audiofy.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.ui.components.DeleteTracksConfirmDialog
import com.audiofy.app.ui.components.MultiSelectActionBar
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.glass.ArtTile
import com.audiofy.app.ui.glass.GlassCard
import com.audiofy.app.ui.glass.GlassCircleButton
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.glass.GlassPlayBubble
import com.audiofy.app.ui.glass.ScreenHeader
import com.audiofy.app.ui.glass.SectionHeader
import com.audiofy.app.ui.theme.Aqua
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
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onDeleteTracks: (List<TrackEntity>) -> Unit,
    onShareTrack: (TrackEntity) -> Unit,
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "home_header") {
            ScreenHeader(title = greeting) {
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

        // Quick picks: 2-column glass pills with an icon (no artwork), as in the mockup
        val quickPlaylists = allPlaylists.take(6)
        if (quickPlaylists.isNotEmpty()) {
            item(key = "home_quick") {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    quickPlaylists.chunked(2).forEach { pair ->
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

        if (importedPlaylists.isNotEmpty()) {
            item(key = "home_imported") {
                SectionHeader(title = "Imported Playlists", actionLabel = "See all", onAction = onOpenDownloadedTab)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(importedPlaylists, key = { it.playlist.playlistId }) { pl ->
                        Column(Modifier.width(150.dp)) {
                            ArtTile(
                                artUri = pl.playlist.coverImagePath,
                                contentDescription = pl.playlist.name,
                                modifier = Modifier.size(150.dp),
                                seed = pl.playlist.playlistId.hashCode(),
                                onClick = { onOpenPlaylist(pl.playlist.playlistId) }
                            ) {
                                GlassPlayBubble(
                                    onClick = { onOpenPlaylist(pl.playlist.playlistId) },
                                    contentDescription = "Open ${pl.playlist.name}"
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = pl.playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pl.trackCount} songs  •  Imported",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        if (downloadedTracks.isNotEmpty()) {
            item(key = "home_downloads_header") {
                SectionHeader(
                    title = "Downloaded Songs",
                    icon = Icons.Rounded.Download,
                    actionLabel = "See all (${downloadedTracks.size})",
                    onAction = onOpenDownloadedTab
                )
            }
            if (selectionMode) {
                item(key = "home_select_bar") {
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
            itemsIndexed(homePreviewDownloads, key = { _, t -> "dl_${t.trackId}" }) { index, track ->
                val isSelected = track.trackId in selectedTrackIds
                TrackRow(
                    track = track,
                    isPlaying = track.trackId == currentPlayingTrackId,
                    selectionMode = selectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (selectionMode) {
                            selectedTrackIds = if (isSelected) selectedTrackIds - track.trackId else selectedTrackIds + track.trackId
                        } else {
                            onPlayTrack(track, downloadedTracks)
                        }
                    },
                    onLongClick = { selectedTrackIds = selectedTrackIds + track.trackId },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onShare = { onShareTrack(track) },
                    showDivider = index > 0
                )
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

        if (albums.isNotEmpty()) {
            item(key = "home_albums") {
                SectionHeader(title = "Device Albums", icon = Icons.Rounded.Album)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(albums.take(15), key = { it.albumName }) { album ->
                        Column(Modifier.width(136.dp)) {
                            ArtTile(
                                artUri = album.artworkUri,
                                contentDescription = album.albumName,
                                modifier = Modifier.size(136.dp),
                                corner = 20.dp,
                                seed = album.albumName.hashCode(),
                                onClick = { onOpenAlbum(album.albumName) }
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(album.albumName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${album.artistName} • ${album.trackCount}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "home_bottom_space") { Spacer(Modifier.fillMaxWidth().height(8.dp)) }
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
