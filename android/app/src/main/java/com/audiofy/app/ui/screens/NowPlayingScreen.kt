package com.audiofy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.playback.EqualizerState
import com.audiofy.app.playback.PlaybackUiState
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.formatTimeMs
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
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    equalizerState: EqualizerState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerBandChange: (Short, Short) -> Unit,
    onEqualizerPreset: (Short) -> Unit
) {
    val track = state.currentTrack ?: return
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    var draggingPosition by remember { mutableStateOf<Float?>(null) }
    val displayPosMs = draggingPosition?.toLong() ?: state.positionMs
    val maxDuration = state.durationMs.coerceAtLeast(1L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(PurpleHeaderGlow, Color(0xFF1A0E33), ObsidianBg)
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Minimize",
                    tint = TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (track.source == TrackSource.SPOTIFY_IMPORT) "SPOTIFY IMPORT" else "LOCAL LIBRARY",
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleSoft,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = track.album,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { showQueueSheet = true }) {
                Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue", tint = TextPrimary)
            }
        }

        Spacer(Modifier.weight(0.5f))

        // Large Album Art
        ArtworkImage(
            uri = track.artworkUri,
            contentDescription = track.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp)),
            cornerRadius = 18.dp,
            iconSize = 84.dp
        )

        Spacer(Modifier.weight(0.5f))

        // Title + Artist + Favorite
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PurpleBadgeText.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { onToggleFavorite(track) }) {
                Icon(
                    imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (track.isFavorite) PurpleGlow else TextSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Seekbar
        Slider(
            value = displayPosMs.toFloat().coerceIn(0f, maxDuration.toFloat()),
            onValueChange = { draggingPosition = it },
            onValueChangeFinished = {
                draggingPosition?.let { onSeekTo(it.toLong()) }
                draggingPosition = null
            },
            valueRange = 0f..maxDuration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = PurpleGlow,
                inactiveTrackColor = ObsidianBorder
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatTimeMs(displayPosMs), style = MaterialTheme.typography.bodySmall)
            Text(formatTimeMs(maxDuration), style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(12.dp))

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (state.shuffleEnabled) PurpleGlow else TextMuted,
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = TextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(PurpleGlow, PurplePrimary))
                    )
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = TextPrimary,
                    modifier = Modifier.size(40.dp)
                )
            }

            IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = TextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(onClick = onCycleRepeat) {
                val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                }
                val tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) PurpleGlow else TextMuted
                Icon(icon, contentDescription = "Repeat", tint = tint, modifier = Modifier.size(26.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        // Bottom Utility Row (Equalizer, Sleep Timer, Queue)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TextButton(onClick = { showEqSheet = true }) {
                Icon(Icons.Rounded.Equalizer, null, tint = PurpleSoft, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Equalizer", color = TextSecondary)
            }
            TextButton(onClick = { showSleepDialog = true }) {
                Icon(
                    Icons.Rounded.Timer,
                    null,
                    tint = if (state.sleepTimerRemainingMs != null) PurpleGlow else PurpleSoft,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = state.sleepTimerRemainingMs?.let { formatTimeMs(it) } ?: "Sleep Timer",
                    color = if (state.sleepTimerRemainingMs != null) PurpleGlow else TextSecondary
                )
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = ObsidianSurface
        ) {
            Text(
                text = "Up Next (${state.queue.size})",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyColumn(
                modifier = Modifier.height(380.dp)
            ) {
                itemsIndexed(state.queue) { idx, qTrack ->
                    val current = idx == state.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSkipToQueueIndex(idx)
                                showQueueSheet = false
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            uri = qTrack.artworkUri,
                            contentDescription = qTrack.title,
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 6.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = qTrack.title,
                                color = if (current) PurpleGlow else TextPrimary,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(qTrack.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Text(formatTimeMs(qTrack.durationMs), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (showEqSheet) {
        ModalBottomSheet(
            onDismissRequest = { showEqSheet = false },
            containerColor = ObsidianSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio Equalizer", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = equalizerState.enabled,
                        onCheckedChange = onEqualizerEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = PurplePrimary)
                    )
                }
                if (!equalizerState.available) {
                    Text(
                        "Start playing audio to initialize device equalizer bands.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    if (equalizerState.presets.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(equalizerState.presets) { idx, name ->
                                val selected = equalizerState.activePresetIndex == idx.toShort()
                                FilterChip(
                                    selected = selected,
                                    onClick = { onEqualizerPreset(idx.toShort()) },
                                    label = { Text(name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PurplePrimary,
                                        selectedLabelColor = TextPrimary,
                                        containerColor = ObsidianSurfaceElevated,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    equalizerState.bands.forEach { band ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${band.centerFreqHz} Hz",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.width(64.dp)
                            )
                            Slider(
                                value = band.levelMb.toFloat(),
                                onValueChange = { onEqualizerBandChange(band.index, it.toInt().toShort()) },
                                valueRange = equalizerState.minLevelMb.toFloat()..equalizerState.maxLevelMb.toFloat(),
                                enabled = equalizerState.enabled,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = PurpleGlow,
                                    activeTrackColor = PurplePrimary
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Sleep Timer", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 15, 30, 45, 60).forEach { mins ->
                        Text(
                            text = "$mins minutes",
                            color = PurpleBadgeText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianSurfaceElevated)
                                .clickable {
                                    onSetSleepTimer(mins)
                                    showSleepDialog = false
                                }
                                .padding(12.dp)
                        )
                    }
                    if (state.sleepTimerRemainingMs != null) {
                        Text(
                            text = "Turn off timer",
                            color = PurpleSoft,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetSleepTimer(null)
                                    showSleepDialog = false
                                }
                                .padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}
