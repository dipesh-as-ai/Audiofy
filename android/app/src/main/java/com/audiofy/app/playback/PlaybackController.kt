package com.audiofy.app.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.repository.AudiofyRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingMs: Long? = null
)

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudiofyRepository,
    val equalizerManager: EqualizerManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedTrackId: String? = null
    private var pendingPlayRequest: Triple<List<TrackEntity>, Int, Boolean>? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    init {
        connectToService()
    }

    private fun connectToService() {
        val sessionToken = SessionToken(context, ComponentName(context, AudiofyMediaService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachPlayerListener(mc)
                    startPositionTicker()
                    syncStateFromExistingPlayer(mc)

                    pendingPlayRequest?.let { (tracks, idx, shuffle) ->
                        pendingPlayRequest = null
                        playQueue(tracks, idx, shuffle)
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun syncStateFromExistingPlayer(mc: MediaController) {
        if (mc.mediaItemCount <= 0) return
        val idx = mc.currentMediaItemIndex.coerceIn(0, mc.mediaItemCount - 1)
        val item = mc.getMediaItemAt(idx)
        val existingQueue = _uiState.value.queue
        val matchedTrack = existingQueue.getOrNull(idx)
        _uiState.update {
            it.copy(
                currentIndex = idx,
                isPlaying = mc.isPlaying,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = mc.duration.coerceAtLeast(matchedTrack?.durationMs ?: 0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode,
                currentTrack = matchedTrack ?: it.currentTrack ?: TrackEntity(
                    trackId = item.mediaId,
                    title = item.mediaMetadata.title?.toString() ?: "Playing",
                    artist = item.mediaMetadata.artist?.toString() ?: "Audiofy",
                    album = item.mediaMetadata.albumTitle?.toString() ?: "",
                    filePath = item.localConfiguration?.uri?.toString().orEmpty(),
                    artworkUri = item.mediaMetadata.artworkUri?.toString()
                )
            )
        }
    }

    private fun attachPlayerListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncCurrentIndexFromPlayer(mc)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _uiState.update {
                    it.copy(
                        durationMs = mc.duration.coerceAtLeast(
                            it.currentTrack?.durationMs ?: 0L
                        )
                    )
                }
            }
        })
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (true) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    _uiState.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.coerceAtLeast(it.currentTrack?.durationMs ?: 0L)
                        )
                    }
                }
                delay(400)
            }
        }
    }

    private fun syncCurrentIndexFromPlayer(mc: MediaController) {
        val idx = mc.currentMediaItemIndex
        val queue = _uiState.value.queue
        val track = queue.getOrNull(idx)
        _uiState.update {
            it.copy(
                currentIndex = idx,
                currentTrack = track ?: it.currentTrack,
                positionMs = 0L,
                durationMs = mc.duration.coerceAtLeast(track?.durationMs ?: 0L)
            )
        }
        if (track != null && track.trackId != lastRecordedTrackId) {
            lastRecordedTrackId = track.trackId
            scope.launch(Dispatchers.IO) {
                repository.recordTrackPlayed(track.trackId)
            }
        }
    }

    private fun ensureForegroundMediaServiceStarted() {
        val intent = Intent(context, AudiofyMediaService::class.java).apply {
            action = AudiofyMediaService.ACTION_START_FOREGROUND
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun playTrack(track: TrackEntity, queue: List<TrackEntity> = listOf(track)) {
        val index = queue.indexOfFirst { it.trackId == track.trackId }.coerceAtLeast(0)
        playQueue(queue.ifEmpty { listOf(track) }, startIndex = index, shuffle = false)
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        ensureForegroundMediaServiceStarted()

        val mc = controller
        if (mc == null) {
            pendingPlayRequest = Triple(tracks, startIndex, shuffle)
            return
        }

        val clampedIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val mediaItems = tracks.map { it.toMediaItem() }

        _uiState.update {
            it.copy(
                queue = tracks,
                currentIndex = clampedIndex,
                currentTrack = tracks[clampedIndex],
                shuffleEnabled = shuffle,
                positionMs = 0L,
                durationMs = tracks[clampedIndex].durationMs
            )
        }

        mc.shuffleModeEnabled = shuffle
        mc.setMediaItems(mediaItems, clampedIndex, 0L)
        mc.prepare()
        mc.play()

        val started = tracks[clampedIndex]
        lastRecordedTrackId = started.trackId
        scope.launch(Dispatchers.IO) {
            repository.recordTrackPlayed(started.trackId)
        }
    }

    fun addToQueue(track: TrackEntity) {
        val mc = controller ?: return
        if (_uiState.value.queue.isEmpty()) {
            playTrack(track)
            return
        }
        _uiState.update { it.copy(queue = it.queue + track) }
        mc.addMediaItem(track.toMediaItem())
    }

    fun playNext(track: TrackEntity) {
        val mc = controller ?: return
        val currentQueue = _uiState.value.queue
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        val insertPos = (mc.currentMediaItemIndex + 1).coerceIn(0, currentQueue.size)
        val updated = currentQueue.toMutableList().apply { add(insertPos, track) }
        _uiState.update { it.copy(queue = updated) }
        mc.addMediaItem(insertPos, track.toMediaItem())
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index !in _uiState.value.queue.indices) return
        ensureForegroundMediaServiceStarted()
        mc.seekTo(index, 0L)
        mc.play()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            ensureForegroundMediaServiceStarted()
            mc.play()
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        val next = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        val next = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mc.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        var remaining = minutes * 60_000L
        _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
        sleepTimerJob = scope.launch {
            while (remaining > 0L) {
                delay(1000L)
                remaining -= 1000L
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            controller?.pause()
            _uiState.update { it.copy(sleepTimerRemainingMs = null) }
        }
    }

    private fun TrackEntity.toMediaItem(): MediaItem {
        val playableUri = when {
            contentUri.startsWith("content://") || contentUri.startsWith("file://") -> Uri.parse(contentUri)
            filePath.startsWith("/") -> Uri.fromFile(File(filePath))
            else -> Uri.parse(filePath)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .apply {
                artworkUri?.let { art ->
                    runCatching { setArtworkUri(Uri.parse(art)) }
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(trackId)
            .setUri(playableUri)
            .setMediaMetadata(metadata)
            .build()
    }
}
