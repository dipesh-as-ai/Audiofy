package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

/**
 * Dedicated Playlists tab: create a playlist, then play or shuffle any playlist in one tap.
 * Rows open the existing PlaylistDetailScreen for adding, removing and renaming.
 */
@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistWithCount>,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onPlayPlaylist: (playlistId: String, shuffle: Boolean) -> Unit
) {
    val (imported, own) = playlists.partition {
        it.playlist.source == PlaylistSource.SPOTIFY_IMPORT || it.playlist.source == PlaylistSource.YOUTUBE_IMPORT
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "pl_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playlists", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                Button(
                    onClick = onCreatePlaylist,
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary),
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = OnAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New playlist", color = OnAccent, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (playlists.isEmpty()) {
            item(key = "pl_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = PurpleSoft.copy(alpha = 0.7f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No playlists yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap New playlist, or open any song's menu and choose Add to playlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (own.isNotEmpty()) {
            item(key = "pl_own_title") { PlaylistSectionTitle("Your playlists") }
            items(own, key = { "own_${it.playlist.playlistId}" }) { pl ->
                PlaylistPlayRow(pl, onOpenPlaylist, onPlayPlaylist)
            }
        }
        if (imported.isNotEmpty()) {
            item(key = "pl_imported_title") { PlaylistSectionTitle("Imported") }
            items(imported, key = { "imp_${it.playlist.playlistId}" }) { pl ->
                PlaylistPlayRow(pl, onOpenPlaylist, onPlayPlaylist)
            }
        }
    }
}

@Composable
private fun PlaylistSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun PlaylistPlayRow(
    pl: PlaylistWithCount,
    onOpenPlaylist: (String) -> Unit,
    onPlayPlaylist: (String, Boolean) -> Unit
) {
    val id = pl.playlist.playlistId
    PlaylistListRow(
        pl = pl,
        onClick = { onOpenPlaylist(id) },
        trailing = {
            if (pl.trackCount > 0) {
                IconButton(onClick = { onPlayPlaylist(id, true) }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle ${pl.playlist.name}", tint = PurpleSoft)
                }
                IconButton(onClick = { onPlayPlaylist(id, false) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${pl.playlist.name}", tint = PurpleGlow)
                }
            }
        }
    )
}
