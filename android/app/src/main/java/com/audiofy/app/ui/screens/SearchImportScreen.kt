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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.TrackRow
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import com.audiofy.app.ui.viewmodel.SpotifyPreviewState

@Composable
fun SearchImportScreen(
    spotifyUrlInput: String,
    onSpotifyUrlChange: (String) -> Unit,
    onFetchPreview: (String) -> Unit,
    onClearPreview: () -> Unit,
    onStartImport: (SpotifyMetadata) -> Unit,
    previewState: SpotifyPreviewState,
    activeDownloads: List<DownloadJobEntity>,
    onOpenDownloadsScreen: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchResults: List<TrackEntity>,
    currentPlayingTrackId: String?,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        item {
            Text(
                text = "Import & Search",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)
            )
        }

        // Spotify Direct Import Hero Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(PurpleDeep.copy(alpha = 0.85f), ObsidianSurface)
                        )
                    )
                    .border(1.dp, PurplePrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Link, null, tint = PurpleSoft)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Import Directly from Spotify",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste a Spotify Song, Album, or Playlist URL (or Share directly from the Spotify app). Audiofy saves high-quality M4A tracks into Downloaded & Playlists.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleBadgeText.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = spotifyUrlInput,
                    onValueChange = onSpotifyUrlChange,
                    placeholder = { Text("https://open.spotify.com/playlist/...", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        if (spotifyUrlInput.isNotBlank()) {
                            IconButton(onClick = {
                                onSpotifyUrlChange("")
                                onClearPreview()
                            }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = TextSecondary)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PurpleGlow,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianBg.copy(alpha = 0.65f),
                        unfocusedContainerColor = ObsidianBg.copy(alpha = 0.65f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                onSpotifyUrlChange(clip)
                                onFetchPreview(clip)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste Link", color = PurpleBadgeText)
                    }

                    Button(
                        onClick = { onFetchPreview(spotifyUrlInput) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Text("Fetch Tracks", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Spotify Preview Card / Loading / Error
        item {
            when (previewState) {
                SpotifyPreviewState.Idle -> Unit
                SpotifyPreviewState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurface)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = PurpleGlow,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Extracting Spotify tracklist & artwork...", color = TextPrimary)
                    }
                }
                is SpotifyPreviewState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(StatusError.copy(alpha = 0.14f))
                            .border(1.dp, StatusError.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Text(previewState.message, color = StatusError, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is SpotifyPreviewState.Ready -> {
                    val meta = previewState.metadata
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, PurplePrimary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                            .padding(14.dp)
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
                                Text(
                                    text = meta.type.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PurpleSoft
                                )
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

                        if (meta.mayBeCappedAt100) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Note: Spotify's public embed exposes up to 100 tracks per playlist.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleSoft
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        meta.tracks.take(6).forEach { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${t.index}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PurpleSoft,
                                    modifier = Modifier.width(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = t.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(t.durationStr, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (meta.tracks.size > 6) {
                            Text(
                                text = "+ ${meta.tracks.size - 6} more tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleSoft,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Button(
                            onClick = { onStartImport(meta) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = TextPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Import & Download (${meta.tracks.size} M4A)",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Active Download Banner
        if (activeDownloads.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurpleDeep.copy(alpha = 0.65f))
                        .clickable(onClick = onOpenDownloadsScreen)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = PurpleGlow,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Downloading ${activeDownloads.size} tracks in background",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = activeDownloads.firstOrNull()?.title.orEmpty(),
                            color = PurpleBadgeText,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onOpenDownloadsScreen) {
                        Text("View", color = PurpleSoft)
                    }
                }
            }
        }

        // Local Library Search
        item {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Search Your Library",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Songs, artists, or albums on device...", color = TextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Clear, null, tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PurplePrimary,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(Modifier.height(8.dp))
        }

        if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
            item {
                Text(
                    text = "No matching local or downloaded songs found for \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(searchResults, key = { "sr_${it.trackId}" }) { track ->
                TrackRow(
                    track = track,
                    isPlaying = track.trackId == currentPlayingTrackId,
                    onClick = { onPlayTrack(track, searchResults) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }
    }
}
