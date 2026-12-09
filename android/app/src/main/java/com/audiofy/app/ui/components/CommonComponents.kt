package com.audiofy.app.ui.components

import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import com.audiofy.app.ui.glass.LocalEffects
import com.audiofy.app.ui.glass.TagBadge
import com.audiofy.app.ui.glass.glass
import androidx.compose.foundation.background
import com.audiofy.app.ui.theme.LocalAudiofyPalette
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import kotlinx.coroutines.flow.StateFlow
import com.audiofy.app.ui.theme.GradientMid
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ArtworkImage(
    uri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    iconSize: Dp = 24.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (LocalAudiofyPalette.current.solid) SolidColor(PurpleDeep)
                else Brush.linearGradient(listOf(PurpleDeep, ObsidianSurfaceElevated))
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = PurpleSoft.copy(alpha = 0.7f),
            modifier = Modifier.size(iconSize)
        )
        if (!uri.isNullOrBlank()) {
            AsyncImage(
                model = uri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: TrackEntity,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    /** Shown to the right of the ⋮ button on reorderable lists (playlists). */
    dragHandle: (@Composable () -> Unit)? = null,
    /** Hairline above the row, between list items (Home "Downloaded Songs"). */
    showDivider: Boolean = false,
    /** Offered for streamed (not downloaded) songs. */
    onDownload: (() -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val palette = LocalAudiofyPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (showDivider) Modifier.drawBehind {
                    drawLine(
                        palette.divider,
                        Offset(16.dp.toPx(), 0f),
                        Offset(size.width - 16.dp.toPx(), 0f),
                        strokeWidth = 1f
                    )
                } else Modifier
            )
            .then(
                if (selectionMode && isSelected) {
                    Modifier.background(PurpleDeep.copy(alpha = 0.45f))
                } else Modifier
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) PurpleGlow else TextMuted,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(22.dp)
            )
        }
        Box(modifier = Modifier.size(50.dp)) {
            ArtworkImage(
                uri = track.artworkUri,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 10.dp
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = PurpleGlow,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPlaying) PurpleGlow else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.source == TrackSource.STREAM) {
                    Icon(
                        imageVector = Icons.Rounded.CloudQueue,
                        contentDescription = "Streams online",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp)
                    )
                } else if (track.source == TrackSource.SPOTIFY_IMPORT || track.source == TrackSource.YOUTUBE_IMPORT) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloaded",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp)
                    )
                }
                Text(
                    text = "${track.artist}  •  ${formatTimeMs(track.durationMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!selectionMode) {

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = TextSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(ObsidianSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Play Next", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = PurpleSoft) },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Queue", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.QueueMusic, null, tint = PurpleSoft) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = PurpleSoft) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    if (onDownload != null && track.source == TrackSource.STREAM) {
                        DropdownMenuItem(
                            text = { Text("Download", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Download, null, tint = PurpleSoft) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            }
                        )
                    }
                    if (onShare != null) {
                        DropdownMenuItem(
                            text = { Text("Share song", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null, tint = PurpleSoft) },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            }
                        )
                    }
                    if (onRemoveFromPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Delete from playlist", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = PurpleSoft) },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            }
                        )
                    }
                }
            }
            dragHandle?.invoke()
        }
    }
}

@Composable
fun MultiSelectActionBar(
    selectedCount: Int,
    totalCount: Int,
    deleteLabel: String = "Delete",
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onAddSelectedToPlaylist: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PurpleDeep.copy(alpha = 0.85f))
            .border(1.dp, PurplePrimary.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClearSelection, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = TextPrimary)
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$selectedCount / $totalCount selected",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSelectAll, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all", tint = PurpleSoft)
        }
        if (onAddSelectedToPlaylist != null) {
            IconButton(onClick = onAddSelectedToPlaylist, enabled = selectedCount > 0, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.PlaylistAdd,
                    contentDescription = "Add selected to a playlist",
                    tint = if (selectedCount > 0) PurpleSoft else TextSecondary
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Button(
            onClick = onDeleteSelected,
            enabled = selectedCount > 0,
            colors = ButtonDefaults.buttonColors(containerColor = com.audiofy.app.ui.theme.StatusError)
        ) {
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(deleteLabel, color = TextPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DeleteTracksConfirmDialog(
    count: Int,
    title: String = "Delete $count song${if (count == 1) "" else "s"}?",
    message: String = "This removes the selected song${if (count == 1) "" else "s"} from your library and device storage.",
    confirmLabel: String = "Delete",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(title, color = TextPrimary) },
        text = { Text(message, color = TextSecondary) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = com.audiofy.app.ui.theme.StatusError)
            ) {
                Text(confirmLabel, color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = PurpleSoft)
            }
        }
    )
}

@Composable
fun MiniPlayerBar(
    track: TrackEntity,
    isPlaying: Boolean,
    isPreviewMode: Boolean,
    isResolvingPreview: Boolean,
    isPreviewDownloaded: Boolean,
    isPreviewDownloading: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDownloadPreview: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null
) {
    val palette = LocalAudiofyPalette.current
    val effects = LocalEffects.current
    // Water always flows; faster while music plays
    val shape = RoundedCornerShape(28.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .glass(shape, water = 0.32f, seed = 41, pressable = true, motion = if (isPlaying) 1.8f else 0.7f)
            .clip(shape)
            .clickable(onClick = onExpand)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(
                uri = track.artworkUri,
                contentDescription = track.title,
                modifier = Modifier.size(46.dp),
                cornerRadius = 12.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPreviewMode) {
                        TagBadge("STREAM", Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (isResolvingPreview) "Connecting..." else track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                MiniProgressLine(positionMsFlow, durationMsFlow)
            }
            if (onToggleLike != null) {
                LikeButton(isLiked, onToggleLike)
            }
            if (!isPreviewMode) {
                IconButton(onClick = onAddToPlaylist) {
                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Add to playlist", tint = TextPrimary)
                }
            }
            if (isPreviewMode) {
                when {
                    isPreviewDownloaded -> {
                        IconButton(onClick = {}) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Downloaded",
                                tint = if (palette.isLight) palette.accent else palette.textPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    isPreviewDownloading -> {
                        CircularProgressIndicator(
                            color = PurpleGlow,
                            modifier = Modifier.padding(12.dp).size(22.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    else -> {
                        IconButton(onClick = onDownloadPreview) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download song",
                                tint = PurpleGlow
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onTogglePlayPause) {
                if (isResolvingPreview) {
                    CircularProgressIndicator(
                        color = TextPrimary,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = TextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            if (onSkipNext != null) {
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

/** Heart that saves a song to Liked Songs; pops when tapped. */
@Composable
fun LikeButton(liked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val palette = LocalAudiofyPalette.current
    var bump by remember { mutableIntStateOf(0) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (bump % 2 == 1) 1.25f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 600f),
        finishedListener = { if (bump % 2 == 1) bump++ },
        label = "likePop"
    )
    IconButton(onClick = { bump++; onToggle() }, modifier = modifier) {
        Icon(
            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (liked) "Remove from Liked Songs" else "Add to Liked Songs",
            tint = if (liked) palette.accentGlow else palette.textPrimary,
            modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }
        )
    }
}

/** Thin progress line with a glowing thumb. Collects position itself so only it redraws. */
@Composable
private fun MiniProgressLine(positionMsFlow: StateFlow<Long>, durationMsFlow: StateFlow<Long>) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val durationMs by durationMsFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val palette = LocalAudiofyPalette.current
    // Light themes: the accent (white was invisible on white glass); dark themes: white
    val line = if (palette.isLight) palette.accent else Color.White
    val glow = LocalEffects.current.glow
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(end = 4.dp)
            .height(10.dp)
    ) {
        val y = size.height / 2
        val x = size.width * progress
        drawLine(line.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(line, Offset(0f, y), Offset(x, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        if (glow) drawCircle(line.copy(alpha = 0.35f), 7.dp.toPx(), Offset(x, y))
        drawCircle(line, 4.dp.toPx(), Offset(x, y))
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("New Playlist", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PurplePrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PurplePrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name, description) },
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
            ) {
                Text("Create", color = OnAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun AddToPlaylistDialog(
    tracks: List<TrackEntity>,
    playlists: List<PlaylistWithCount>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreateNew: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = if (tracks.size == 1) "Add \"${tracks.first().title}\"" else "Add ${tracks.size} songs to…",
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "create_new") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PurpleDeep.copy(alpha = 0.6f))
                        .clickable(onClick = onCreateNew)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = PurpleSoft)
                    Spacer(Modifier.width(10.dp))
                    Text("Create New Playlist", color = PurpleBadgeText, fontWeight = FontWeight.SemiBold)
                }
                }
                items(playlists, key = { it.playlist.playlistId }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPlaylist(item.playlist.playlistId) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            uri = item.playlist.coverImagePath,
                            contentDescription = item.playlist.name,
                            modifier = Modifier.size(36.dp),
                            cornerRadius = 6.dp,
                            iconSize = 16.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(item.playlist.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.trackCount} tracks", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

fun formatTimeMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val sec = ms / 1000L
    val min = sec / 60L
    val remSec = sec % 60L
    return String.format(Locale.US, "%d:%02d", min, remSec)
}

/** Dominant colour of a cover, toned toward black (dark themes) or white (light themes) for readable text. */
@Composable
fun rememberArtworkTint(uri: String?, fallback: androidx.compose.ui.graphics.Color, isLight: Boolean): androidx.compose.ui.graphics.Color {
    val context = androidx.compose.ui.platform.LocalContext.current
    var color by remember(uri, isLight) { mutableStateOf(fallback) }
    androidx.compose.runtime.LaunchedEffect(uri, isLight) {
        if (uri.isNullOrBlank()) {
            color = fallback
            return@LaunchedEffect
        }
        val bitmap = runCatching {
            val request = coil.request.ImageRequest.Builder(context).data(uri).allowHardware(false).size(96).build()
            (coil.Coil.imageLoader(context).execute(request) as? coil.request.SuccessResult)?.drawable
                ?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap }
        }.getOrNull() ?: return@LaunchedEffect
        val swatch = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            androidx.palette.graphics.Palette.from(bitmap).generate().let { it.vibrantSwatch ?: it.dominantSwatch ?: it.mutedSwatch }
        }
        color = swatch?.let { toneForTheme(androidx.compose.ui.graphics.Color(it.rgb), isLight) } ?: fallback
    }
    return color
}

fun toneForTheme(c: androidx.compose.ui.graphics.Color, isLight: Boolean): androidx.compose.ui.graphics.Color =
    if (isLight) androidx.compose.ui.graphics.lerp(c, androidx.compose.ui.graphics.Color.White, 0.72f)
    else androidx.compose.ui.graphics.lerp(c, androidx.compose.ui.graphics.Color.Black, 0.55f)
