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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import com.audiofy.app.data.model.FolderSummary
import com.audiofy.app.data.model.LibraryFilter
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.SortOrder
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.DeleteTracksConfirmDialog
import com.audiofy.app.ui.components.MultiSelectActionBar
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    activeFilter: LibraryFilter,
    onFilterChange: (LibraryFilter) -> Unit,
    sortOrder: SortOrder,
    onSortOrderChange: (SortOrder) -> Unit,
    allTracks: List<TrackEntity>,
    downloadedTracks: List<TrackEntity>,
    localTracks: List<TrackEntity>,
    playlists: List<PlaylistWithCount>,
    importedPlaylists: List<PlaylistWithCount>,
    artists: List<ArtistSummary>,
    albums: List<AlbumSummary>,
    folders: List<FolderSummary>,
    activeDownloads: List<DownloadJobEntity>,
    currentPlayingTrackId: String?,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayQueue: (List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onDeleteTracks: (List<TrackEntity>) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onOpenDownloadsScreen: () -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val activeTrackList = when (activeFilter) {
        LibraryFilter.DOWNLOADED -> downloadedTracks
        LibraryFilter.LOCAL_SONGS -> localTracks
        LibraryFilter.ALL -> allTracks
        else -> emptyList()
    }
    val selectionMode = selectedTrackIds.isNotEmpty() && activeTrackList.isNotEmpty()

    BackHandler(enabled = selectedTrackIds.isNotEmpty()) {
        selectedTrackIds = emptySet()
    }

    val filterChips = listOf(
        LibraryFilter.ALL to "All Songs",
        LibraryFilter.DOWNLOADED to "Downloaded",
        LibraryFilter.PLAYLISTS to "Playlists",
        LibraryFilter.LOCAL_SONGS to "Local Storage",
        LibraryFilter.ARTISTS to "Artists",
        LibraryFilter.ALBUMS to "Albums",
        LibraryFilter.FOLDERS to "Folders"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Your Library",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onOpenDownloadsScreen) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = "Download queue",
                    tint = if (activeDownloads.isNotEmpty()) PurpleGlow else TextSecondary
                )
            }
            IconButton(onClick = onCreatePlaylistClick) {
                Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = TextPrimary)
            }
        }

        // Spotify-like Purple Filter Pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filterChips) { (filter, label) ->
                val selected = activeFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedTrackIds = emptySet()
                        onFilterChange(filter)
                    },
                    label = {
                        Text(
                            text = label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PurplePrimary,
                        selectedLabelColor = TextPrimary,
                        containerColor = ObsidianSurfaceElevated,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = PurpleGlow
                    ),
                    shape = CircleShape
                )
            }
        }

        if (selectionMode) {
            MultiSelectActionBar(
                selectedCount = selectedTrackIds.count { id -> activeTrackList.any { it.trackId == id } },
                totalCount = activeTrackList.size,
                deleteLabel = "Delete",
                onSelectAll = { selectedTrackIds = activeTrackList.map { it.trackId }.toSet() },
                onClearSelection = { selectedTrackIds = emptySet() },
                onDeleteSelected = { showDeleteConfirm = true }
            )
        }

        // Sort + Quick Play bar for track views
        if (activeFilter in listOf(LibraryFilter.ALL, LibraryFilter.DOWNLOADED, LibraryFilter.LOCAL_SONGS)) {
            val activeList = activeTrackList
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { sortMenuOpen = true }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Sort, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${sortOrder.label} • ${activeList.size}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                        modifier = Modifier.background(ObsidianSurfaceElevated)
                    ) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        order.label,
                                        color = if (order == sortOrder) PurpleGlow else TextPrimary
                                    )
                                },
                                onClick = {
                                    sortMenuOpen = false
                                    onSortOrderChange(order)
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                if (activeList.isNotEmpty()) {
                    IconButton(onClick = { onPlayQueue(activeList, true) }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle all", tint = PurpleSoft)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PurplePrimary)
                            .clickable { onPlayQueue(activeList, false) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play all", tint = TextPrimary)
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            when (activeFilter) {
                LibraryFilter.ALL -> {
                    if (allTracks.isEmpty()) {
                        item { EmptyLibraryHint("No songs yet. Grant storage permission, or search a song in the Search tab.") }
                    } else {
                        items(allTracks, key = { "all_${it.trackId}" }) { track ->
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
                                        onPlayTrack(track, allTracks)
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
                }

                LibraryFilter.DOWNLOADED -> {
                    if (importedPlaylists.isNotEmpty()) {
                        item {
                            Text(
                                text = "Downloaded Playlists (${importedPlaylists.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = PurpleSoft,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(importedPlaylists, key = { "dlpl_${it.playlist.playlistId}" }) { pl ->
                            PlaylistListRow(pl = pl, onClick = { onOpenPlaylist(pl.playlist.playlistId) })
                        }
                    }
                    item {
                        Text(
                            text = "Downloaded Songs (${downloadedTracks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = PurpleSoft,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    if (downloadedTracks.isEmpty()) {
                        item { EmptyLibraryHint("Nothing downloaded yet. Search a song or paste a playlist link in the Search tab.") }
                    } else {
                        items(downloadedTracks, key = { "dl_${it.trackId}" }) { track ->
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
                }

                LibraryFilter.PLAYLISTS -> {
                    if (playlists.isEmpty()) {
                        item { EmptyLibraryHint("Create a playlist, or import one from the Search tab, to see it here.") }
                    } else {
                        items(playlists, key = { "pl_${it.playlist.playlistId}" }) { pl ->
                            PlaylistListRow(pl = pl, onClick = { onOpenPlaylist(pl.playlist.playlistId) })
                        }
                    }
                }

                LibraryFilter.LOCAL_SONGS -> {
                    if (localTracks.isEmpty()) {
                        item { EmptyLibraryHint("No local internal storage songs detected.") }
                    } else {
                        items(localTracks, key = { "loc_${it.trackId}" }) { track ->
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
                                        onPlayTrack(track, localTracks)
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
                }

                LibraryFilter.ARTISTS -> {
                    items(artists, key = { "art_${it.artistName}" }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist.artistName) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(PurpleDeep),
                                contentAlignment = Alignment.Center
                            ) {
                                if (artist.artworkUri != null) {
                                    ArtworkImage(
                                        uri = artist.artworkUri,
                                        contentDescription = artist.artistName,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 26.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.Person, null, tint = PurpleSoft)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(artist.artistName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${artist.trackCount} songs • ${artist.albumCount} albums", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                LibraryFilter.ALBUMS -> {
                    items(albums, key = { "alb_${it.albumName}" }) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAlbum(album.albumName) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                uri = album.artworkUri,
                                contentDescription = album.albumName,
                                modifier = Modifier.size(54.dp),
                                cornerRadius = 8.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.albumName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.artistName} • ${album.trackCount} songs", style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Rounded.Album, null, tint = PurpleSoft.copy(alpha = 0.7f))
                        }
                    }
                }

                LibraryFilter.FOLDERS -> {
                    items(folders, key = { "fld_${it.folderPath}" }) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFolder(folder.folderPath, folder.folderName) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianSurfaceElevated)
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Folder, null, tint = PurpleSoft)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.folderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(folder.folderPath, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${folder.trackCount}", style = MaterialTheme.typography.labelMedium, color = PurpleSoft)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val toDelete = activeTrackList.filter { it.trackId in selectedTrackIds }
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
internal fun PlaylistListRow(
    pl: PlaylistWithCount,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = pl.playlist.coverImagePath,
            contentDescription = pl.playlist.name,
            modifier = Modifier.size(58.dp),
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pl.playlist.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pl.playlist.source == PlaylistSource.SPOTIFY_IMPORT || pl.playlist.source == PlaylistSource.YOUTUBE_IMPORT) {
                    Text(
                        text = "IMPORTED",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleBadgeText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PurpleDeep)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = "${pl.trackCount} songs",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        trailing()
    }
}

@Composable
private fun EmptyLibraryHint(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
    )
}
