package com.audiofy.app.ui.screens

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.Sort
import com.audiofy.app.data.model.SortOrder
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.DeleteTracksConfirmDialog
import com.audiofy.app.ui.components.MultiSelectActionBar
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.components.formatTimeMs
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
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import com.audiofy.app.ui.glass.glass

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity?,
    tracks: List<TrackEntity>,
    allLibraryTracks: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onBack: () -> Unit,
    onPlayQueue: (List<TrackEntity>, Int, Boolean) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onAddSelectedToPlaylist: (List<TrackEntity>) -> Unit,
    onAddTracksToThisPlaylist: (List<String>) -> Unit,
    onRemoveFromPlaylist: (String) -> Unit,
    onRemoveTracksFromPlaylist: (List<String>) -> Unit,
    onResyncSpotify: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onReorder: (List<String>) -> Unit,
    onSharePlaylist: () -> Unit,
    onShareTrack: (TrackEntity) -> Unit,
    /** Downloads a streamed song in this playlist. */
    onDownloadTrack: (TrackEntity) -> Unit = {}
) {
    val coverUri = playlist?.coverImagePath ?: tracks.firstNotNullOfOrNull { it.artworkUri }
    val totalMs = tracks.sumOf { it.durationMs }
    var showAddSongsSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    CollectionDetailScaffold(
        title = playlist?.name ?: "Playlist",
        subtitle = buildString {
            when (playlist?.source) {
                PlaylistSource.SPOTIFY_IMPORT,
                PlaylistSource.YOUTUBE_IMPORT -> append("Imported • ")
                else -> Unit
            }
            append("${tracks.size} songs • ${formatTimeMs(totalMs)}")
        },
        badgeText = when (playlist?.source) {
            PlaylistSource.SPOTIFY_IMPORT,
            PlaylistSource.YOUTUBE_IMPORT -> "IMPORTED PLAYLIST"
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
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onAddSelectedToPlaylist = onAddSelectedToPlaylist,
        onRemoveFromPlaylist = onRemoveFromPlaylist,
        onDeleteSelectedTracks = { selected ->
            onRemoveTracksFromPlaylist(selected.map { it.trackId })
        },
        onAddSongsClick = { showAddSongsSheet = true },
        onReorder = onReorder,
        onShareTrack = onShareTrack,
        onDownloadTrack = onDownloadTrack,
        extraAction = {
            if (tracks.isNotEmpty()) {
                IconButton(onClick = onSharePlaylist) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share playlist", tint = TextPrimary)
                }
            }
            IconButton(onClick = { showAddSongsSheet = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add songs to playlist", tint = TextPrimary)
            }
            val spotifyUrl = playlist?.spotifyUrl
            if (!spotifyUrl.isNullOrBlank()) {
                IconButton(onClick = { onResyncSpotify(spotifyUrl) }) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Sync playlist", tint = PurpleSoft)
                }
            }
            // Liked Songs holds every like: no delete for it
            if (playlist != null && !playlist.name.equals(com.audiofy.app.data.repository.LIKED_SONGS, ignoreCase = true)) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextSecondary)
                }
            }
        }
    )

    if (confirmDelete) {
        DeleteTracksConfirmDialog(
            count = tracks.size,
            title = "Delete \"${playlist?.name ?: "this playlist"}\"?",
            message = "The playlist goes away. Its songs stay in your library and on your phone.",
            confirmLabel = "Delete playlist",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDeletePlaylist()
            }
        )
    }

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
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onAddSelectedToPlaylist: (List<TrackEntity>) -> Unit,
    onDeleteTracks: (List<TrackEntity>) -> Unit,
    onShareTrack: (TrackEntity) -> Unit,
    /** Sort menu ("All songs", Downloaded, On this phone): hidden when null. */
    sortOrder: SortOrder? = null,
    onSortChange: ((SortOrder) -> Unit)? = null
) {
    var sortMenu by remember { mutableStateOf(false) }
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
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onAddSelectedToPlaylist = onAddSelectedToPlaylist,
        onRemoveFromPlaylist = null,
        onDeleteSelectedTracks = onDeleteTracks,
        onAddSongsClick = null,
        onReorder = null,
        onShareTrack = onShareTrack,
        extraAction = {
            if (sortOrder != null && onSortChange != null) {
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Sort: ${sortOrder.label}", tint = TextPrimary)
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label, fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal) },
                                onClick = {
                                    sortMenu = false
                                    onSortChange(order)
                                }
                            )
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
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
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onAddSelectedToPlaylist: (List<TrackEntity>) -> Unit,
    onRemoveFromPlaylist: ((String) -> Unit)?,
    onDeleteSelectedTracks: (List<TrackEntity>) -> Unit,
    onAddSongsClick: (() -> Unit)?,
    onReorder: ((List<String>) -> Unit)?,
    onShareTrack: (TrackEntity) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit = {},
    extraAction: @Composable () -> Unit
) {
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Selection can start empty from the header "Select" button (playlists use long-press for drag)
    var selecting by remember { mutableStateOf(false) }

    // Drag-to-reorder: a local copy follows the finger; the new order is saved on release.
    // One stable state for the whole screen: the drag gesture keeps a reference to it, so it must
    // never be swapped for a new one, and a fresh list from the database must not overwrite the
    // order while a song is being dragged.
    val listState = rememberLazyListState()
    var ordered by remember { mutableStateOf(tracks) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val currentTracks by rememberUpdatedState(tracks)
    val currentOnReorder by rememberUpdatedState(onReorder)
    LaunchedEffect(tracks) {
        if (draggingId == null) ordered = tracks
    }
    var findQuery by rememberSaveable { mutableStateOf("") }
    // Live on-device find: updates on every keystroke, accent/case-insensitive, all words must match
    val visible = remember(ordered, findQuery) {
        TextMatch.filter(ordered, findQuery) { t -> listOf(t.title, t.artist, t.album, t.albumArtist) }
    }
    val haptics = LocalHapticFeedback.current

    fun onDragMoved(delta: Float) {
        val id = draggingId ?: return
        dragOffset += delta
        val info = listState.layoutInfo
        val dragged = info.visibleItemsInfo.firstOrNull { it.key == id } ?: return
        val center = dragged.offset + dragOffset + dragged.size / 2f
        val target = info.visibleItemsInfo.firstOrNull { item ->
            item.key != id && ordered.any { it.trackId == item.key } &&
                center > item.offset && center < item.offset + item.size
        }
        if (target != null) {
            val from = ordered.indexOfFirst { it.trackId == id }
            val to = ordered.indexOfFirst { it.trackId == target.key }
            if (from >= 0 && to >= 0) {
                ordered = PlaylistReorder.move(ordered, from, to)
                dragOffset += (dragged.offset - target.offset).toFloat()
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        // Auto-scroll when the row is dragged near the top or bottom edge
        val edge = 120f
        val top = dragged.offset + dragOffset
        val bottom = top + dragged.size
        when {
            bottom > info.viewportEndOffset - edge -> listState.dispatchRawDelta(18f)
            top < info.viewportStartOffset + edge && listState.firstVisibleItemIndex > 0 -> listState.dispatchRawDelta(-18f)
        }
    }

    /** "Move up" / "Move down" for screen-reader users (dragging needs sight and a held finger). */
    fun moveBy(id: String, delta: Int): Boolean {
        val from = ordered.indexOfFirst { it.trackId == id }
        val to = from + delta
        if (from < 0 || to !in ordered.indices) return false
        ordered = ordered.toMutableList().apply { add(to, removeAt(from)) }
        currentOnReorder?.invoke(ordered.map { it.trackId })
        return true
    }

    fun onDragFinished() {
        if (draggingId != null) {
            val newIds = ordered.map { it.trackId }
            val savedIds = currentTracks.map { it.trackId }
            if (newIds != savedIds && newIds.toSet() == savedIds.toSet()) {
                currentOnReorder?.invoke(newIds)
            } else if (newIds != savedIds) {
                // Songs were added/removed mid-drag: drop the drag and show the saved list
                ordered = currentTracks
            }
        }
        draggingId = null
        dragOffset = 0f
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val selectionMode = (selecting || selectedTrackIds.isNotEmpty()) && tracks.isNotEmpty()
    fun clearSelection() {
        selectedTrackIds = emptySet()
        selecting = false
    }

    BackHandler(enabled = selectionMode) { clearSelection() }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "header") {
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
                    if (tracks.isNotEmpty() && !selectionMode) {
                        IconButton(onClick = { selecting = true }) {
                            Icon(Icons.Rounded.Checklist, contentDescription = "Select songs", tint = PurpleSoft, modifier = Modifier.size(26.dp))
                        }
                    }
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
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = OnAccent, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }

        if (selectionMode) {
            item {
                MultiSelectActionBar(
                    selectedCount = selectedTrackIds.count { id -> visible.any { it.trackId == id } },
                    totalCount = visible.size,
                    deleteLabel = multiSelectDeleteLabel,
                    // "All" means every song on screen: a find query narrows what Select all picks
                    onSelectAll = { selectedTrackIds = visible.map { it.trackId }.toSet() },
                    onClearSelection = { clearSelection() },
                    onDeleteSelected = { showDeleteConfirm = true },
                    onAddSelectedToPlaylist = {
                        val chosen = visible.filter { it.trackId in selectedTrackIds }
                        if (chosen.isNotEmpty()) {
                            onAddSelectedToPlaylist(chosen)
                            clearSelection()
                        }
                    }
                )
            }
        }

        if (tracks.size > 1) {
            item(key = "find_in_list") {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = {
                        findQuery = it
                        // Never keep songs selected that the new filter hides
                        selectedTrackIds = emptySet()
                    },
                    placeholder = { Text(if (onReorder != null) "Find in this playlist" else "Find a song here", color = TextSecondary) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PurpleSoft) },
                    trailingIcon = {
                        if (findQuery.isNotEmpty()) {
                            IconButton(onClick = { findQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PurpleGlow,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianSurfaceElevated,
                        unfocusedContainerColor = ObsidianSurfaceElevated,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = PurpleGlow
                    )
                )
                if (findQuery.isNotBlank() && visible.isEmpty()) {
                    Text(
                        "No songs here match \"$findQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                        .clip(RoundedCornerShape(22.dp))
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
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = OnAccent)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Songs", color = OnAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(visible, key = { _, t -> t.trackId }) { _, track ->
                val isSelected = track.trackId in selectedTrackIds
                val isDragging = track.trackId == draggingId
                // In playlists, holding anywhere on a song picks it up for drag-to-reorder
                val reorderable = onReorder != null && ordered.size > 1 && findQuery.isBlank()
                val dragGesture = if (reorderable) {
                    Modifier.pointerInput(track.trackId) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingId = track.trackId
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                onDragMoved(amount.y)
                            },
                            onDragEnd = { onDragFinished() },
                            onDragCancel = { onDragFinished() }
                        )
                    }
                } else {
                    Modifier
                }
                val rowModifier = if (isDragging) {
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            translationY = dragOffset
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 16f
                        }
                        .background(ObsidianSurfaceElevated)
                } else {
                    Modifier.animateItemPlacement()
                }
                val a11yMoves = if (onReorder != null && findQuery.isBlank()) {
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction("Move up") { moveBy(track.trackId, -1) },
                            CustomAccessibilityAction("Move down") { moveBy(track.trackId, 1) }
                        )
                    }
                } else {
                    Modifier
                }
                Box(rowModifier.then(dragGesture).then(a11yMoves)) {
                    TrackRow(
                        track = track,
                        isPlaying = track.trackId == currentPlayingTrackId,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onClick = {
                            // Releasing a held (dragged) row must not also start playback
                            if (draggingId != null) return@TrackRow
                            if (selectionMode) {
                                selectedTrackIds = if (isSelected) {
                                    selectedTrackIds - track.trackId
                                } else {
                                    selectedTrackIds + track.trackId
                                }
                            } else {
                                onPlayTrack(tracks.indexOfFirst { it.trackId == track.trackId }.coerceAtLeast(0))
                            }
                        },
                        onLongClick = if (onReorder != null) {
                            null // hold = drag in playlists; removing is in the ⋮ menu
                        } else {
                            { selectedTrackIds = selectedTrackIds + track.trackId }
                        },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onRemoveFromPlaylist = onRemoveFromPlaylist?.let { fn -> { fn(track.trackId) } },
                        onShare = { onShareTrack(track) },
                        onDownload = { onDownloadTrack(track) },
                        dragHandle = if (reorderable) {
                            {
                                Icon(
                                    Icons.Rounded.DragHandle,
                                    contentDescription = "Hold and drag to reorder",
                                    tint = if (isDragging) PurpleGlow else TextSecondary,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .padding(10.dp)
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val toDelete = visible.filter { it.trackId in selectedTrackIds }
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
                    clearSelection()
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
        val bySource = allLibraryTracks.filter { track ->
            when (filter) {
                PickerSourceFilter.ALL -> true
                PickerSourceFilter.DOWNLOADED ->
                    track.source == TrackSource.SPOTIFY_IMPORT || track.source == TrackSource.YOUTUBE_IMPORT
                PickerSourceFilter.LOCAL -> track.source == TrackSource.LOCAL_STORAGE
            }
        }
        TextMatch.filter(bySource, query) { t -> listOf(t.title, t.artist, t.album) }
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
                    Text("Add (${chosenIds.size})", color = OnAccent, fontWeight = FontWeight.Bold)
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
                            selectedLabelColor = OnAccent,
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

/** Pure list move used by drag-to-reorder (kept separate so it can be unit tested). */
internal object PlaylistReorder {
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from == to || from !in list.indices || to !in list.indices) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }
}
