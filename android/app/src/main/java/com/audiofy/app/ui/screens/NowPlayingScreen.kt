package com.audiofy.app.ui.screens

import android.annotation.SuppressLint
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.recs.NowPlayingRecs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.lyrics.LyricsClient
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.playback.EqualizerState
import com.audiofy.app.playback.PlaybackUiState
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.components.formatTimeMs
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.GradientMid
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.LocalAudiofyPalette
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurpleHeaderGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import com.audiofy.app.ui.viewmodel.LyricsUiState
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    isPreviewDownloaded: Boolean,
    isPreviewDownloading: Boolean,
    equalizerState: EqualizerState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onDownloadPreview: () -> Unit,
    onShareTrack: (TrackEntity) -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerBandChange: (Short, Short) -> Unit,
    onEqualizerPreset: (Short) -> Unit,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    recs: NowPlayingRecs = NowPlayingRecs(),
    downloadedTracks: List<TrackEntity> = emptyList(),
    downloadedBySpotifyId: Map<String, TrackEntity> = emptyMap(),
    activeDownloadIds: Set<String> = emptySet(),
    onPreviewTrack: (PreviewTrackRequest) -> Unit = {},
    onDownloadRec: (ExploreTrackHighlight) -> Unit = {},
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit = { _, _ -> },
    onNotInterested: ((ExploreTrackHighlight) -> Unit)? = null,
    songActions: SongActions? = null,
    /** "Wrong lyrics?": look the lyrics up again. */
    onRefetchLyrics: (() -> Unit)? = null
) {
    val track = state.currentTrack ?: return
    // Position changes several times a second: only the seek bar and the lyric line read it, so the
    // rest of the player doesn't redraw on every tick
    val positionState = positionMsFlow.collectAsStateWithLifecycle()
    val durationState = durationMsFlow.collectAsStateWithLifecycle()

    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showFullLyrics by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val lyricsPayload = lyricsState.payload
    // Recomposes only when the active line changes, not on every position tick
    val activeLyricIndex by remember(lyricsPayload) {
        derivedStateOf {
            if (lyricsPayload != null && lyricsPayload.isSynced) {
                LyricsClient.findActiveLineIndex(lyricsPayload.syncedLines, positionState.value)
            } else -1
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(PurpleHeaderGlow, GradientMid, ObsidianBg)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .navigationBarsPadding()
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
                        text = when {
                            state.isPreviewMode -> "ONLINE PREVIEW"
                            track.source == TrackSource.YOUTUBE_IMPORT ||
                                track.source == TrackSource.SPOTIFY_IMPORT -> "DOWNLOADED"
                            else -> "LOCAL LIBRARY"
                        },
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
                IconButton(onClick = { onShareTrack(track) }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share song", tint = TextPrimary)
                }
                IconButton(onClick = { showQueueSheet = true }) {
                    Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue", tint = TextPrimary)
                }
            }

            Spacer(Modifier.height(14.dp))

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

            Spacer(Modifier.height(20.dp))

            // Title + Artist + Download Preview CTA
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
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (state.isResolvingPreview) "Connecting..." else track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PurpleBadgeText.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onToggleLike != null) {
                    com.audiofy.app.ui.components.LikeButton(isLiked, onToggleLike, size = 28.dp)
                }
                if (state.isPreviewMode) {
                    when {
                        isPreviewDownloaded -> {
                            IconButton(onClick = {}) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Downloaded", tint = PurpleSoft, modifier = Modifier.size(28.dp))
                            }
                        }
                        isPreviewDownloading -> {
                            CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.padding(10.dp).size(24.dp), strokeWidth = 2.5.dp)
                        }
                        else -> {
                            Button(
                                onClick = onDownloadPreview,
                                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = OnAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save", color = OnAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            SeekBar(positionState, durationState, onSeekTo)

            Spacer(Modifier.height(10.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Streamed songs skip, shuffle and repeat like any other (the radio keeps the queue going)
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off",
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
                        .background(if (LocalAudiofyPalette.current.solid) SolidColor(PurplePrimary) else Brush.linearGradient(listOf(PurpleGlow, PurplePrimary)))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isResolvingPreview) {
                        CircularProgressIndicator(color = OnAccent, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = OnAccent,
                            modifier = Modifier.size(40.dp)
                        )
                    }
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
                    val label = when (state.repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Repeat one"
                        Player.REPEAT_MODE_ALL -> "Repeat all"
                        else -> "Repeat off"
                    }
                    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Bottom Utility Row (Equalizer, Sleep Timer)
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

            Spacer(Modifier.height(14.dp))

            // Spotify-Style Synced Lyrics Card directly below the player!
            SyncedLyricsCard(
                lyricsState = lyricsState,
                activeLyricIndex = activeLyricIndex,
                onSeekToMs = onSeekTo,
                onExpandFullScreen = { showFullLyrics = true },
                onRefetch = onRefetchLyrics
            )

            // Under the lyrics: the same song in other versions, then different songs like it
            if (recs.seedId == track.trackId) {
                NowPlayingRecsSection(
                    recs = recs,
                    sidePadding = 24.dp,
                    downloadedTracks = downloadedTracks,
                    downloadedBySpotifyId = downloadedBySpotifyId,
                    activeDownloadIds = activeDownloadIds,
                    onPreviewTrack = onPreviewTrack,
                    onDownloadRec = onDownloadRec,
                    onPlayTrack = onPlayTrack,
                    onNotInterested = onNotInterested,
                    songActions = songActions
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        if (showFullLyrics) {
            BackHandler { showFullLyrics = false }
            FullScreenLyricsOverlay(
                trackTitle = track.title,
                trackArtist = track.artist,
                isPlaying = state.isPlaying,
                lyricsState = lyricsState,
                activeLyricIndex = activeLyricIndex,
                onSeekToMs = onSeekTo,
                onTogglePlayPause = onTogglePlayPause,
                onClose = { showFullLyrics = false }
            )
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
                        colors = SwitchDefaults.colors(checkedThumbColor = OnAccent, checkedTrackColor = PurplePrimary)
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
                                        selectedLabelColor = OnAccent,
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

@Composable
private fun SyncedLyricsCard(
    lyricsState: LyricsUiState,
    activeLyricIndex: Int,
    onSeekToMs: (Long) -> Unit,
    onExpandFullScreen: () -> Unit,
    onRefetch: (() -> Unit)? = null
) {
    val payload = lyricsState.payload
    val listState = rememberLazyListState()

    LaunchedEffect(activeLyricIndex) {
        if (activeLyricIndex >= 0 && payload != null && payload.isSynced) {
            listState.animateScrollToItem((activeLyricIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (LocalAudiofyPalette.current.solid) SolidColor(ObsidianSurfaceElevated)
                else Brush.verticalGradient(listOf(PurpleDeep.copy(alpha = 0.92f), GradientMid))
            )
            .border(1.dp, PurplePrimary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Lyrics, null, tint = PurpleSoft, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Lyrics",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (payload?.isSynced == true) {
                Text(
                    text = "SYNCED",
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleBadgeText,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PurplePrimary.copy(alpha = 0.35f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            if (onRefetch != null && !lyricsState.isLoading) {
                IconButton(onClick = onRefetch) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Wrong lyrics? Search again", tint = TextSecondary)
                }
            }
            IconButton(onClick = onExpandFullScreen) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "Expand lyrics", tint = TextPrimary)
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            lyricsState.isLoading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading synced lyrics...", color = PurpleBadgeText)
                }
            }
            payload == null || payload.isEmpty -> {
                Text(
                    text = "Synced lyrics aren't available for this track yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PurpleBadgeText.copy(alpha = 0.75f),
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            }
            payload.isSynced -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(payload.syncedLines) { idx, line ->
                        val isActive = idx == activeLyricIndex
                        val isPast = activeLyricIndex > idx
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 19.sp else 16.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            lineHeight = 25.sp,
                            color = when {
                                isActive -> TextPrimary
                                isPast -> PurpleBadgeText.copy(alpha = 0.42f)
                                else -> PurpleBadgeText.copy(alpha = 0.72f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeekToMs(line.timeMs) }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    payload.plainLines.take(12).forEach { line ->
                        Text(
                            text = line,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PurpleBadgeText.copy(alpha = 0.85f)
                        )
                    }
                    if (payload.plainLines.size > 12) {
                        TextButton(onClick = onExpandFullScreen) {
                            Text("Read full lyrics", color = PurpleGlow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenLyricsOverlay(
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    lyricsState: LyricsUiState,
    activeLyricIndex: Int,
    onSeekToMs: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit
) {
    val payload = lyricsState.payload
    val listState = rememberLazyListState()

    LaunchedEffect(activeLyricIndex) {
        if (activeLyricIndex >= 0 && payload != null && payload.isSynced) {
            listState.animateScrollToItem((activeLyricIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(PurpleHeaderGlow, GradientMid, ObsidianBg)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(trackTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(trackArtist, style = MaterialTheme.typography.bodySmall, color = PurpleBadgeText, maxLines = 1)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close lyrics", tint = TextPrimary)
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                lyricsState.isLoading -> {
                    CircularProgressIndicator(color = PurpleGlow, modifier = Modifier.align(Alignment.Center))
                }
                payload == null || payload.isEmpty -> {
                    Text(
                        text = "No lyrics available for this song.",
                        style = MaterialTheme.typography.titleMedium,
                        color = PurpleBadgeText.copy(alpha = 0.75f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                payload.isSynced -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(payload.syncedLines) { idx, line ->
                            val isActive = idx == activeLyricIndex
                            val isPast = activeLyricIndex > idx
                            Text(
                                text = line.text,
                                fontSize = if (isActive) 25.sp else 20.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                lineHeight = 32.sp,
                                color = when {
                                    isActive -> TextPrimary
                                    isPast -> PurpleBadgeText.copy(alpha = 0.35f)
                                    else -> PurpleBadgeText.copy(alpha = 0.65f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSeekToMs(line.timeMs) }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(payload.plainLines) { _, line ->
                            Text(
                                text = line,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 28.sp,
                                color = PurpleBadgeText.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(PurplePrimary)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = OnAccent,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}


/**
 * "Other versions" (original, slowed, sped up, remix, live…) and "Similar songs" (different songs only,
 * never slowed / reverb / sped-up re-uploads). Each row hides itself when it has nothing to show.
 */
@Composable
private fun NowPlayingRecsSection(
    recs: NowPlayingRecs,
    sidePadding: Dp,
    downloadedTracks: List<TrackEntity>,
    downloadedBySpotifyId: Map<String, TrackEntity>,
    activeDownloadIds: Set<String>,
    onPreviewTrack: (PreviewTrackRequest) -> Unit,
    onDownloadRec: (ExploreTrackHighlight) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onNotInterested: ((ExploreTrackHighlight) -> Unit)?,
    songActions: SongActions?
) {
    // The rows scroll edge to edge, past the player's side padding
    Column(Modifier.bleedHorizontally(sidePadding)) {
        if (recs.versions.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            ExploreHighlightCarousel(
                title = "Other versions",
                subtitle = "${recs.seedTitle}: original, slowed, sped up, remixes",
                icon = Icons.Rounded.Layers,
                items = recs.versions,
                isLoading = false,
                downloadedBySpotifyId = downloadedBySpotifyId,
                downloadedTracks = downloadedTracks,
                activeSpotifyIds = activeDownloadIds,
                albumLabel = "Other versions",
                onPreviewTrack = onPreviewTrack,
                onDownloadHighlight = onDownloadRec,
                onPlayTrack = onPlayTrack,
                songActions = songActions
            )
        }
        if (recs.similar.isNotEmpty() || recs.isLoading) {
            Spacer(Modifier.height(18.dp))
            ExploreHighlightCarousel(
                title = "Similar songs",
                subtitle = if (recs.isLoading) "Finding songs like this one…" else "Different songs with the same feel",
                icon = Icons.Rounded.Waves,
                items = recs.similar,
                isLoading = recs.isLoading,
                downloadedBySpotifyId = downloadedBySpotifyId,
                downloadedTracks = downloadedTracks,
                activeSpotifyIds = activeDownloadIds,
                albumLabel = "Similar songs",
                onPreviewTrack = onPreviewTrack,
                onDownloadHighlight = onDownloadRec,
                onPlayTrack = onPlayTrack,
                onNotInterested = onNotInterested,
                songActions = songActions
            )
        }
    }
}

/** Widens a child by [amount] on both sides so it ignores the parent's horizontal padding. */
private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    if (!constraints.hasBoundedWidth) {
        val p = measurable.measure(constraints)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + extra * 2,
            maxWidth = constraints.maxWidth + extra * 2
        )
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/** Seek bar and times: the only part of the player that reads the position on every tick. */
@Composable
private fun SeekBar(positionState: State<Long>, durationState: State<Long>, onSeekTo: (Long) -> Unit) {
    var draggingPosition by remember { mutableStateOf<Float?>(null) }
    val displayPosMs = draggingPosition?.toLong() ?: positionState.value
    val maxDuration = durationState.value.coerceAtLeast(1L)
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
        ),
        modifier = Modifier.semantics {
            stateDescription = "${formatTimeMs(displayPosMs)} of ${formatTimeMs(maxDuration)}"
        }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(formatTimeMs(displayPosMs), style = MaterialTheme.typography.bodySmall)
        Text(formatTimeMs(maxDuration), style = MaterialTheme.typography.bodySmall)
    }
}

