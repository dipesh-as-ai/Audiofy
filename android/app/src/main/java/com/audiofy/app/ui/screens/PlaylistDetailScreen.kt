package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleHeaderGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity?,
    tracks: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onBack: () -> Unit,
    onPlayQueue: (List<TrackEntity>, Int, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onRemoveFromPlaylist: (String) -> Unit,
    onResyncSpotify: (String) -> Unit,
    onDeletePlaylist: () -> Unit
) {
    val coverUri = playlist?.coverImagePath ?: tracks.firstNotNullOfOrNull { it.artworkUri }
    val totalMs = tracks.sumOf { it.durationMs }

    CollectionDetailScaffold(
        title = playlist?.name ?: "Playlist",
        subtitle = buildString {
            if (playlist?.source == PlaylistSource.SPOTIFY_IMPORT) append("Imported from Spotify • ")
            append("${tracks.size} songs • ${formatTimeMs(totalMs)}")
        },
        badgeText = if (playlist?.source == PlaylistSource.SPOTIFY_IMPORT) "SPOTIFY PLAYLIST" else null,
        artworkUri = coverUri,
        tracks = tracks,
        currentPlayingTrackId = currentPlayingTrackId,
        onBack = onBack,
        onPlayAll = { onPlayQueue(tracks, 0, false) },
        onShuffleAll = { onPlayQueue(tracks, 0, true) },
        onPlayTrack = { idx -> onPlayQueue(tracks, idx, false) },
        onToggleFavorite = onToggleFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onRemoveFromPlaylist = onRemoveFromPlaylist,
        extraAction = {
            val spotifyUrl = playlist?.spotifyUrl
            if (!spotifyUrl.isNullOrBlank()) {
                IconButton(onClick = { onResyncSpotify(spotifyUrl) }) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Sync Spotify", tint = PurpleSoft)
                }
            }
            if (playlist != null) {
                IconButton(onClick = onDeletePlaylist) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextSecondary)
                }
            }
        }
    )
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
    onAddToPlaylist: (TrackEntity) -> Unit
) {
    CollectionDetailScaffold(
        title = title,
        subtitle = subtitle,
        badgeText = null,
        artworkUri = tracks.firstNotNullOfOrNull { it.artworkUri },
        tracks = tracks,
        currentPlayingTrackId = currentPlayingTrackId,
        onBack = onBack,
        onPlayAll = { onPlayQueue(tracks, 0, false) },
        onShuffleAll = { onPlayQueue(tracks, 0, true) },
        onPlayTrack = { idx -> onPlayQueue(tracks, idx, false) },
        onToggleFavorite = onToggleFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onRemoveFromPlaylist = null,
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
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onRemoveFromPlaylist: ((String) -> Unit)?,
    extraAction: @Composable () -> Unit
) {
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
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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

        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No tracks in this collection yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(tracks.indices.toList(), key = { idx -> "${tracks[idx].trackId}_$idx" }) { idx ->
                val track = tracks[idx]
                TrackRow(
                    track = track,
                    isPlaying = track.trackId == currentPlayingTrackId,
                    onClick = { onPlayTrack(idx) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onRemoveFromPlaylist = onRemoveFromPlaylist?.let { fn -> { fn(track.trackId) } }
                )
            }
        }
    }
}
