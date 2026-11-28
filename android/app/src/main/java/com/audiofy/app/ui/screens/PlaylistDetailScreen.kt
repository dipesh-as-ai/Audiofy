package com.audiofy.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.DeleteTracksConfirmDialog
import com.audiofy.app.ui.components.MultiSelectActionBar
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleHeaderGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity?,
    tracks: List<TrackEntity>,
    allLibraryTracks: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onBack: () -> Unit,
    onPlayQueue: (List<TrackEntity>, Int, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onAddTracksToThisPlaylist: (List<String>) -> Unit,
    onRemoveFromPlaylist: (String) -> Unit,
    onRemoveTracksFromPlaylist: (List<String>) -> Unit,
    onResyncSpotify: (String) -> Unit,
    onDeletePlaylist: () -> Unit
) {
    val coverUri = playlist?.coverImagePath ?: tracks.firstNotNullOfOrNull { it.artworkUri }
    val totalMs = tracks.sumOf { it.durationMs }
    var showAddSongsSheet by remember { mutableStateOf(false) }

    CollectionDetailScaffold(
        title = playlist?.name ?: "Playlist",
        subtitle = buildString {
            when (playlist?.source) {
                PlaylistSource.SPOTIFY_IMPORT -> append("Imported from Spotify • ")
                PlaylistSource.YOUTUBE_IMPORT -> append("Imported from YouTube • ")
                else -> Unit
            }
            append("${tracks.size} songs • ${formatTimeMs(totalMs)}")
        },
        badgeText = when (playlist?.source) {
            PlaylistSource.SPOTIFY_IMPORT -> "SPOTIFY PLAYLIST"
            PlaylistSource.YOUTUBE_IMPORT -> "YOUTUBE PLAYLIST"
            else -> null
        },
        artworkUri = coverUri,
        tracks = tracks,
        currentPlayingTrackId = currentPlayingTrackId,
        multiSelectDeleteLabel = "Remove",
        deleteConfirmTitle = { count -> "Remove $count song${if (count == 1) "" else "s"} from playlist?" },
        deleteConfirmMessage = "The audio files will remain on your device.",
        emptyMessage = "This playlist is empty. Add songs from your library or downloads.",
        onBack = onBack,
        onPlayAll = { onPlayQueue(tracks, 0, false) },
        onShuffleAll = { onPlayQueue(tracks, 0, true) },
        onPlayTrack = { idx -> onPlayQueue(tracks, idx, false) },
        onToggleFavorite = onToggleFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onRemoveFromPlaylist = onRemoveFromPlaylist,
        onDeleteSelectedTracks = { selected ->
            onRemoveTracksFromPlaylist(selected.map { it.trackId })
        },
        onAddSongsClick = { showAddSongsSheet = true },
        extraAction = {
            IconButton(onClick = { showAddSongsSheet = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add songs to playlist", tint = TextPrimary)
            }
            val spotifyUrl = playlist?.spotifyUrl
            if (!spotifyUrl.isNullOrBlank()) {
                IconButton(onClick = { onResyncSpotify(spotifyUrl) }) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Sync playlist", tint = PurpleSoft)
                }
            }
            IconButton(onClick = onDeletePlaylist) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextSecondary)
            }
        }
    )

    if (showAddSongsSheet) {
        AddSongsToPlaylistBottomSheet(
            playlistName = playlist?.name ?: "Playlist",
            allLibraryTracks = allLibraryTracks,
            existingTrackIds = remember(tracks) { tracks.map { it.trackId }.toSet() },
            onDismiss = { showAddSongsSheet = false },
            onAddSelected = { selectedIds ->
                showAddSongsSheet = false
                onAddTracksToThisPlaylist(selectedIds)
            }
        )
    }
}

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    tracks: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onBack: () -> Unit,
    onPlayQueue: (List<TrackEntity>, Int, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onDeleteTracks: (List<TrackEntity>) -> Unit
) {
    CollectionDetailScaffold(
        title = title,
        subtitle = subtitle,
        badgeText = null,
        artworkUri = tracks.firstNotNullOfOrNull { it.artworkUri },
        tracks = tracks,
        currentPlayingTrackId = currentPlayingTrackId,
        multiSelectDeleteLabel = "Delete",
        deleteConfirmTitle = { count -> "Delete $count song${if (count == 1) "" else "s"}?" },
        deleteConfirmMessage = "This removes the selected songs from your library and device storage.",
        emptyMessage = "No tracks in this collection yet.",
        onBack = onBack,
        onPlayAll = { onPlayQueue(tracks, 0, false) },
        onShuffleAll = { onPlayQueue(tracks, 0, true) },
        onPlayTrack = { idx -> onPlayQueue(tracks, idx, false) },
        onToggleFavorite = onToggleFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onRemoveFromPlaylist = null,
        onDeleteSelectedTracks = onDeleteTracks,
        onAddSongsClick = null,
        extraAction = {}
    )
}

@Composable
private fun CollectionDetailScaffold(
    title: String,
    subtitle: String,
    badgeText: String?,
    artworkUri: String?,
    tracks: List<TrackEntity>,
    currentPlayingTrackId: String?,
    multiSelectDeleteLabel: String,
    deleteConfirmTitle: (Int) -> String,
    deleteConfirmMessage: String,
    emptyMessage: String,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onRemoveFromPlaylist: ((String) -> Unit)?,
    onDeleteSelectedTracks: (List<TrackEntity>) -> Unit,
    onAddSongsClick: (() -> Unit)?,
    extraAction: @Composable () -> Unit
) {
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val selectionMode = selectedTrackIds.isNotEmpty() && tracks.isNotEmpty()

    BackHandler(enabled = selectedTrackIds.isNotEmpty()) {
        selectedTrackIds = emptySet()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(PurpleHeaderGlow.copy(alpha = 0.75f), ObsidianBg)
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Spacer(Modifier.weight(1f))
                    extraAction()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ArtworkImage(
                        uri = artworkUri,
                        contentDescription = title,
                        modifier = Modifier.size(196.dp),
                        cornerRadius = 14.dp,
                        iconSize = 56.dp
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleBadgeText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(PurpleDeep)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onAddSongsClick != null && tracks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onAddSongsClick,
                            border = BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.65f))
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Songs", color = PurpleBadgeText, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = onShuffleAll,
                        enabled = tracks.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = PurpleSoft, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = onPlayAll,
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(PurplePrimary)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = TextPrimary, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }

        if (selectionMode) {
            item {
                MultiSelectActionBar(
                    selectedCount = selectedTrackIds.count { id -> tracks.any { it.trackId == id } },
                    totalCount = tracks.size,
                    deleteLabel = multiSelectDeleteLabel,
                    onSelectAll = { selectedTrackIds = tracks.map { it.trackId }.toSet() },
                    onClearSelection = { selectedTrackIds = emptySet() },
                    onDeleteSelected = { showDeleteConfirm = true }
                )
            }
        }

        if (tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianSurfaceElevated)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    if (onAddSongsClick != null) {
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onAddSongsClick,
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Songs", color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(tracks.indices.toList(), key = { idx -> "${tracks[idx].trackId}_$idx" }) { idx ->
                val track = tracks[idx]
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
                            onPlayTrack(idx)
                        }
                    },
                    onLongClick = {
                        selectedTrackIds = selectedTrackIds + track.trackId
                    },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onRemoveFromPlaylist = onRemoveFromPlaylist?.let { fn -> { fn(track.trackId) } }
                )
            }
        }
    }

    if (showDeleteConfirm) {
        val toDelete = tracks.filter { it.trackId in selectedTrackIds }
        if (toDelete.isEmpty()) {
            showDeleteConfirm = false
        } else {
            DeleteTracksConfirmDialog(
                count = toDelete.size,
                title = deleteConfirmTitle(toDelete.size),
                message = deleteConfirmMessage,
                confirmLabel = multiSelectDeleteLabel,
                onDismiss = { showDeleteConfirm = false },
                onConfirm = {
                    showDeleteConfirm = false
                    selectedTrackIds = emptySet()
                    onDeleteSelectedTracks(toDelete)
                }
            )
        }
    }
}

private enum class PickerSourceFilter(val label: String) {
    ALL("All"),
    DOWNLOADED("Downloaded"),
    LOCAL("Local")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSongsToPlaylistBottomSheet(
    playlistName: String,
    allLibraryTracks: List<TrackEntity>,
    existingTrackIds: Set<String>,
    onDismiss: () -> Unit,
    onAddSelected: (List<String>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PickerSourceFilter.ALL) }
    var chosenIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filteredTracks = remember(allLibraryTracks, query, filter) {
        val q = query.trim()
        allLibraryTracks.filter { track ->
            val matchesFilter = when (filter) {
                PickerSourceFilter.ALL -> true
                PickerSourceFilter.DOWNLOADED ->
                    track.source == TrackSource.SPOTIFY_IMPORT || track.source == TrackSource.YOUTUBE_IMPORT
                PickerSourceFilter.LOCAL -> track.source == TrackSource.LOCAL_STORAGE
            }
            val matchesQuery = q.isBlank() ||
                track.title.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Songs to \"$playlistName\"",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (chosenIds.isEmpty()) "Tap songs to select" else "${chosenIds.size} selected to add",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleSoft
                    )
                }
                Button(
                    onClick = { onAddSelected(chosenIds.toList()) },
                    enabled = chosenIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                ) {
                    Text("Add (${chosenIds.size})", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search songs, artists, albums...", color = TextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = com.audiofy.app.ui.theme.PurpleGlow,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianBg.copy(alpha = 0.7f),
                    unfocusedContainerColor = ObsidianBg.copy(alpha = 0.7f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PickerSourceFilter.entries) { f ->
                    val selected = filter == f
                    FilterChip(
                        selected = selected,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurplePrimary,
                            selectedLabelColor = TextPrimary,
                            containerColor = ObsidianSurfaceElevated,
                            labelColor = TextSecondary
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (filteredTracks.isEmpty()) {
                Text(
                    text = "No matching songs in your library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    items(filteredTracks, key = { "pick_${it.trackId}" }) { track ->
                        val alreadyAdded = track.trackId in existingTrackIds
                        val isChosen = track.trackId in chosenIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyAdded) {
                                    chosenIds = if (isChosen) chosenIds - track.trackId else chosenIds + track.trackId
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                uri = track.artworkUri,
                                contentDescription = track.title,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 6.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (alreadyAdded) TextSecondary else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} • ${formatTimeMs(track.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (alreadyAdded) {
                                Text(
                                    text = "Added",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PurpleBadgeText,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(PurpleDeep)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isChosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isChosen) "Selected" else "Select",
                                    tint = if (isChosen) com.audiofy.app.ui.theme.PurpleGlow else TextMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
