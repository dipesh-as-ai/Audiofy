package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.finder.FinderResult
import com.audiofy.app.data.finder.FinderState
import com.audiofy.app.data.finder.RankedCandidate
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

/** "Song finder" body for the Search tab: actions, progress, the identified song and its YouTube match. */
internal fun LazyListScope.songFinderItems(
    state: FinderState,
    onFind: () -> Unit,
    onPickVideo: () -> Unit,
    onPreview: (FinderResult, RankedCandidate) -> Unit,
    onDownload: (FinderResult, RankedCandidate) -> Unit
) {
    item(key = "finder_actions") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onFind,
                enabled = state !is FinderState.Working,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = OnAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Find song", color = OnAccent, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onPickVideo,
                enabled = state !is FinderState.Working,
                modifier = Modifier.weight(1f),
                border = androidx.compose.foundation.BorderStroke(1.dp, PurpleSoft.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.VideoLibrary, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Saved video", color = PurpleBadgeText, maxLines = 1)
            }
        }
    }

    when (state) {
        FinderState.Idle -> item(key = "finder_hint") {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text("Heard a song in a reel?", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Paste a YouTube Short or Instagram reel link, or pick a video saved on your phone. " +
                        "Audiofy finds the exact version (original, remix, slowed or sped up) and gets that same song for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        is FinderState.Working -> item(key = "finder_working") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianSurface)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(color = PurpleGlow, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(state.stage, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }

        is FinderState.Failed -> item(key = "finder_failed") {
            Text(
                state.message,
                color = StatusError,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StatusError.copy(alpha = 0.12f))
                    .padding(14.dp)
            )
        }

        is FinderState.Found -> {
            item(key = "finder_song") { IdentifiedSongCard(state.result, onPreview, onDownload) }
            if (state.result.alternatives.isNotEmpty()) {
                item(key = "finder_alt_header") {
                    Text(
                        if (state.result.isExact) "Not this version? Other uploads" else "Other versions",
                        style = MaterialTheme.typography.titleSmall,
                        color = PurpleSoft,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 2.dp)
                    )
                }
                items(state.result.alternatives, key = { "alt_${it.item.id}" }) { cand ->
                    CandidateRow(cand, onPreview = { onPreview(state.result, cand) }, onDownload = { onDownload(state.result, cand) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentifiedSongCard(
    result: FinderResult,
    onPreview: (FinderResult, RankedCandidate) -> Unit,
    onDownload: (FinderResult, RankedCandidate) -> Unit
) {
    val song = result.song
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianSurfaceElevated)
            .border(1.dp, PurplePrimary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(
                uri = song.coverUrl.ifBlank { result.best?.item?.coverUrl },
                contentDescription = song.title,
                modifier = Modifier.size(84.dp),
                cornerRadius = 12.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val extra = listOf(song.album, song.year).filter { it.isNotBlank() }.joinToString(" • ")
                if (extra.isNotBlank()) Text(extra, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            result.badges.forEach { Badge(it) }
        }
        Spacer(Modifier.height(8.dp))
        Text(result.source.label, style = MaterialTheme.typography.bodySmall, color = PurpleSoft)

        val best = result.best
        if (best == null) {
            Spacer(Modifier.height(8.dp))
            Text("Couldn't find this exact version on YouTube.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
            Spacer(Modifier.height(12.dp))
            Text(
                if (result.isExact) "Exact match on YouTube" else "Best guess on YouTube. Check the other versions below.",
                style = MaterialTheme.typography.labelMedium,
                color = if (result.isExact) TextPrimary else PurpleSoft
            )
            Text(
                "${best.item.title} • ${best.item.subtitle}" + if (best.item.durationMs > 0) " • ${formatTimeMs(best.item.durationMs)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onPreview(result, best) },
                    modifier = Modifier.weight(1f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PurpleGlow.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = PurpleGlow)
                    Spacer(Modifier.width(4.dp))
                    Text("Preview", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onDownload(result, best) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                ) {
                    Icon(Icons.Rounded.Download, null, tint = OnAccent)
                    Spacer(Modifier.width(4.dp))
                    Text("Download", color = OnAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(cand: RankedCandidate, onPreview: () -> Unit, onDownload: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(uri = cand.item.coverUrl.ifBlank { null }, contentDescription = cand.item.title, modifier = Modifier.size(48.dp), cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(cand.item.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                cand.item.subtitle + if (cand.item.durationMs > 0) " • ${formatTimeMs(cand.item.durationMs)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPreview) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = PurpleGlow) }
        IconButton(onClick = onDownload) { Icon(Icons.Rounded.Download, contentDescription = "Download", tint = PurpleSoft) }
    }
}

@Composable
private fun Badge(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = PurpleBadgeText,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PurpleDeep)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
