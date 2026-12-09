package com.audiofy.app.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.PreviewTrackRequest
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.stream.StreamTracks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PLAYLIST: the queue is a playlist / All songs and plays in order.
 * RADIO: one song was played on its own; similar songs keep being added after it ([RadioQueue]).
 */
enum class QueueMode { PLAYLIST, RADIO }

@Immutable
data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingMs: Long? = null,
    /** A streamed song is still loading (finding its audio / buffering). */
    val isResolvingPreview: Boolean = false,
    val queueMode: QueueMode = QueueMode.PLAYLIST,
    /** Changes every time a new queue starts, so late radio results never land in a newer queue. */
    val queueSession: Long = 0L
) {
    /** The current song plays from the internet (not downloaded). */
    val isPreviewMode: Boolean get() = StreamTracks.isStream(currentTrack)

    /** Download / share details of the current streamed song. */
    val previewRequest: PreviewTrackRequest?
        get() = currentTrack?.takeIf { StreamTracks.isStream(it) }?.let { StreamTracks.toPreviewRequest(it) }
}

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudiofyRepository,
    val equalizerManager: EqualizerManager,
    private val streamResolver: StreamResolver
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedTrackId: String? = null
    /** Measures real listening time per song for the recommendation profile. */
    private val listenTracker = ListenTracker()
    private var lastSnapshotPersistMs: Long = 0L
    private class PendingPlay(val tracks: List<TrackEntity>, val index: Int, val shuffle: Boolean, val mode: QueueMode)
    private var pendingPlayRequest: PendingPlay? = null
    /** Streams that already got their one automatic retry after an error. */
    private val retriedStreams = HashSet<String>()
    /** A stream failed while offline: play it again once the network is back. */
    @Volatile private var waitingForNetwork = false
    private var networkCallbackRegistered = false

    private fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Resumes a stream that failed offline as soon as a network is available again. */
    private fun watchNetwork() {
        if (networkCallbackRegistered) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (!waitingForNetwork) return
                    scope.launch {
                        if (!waitingForNetwork) return@launch
                        waitingForNetwork = false
                        retriedStreams.clear()
                        _uiState.value.currentTrack?.let { streamResolver.invalidate(it.contentUri) }
                        liveController()?.let { mc ->
                            mc.prepare()
                            mc.play()
                        }
                    }
                }
            })
            networkCallbackRegistered = true
        }
    }
    // Declared before init{} so its initializer can't reset the flag after connectToService() sets it
    private var isConnecting = false

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short notices for the user (a stream that couldn't play, …). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    // Isolated position & duration flows so 400ms ticks don't recompose the entire app tree
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    init {
        restoreSavedSnapshotIntoUi()
        connectToService()
    }

    /**
     * Returns a connected controller, or null after kicking off a reconnect. The media service is
     * destroyed on task removal / system kill while this singleton survives, so a cached controller
     * can go stale; without reconnecting, every later play/pause would silently no-op.
     */
    private fun liveController(): MediaController? {
        val mc = controller
        if (mc != null && mc.isConnected) return mc
        controller = null
        connectToService()
        return null
    }

    private fun connectToService() {
        if (isConnecting || controller?.isConnected == true) return
        isConnecting = true
        val sessionToken = SessionToken(context, ComponentName(context, AudiofyMediaService::class.java))
        val future = MediaController.Builder(context, sessionToken)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(disconnected: MediaController) {
                    if (controller === disconnected) {
                        controller = null
                        positionJob?.cancel()
                    }
                }
            })
            .buildAsync()
        future.addListener(
            {
                isConnecting = false
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachPlayerListener(mc)
                    if (mc.isPlaying) startPositionTicker()
                    if (mc.mediaItemCount > 0) {
                        syncStateFromExistingPlayer(mc)
                    } else if (pendingPlayRequest == null) {
                        prepareRestoredQueuePaused(mc)
                    }

                    pendingPlayRequest?.let { p ->
                        pendingPlayRequest = null
                        startQueue(p.tracks, p.index, p.shuffle, p.mode)
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun prepareRestoredQueuePaused(mc: MediaController) {
        val state = _uiState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val clampedIndex = state.currentIndex.coerceIn(0, queue.lastIndex)
        val resumePos = _positionMs.value.coerceAtLeast(0L)
        mc.shuffleModeEnabled = state.shuffleEnabled
        mc.repeatMode = state.repeatMode
        mc.playWhenReady = false
        mc.setMediaItems(queue.map { it.toMediaItem() }, clampedIndex, resumePos)
        mc.prepare()
    }

    private fun syncStateFromExistingPlayer(mc: MediaController) {
        if (mc.mediaItemCount <= 0) return
        val idx = mc.currentMediaItemIndex.coerceIn(0, mc.mediaItemCount - 1)
        val item = mc.getMediaItemAt(idx)
        val existingQueue = _uiState.value.queue
        val matchedTrack = existingQueue.getOrNull(idx)
        _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
        _durationMs.value = mc.duration.coerceAtLeast(matchedTrack?.durationMs ?: 0L)
        _uiState.update {
            it.copy(
                currentIndex = idx,
                isPlaying = mc.isPlaying,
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
                // The ticker runs only while music plays (it restarts here after a swipe-away too)
                if (isPlaying) {
                    waitingForNetwork = false
                    startPositionTicker()
                }
                if (!isPlaying && mc.mediaItemCount > 0) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    _positionMs.value = pos
                    persistPlaybackSnapshot(overridePositionMs = pos)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                retriedStreams.clear()
                syncCurrentIndexFromPlayer(mc)
                markLoading(mc.playbackState)
                prefetchNext(mc)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                persistPlaybackSnapshot()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode) }
                persistPlaybackSnapshot()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finishListen()
                markLoading(playbackState)
                val trackDur = _uiState.value.currentTrack?.durationMs ?: 0L
                val playerDur = mc.duration.takeIf { it > 0L } ?: trackDur
                _durationMs.value = playerDur.coerceAtLeast(0L)
            }

            override fun onPlayerError(error: PlaybackException) {
                val track = _uiState.value.currentTrack
                _uiState.update { it.copy(isPlaying = false, isResolvingPreview = false) }
                if (track == null) return
                if (!StreamTracks.isStream(track)) {
                    // A file that was moved or deleted: say so and go on with the next song
                    if (mc.hasNextMediaItem()) {
                        _messages.tryEmit("Couldn't play \"${track.title}\" (the file may have moved), playing the next song")
                        mc.seekToNextMediaItem()
                        mc.prepare()
                        mc.play()
                    } else {
                        _messages.tryEmit("Couldn't play \"${track.title}\". The file may have moved or been deleted.")
                    }
                    return
                }
                // Offline: skipping would only fail song after song. Wait, and carry on when the network is back.
                if (!isOnline()) {
                    waitingForNetwork = true
                    watchNetwork()
                    _messages.tryEmit("You're offline. \"${track.title}\" will play when you're back online.")
                    return
                }
                // Streams: the link may have expired. Fetch a fresh one once, then move on.
                streamResolver.invalidate(track.contentUri)
                if (retriedStreams.add(track.trackId)) {
                    mc.prepare()
                    mc.play()
                } else if (mc.hasNextMediaItem()) {
                    _messages.tryEmit("Couldn't stream \"${track.title}\", playing the next song")
                    mc.seekToNextMediaItem()
                    mc.prepare()
                    mc.play()
                } else {
                    _messages.tryEmit("Couldn't stream \"${track.title}\". Check your connection.")
                }
            }
        })
    }

    /** Looks up the next streamed song's audio now, so it starts without a wait. */
    private fun prefetchNext(mc: MediaController) {
        val next = mc.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET } ?: return
        streamResolver.prefetch(_uiState.value.queue.getOrNull(next)?.contentUri)
    }

    private fun markLoading(playbackState: Int) {
        val loading = playbackState == Player.STATE_BUFFERING && StreamTracks.isStream(_uiState.value.currentTrack)
        if (loading != _uiState.value.isResolvingPreview) _uiState.update { it.copy(isResolvingPreview = loading) }
    }

    /** Position updates and listen timing while music plays; stops by itself when playback stops. */
    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (true) {
                val mc = controller
                val playing = mc?.isPlaying == true
                listenTracker.tick(isPlaying = playing)
                if (!playing) break // onIsPlayingChanged(true) starts it again
                if (mc != null) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    _positionMs.value = pos
                    val trackDur = _uiState.value.currentTrack?.durationMs ?: 0L
                    val playerDur = mc.duration.takeIf { it > 0L } ?: trackDur
                    if (playerDur > 0L) {
                        _durationMs.value = playerDur
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastSnapshotPersistMs >= 4_000L) {
                        lastSnapshotPersistMs = now
                        persistPlaybackSnapshot(overridePositionMs = pos)
                    }
                }
                delay(350)
            }
        }
    }

    private fun syncCurrentIndexFromPlayer(mc: MediaController) {
        val idx = mc.currentMediaItemIndex
        val queue = _uiState.value.queue
        val track = queue.getOrNull(idx)
        _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
        _durationMs.value = mc.duration.takeIf { it > 0L } ?: (track?.durationMs ?: 0L)
        _uiState.update {
            it.copy(
                currentIndex = idx,
                currentTrack = track ?: it.currentTrack
            )
        }
        persistPlaybackSnapshot()
        if (track != null && (mc.playWhenReady || mc.isPlaying) && track.trackId != listenTracker.currentTrackId) {
            beginListen(track, isPreview = StreamTracks.isStream(track), sourceUrl = track.sourceUrl)
        }
        if (track != null && !StreamTracks.isStream(track) && (mc.playWhenReady || mc.isPlaying) && track.trackId != lastRecordedTrackId) {
            lastRecordedTrackId = track.trackId
            scope.launch(Dispatchers.IO) {
                repository.recordTrackPlayed(track.trackId)
            }
        }
    }

    /** Closes the previous song's listen (if any) and starts measuring [track]. */
    private fun beginListen(track: TrackEntity, isPreview: Boolean, sourceUrl: String?) {
        val previous = listenTracker.begin(
            trackId = track.trackId,
            title = track.title,
            artist = track.artist,
            durationMs = track.durationMs,
            wasPreview = isPreview,
            videoId = ListenRules.videoIdFor(track.trackId, sourceUrl ?: track.sourceUrl)
        )
        saveListen(previous)
    }

    private fun finishListen() = saveListen(listenTracker.finish())

    private fun saveListen(event: com.audiofy.app.data.local.ListenEventEntity?) {
        if (event == null) return
        scope.launch(Dispatchers.IO) { runCatching { repository.recordListen(event) } }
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

    /** Plays a playlist / list in order (next song = next in the list). */
    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0, shuffle: Boolean = false) =
        startQueue(tracks, startIndex, shuffle, QueueMode.PLAYLIST)

    /** Plays one song on its own; similar songs follow it ([RadioQueue] keeps adding them). */
    fun playRadio(seed: TrackEntity) = startQueue(listOf(seed), 0, shuffle = false, mode = QueueMode.RADIO)

    /**
     * Adds songs to the end of the current radio queue. Ignored if a different queue started since
     * ([session]) or the queue is a playlist.
     */
    fun appendToRadio(session: Long, tracks: List<TrackEntity>) {
        val state = _uiState.value
        if (state.queueMode != QueueMode.RADIO || state.queueSession != session) return
        val have = state.queue.mapTo(HashSet()) { it.trackId }
        val fresh = tracks.filter { have.add(it.trackId) }
        if (fresh.isEmpty()) return
        val mc = liveController() ?: return
        _uiState.update { it.copy(queue = it.queue + fresh) }
        mc.addMediaItems(fresh.map { it.toMediaItem() })
        persistPlaybackSnapshot()
    }

    private fun startQueue(tracks: List<TrackEntity>, startIndex: Int, shuffle: Boolean, mode: QueueMode) {
        if (tracks.isEmpty()) return
        ensureForegroundMediaServiceStarted()

        val mc = liveController()
        if (mc == null) {
            pendingPlayRequest = PendingPlay(tracks, startIndex, shuffle, mode)
            return
        }
        retriedStreams.clear()

        val clampedIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val mediaItems = tracks.map { it.toMediaItem() }

        _positionMs.value = 0L
        _durationMs.value = tracks[clampedIndex].durationMs
        _uiState.update {
            it.copy(
                queue = tracks,
                currentIndex = clampedIndex,
                currentTrack = tracks[clampedIndex],
                shuffleEnabled = shuffle,
                isResolvingPreview = StreamTracks.isStream(tracks[clampedIndex]),
                queueMode = mode,
                queueSession = it.queueSession + 1,
                // Radio never repeats one song or the whole short queue
                repeatMode = if (mode == QueueMode.RADIO) Player.REPEAT_MODE_OFF else it.repeatMode
            )
        }

        if (mode == QueueMode.RADIO) mc.repeatMode = Player.REPEAT_MODE_OFF
        mc.shuffleModeEnabled = shuffle
        mc.setMediaItems(mediaItems, clampedIndex, 0L)
        mc.prepare()
        mc.play()
        persistPlaybackSnapshot(overridePositionMs = 0L)

        val started = tracks[clampedIndex]
        beginListen(started, isPreview = StreamTracks.isStream(started), sourceUrl = started.sourceUrl)
        lastRecordedTrackId = started.trackId
        if (!StreamTracks.isStream(started)) {
            scope.launch(Dispatchers.IO) {
                repository.recordTrackPlayed(started.trackId)
            }
        }
    }

    fun addToQueue(track: TrackEntity) {
        val mc = liveController() ?: return
        if (_uiState.value.queue.isEmpty()) {
            playTrack(track)
            return
        }
        _uiState.update { it.copy(queue = it.queue + track) }
        mc.addMediaItem(track.toMediaItem())
        persistPlaybackSnapshot()
    }

    fun playNext(track: TrackEntity) {
        val mc = liveController() ?: return
        val currentQueue = _uiState.value.queue
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        val insertPos = (mc.currentMediaItemIndex + 1).coerceIn(0, currentQueue.size)
        val updated = currentQueue.toMutableList().apply { add(insertPos, track) }
        _uiState.update { it.copy(queue = updated) }
        mc.addMediaItem(insertPos, track.toMediaItem())
        persistPlaybackSnapshot()
    }

    fun skipToQueueIndex(index: Int) {
        val mc = liveController() ?: return
        if (index !in _uiState.value.queue.indices) return
        ensureForegroundMediaServiceStarted()
        if (mc.mediaItemCount == 0) {
            mc.setMediaItems(_uiState.value.queue.map { it.toMediaItem() }, index, 0L)
            mc.prepare()
        } else {
            mc.seekTo(index, 0L)
        }
        mc.play()
    }

    fun togglePlayPause() {
        val mc = liveController() ?: return
        if (mc.isPlaying) {
            mc.pause()
            return
        }
        val state = _uiState.value
        val queue = state.queue
        if (mc.mediaItemCount == 0 && queue.isNotEmpty()) {
            // Re-prepare a paused snapshot (for example a restored preview track after reopen)
            ensureForegroundMediaServiceStarted()
            val clampedIdx = state.currentIndex.coerceIn(0, queue.lastIndex)
            val resumePos = _positionMs.value.coerceAtLeast(0L)
            mc.shuffleModeEnabled = state.shuffleEnabled
            mc.repeatMode = state.repeatMode
            mc.setMediaItems(queue.map { it.toMediaItem() }, clampedIdx, resumePos)
            mc.prepare()
            mc.play()
            return
        }
        ensureForegroundMediaServiceStarted()
        // After an error (e.g. offline stream) the player is idle: prepare again before playing
        if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) mc.prepare()
        mc.play()
    }

    fun skipNext() {
        val mc = liveController() ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = liveController() ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
            _positionMs.value = 0L
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
            _positionMs.value = 0L
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = liveController() ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        if (mc.mediaItemCount > 0) {
            mc.seekTo(clamped)
        }
        _positionMs.value = clamped
        persistPlaybackSnapshot(overridePositionMs = clamped)
    }

    fun toggleShuffle() {
        val mc = liveController() ?: return
        val next = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val mc = liveController() ?: return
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
            StreamTracks.isStreamUri(contentUri) -> Uri.parse(contentUri)
            contentUri.startsWith("content://") || contentUri.startsWith("file://") ||
                contentUri.startsWith("http://") || contentUri.startsWith("https://") -> Uri.parse(contentUri)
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

    fun onTaskRemovedStopPlayback() {
        // The ticker stops on its own once playback stops, and starts again with the next play
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(isPlaying = false, sleepTimerRemainingMs = null) }
    }

    fun removeTracksFromQueue(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        val state = _uiState.value
        val oldQueue = state.queue
        if (oldQueue.none { it.trackId in trackIds }) return

        val currentTrackId = state.currentTrack?.trackId
        val newQueue = oldQueue.filterNot { it.trackId in trackIds }
        val mc = controller

        if (newQueue.isEmpty()) {
            mc?.pause()
            mc?.clearMediaItems()
            _positionMs.value = 0L
            _durationMs.value = 0L
            _uiState.value = PlaybackUiState()
            prefs.edit().remove(KEY_PLAYBACK_SNAPSHOT).apply()
            return
        }

        val newIndex = if (currentTrackId != null && currentTrackId !in trackIds) {
            newQueue.indexOfFirst { it.trackId == currentTrackId }.coerceAtLeast(0)
        } else {
            state.currentIndex.coerceIn(0, newQueue.lastIndex)
        }
        val wasCurrentRemoved = currentTrackId in trackIds
        val nextTrack = newQueue[newIndex]
        _uiState.update {
            it.copy(
                queue = newQueue,
                currentIndex = newIndex,
                currentTrack = nextTrack,
                isPlaying = if (wasCurrentRemoved) false else it.isPlaying
            )
        }
        if (mc != null) {
            if (wasCurrentRemoved) {
                mc.pause()
                mc.setMediaItems(newQueue.map { it.toMediaItem() }, newIndex, 0L)
                mc.prepare()
                _positionMs.value = 0L
                _durationMs.value = nextTrack.durationMs
            } else {
                // Remove items from highest index to lowest to preserve controller indices
                for (i in oldQueue.indices.reversed()) {
                    if (oldQueue[i].trackId in trackIds && i < mc.mediaItemCount) {
                        mc.removeMediaItem(i)
                    }
                }
            }
        }
        persistPlaybackSnapshot()
    }

    fun persistPlaybackSnapshot(
        overridePositionMs: Long? = null,
        syncCommit: Boolean = false
    ) {
        val state = _uiState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val clampedIdx = state.currentIndex.coerceIn(0, queue.lastIndex)
        val pos = (overridePositionMs ?: _positionMs.value).coerceAtLeast(0L)
        val snapshot = SavedPlaybackSnapshot(
            queue = queue.take(MAX_PERSISTED_QUEUE).map { it.toSnapshot() },
            currentIndex = clampedIdx.coerceAtMost((MAX_PERSISTED_QUEUE - 1).coerceAtLeast(0)),
            positionMs = pos,
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = state.repeatMode,
            queueMode = state.queueMode
        )
        runCatching {
            val payload = json.encodeToString(snapshot)
            val editor = prefs.edit().putString(KEY_PLAYBACK_SNAPSHOT, payload)
            if (syncCommit) editor.commit() else editor.apply()
        }
    }

    private fun restoreSavedSnapshotIntoUi() {
        val raw = prefs.getString(KEY_PLAYBACK_SNAPSHOT, null) ?: return
        val saved = runCatching { json.decodeFromString<SavedPlaybackSnapshot>(raw) }.getOrNull() ?: return
        if (saved.queue.isEmpty()) return

        val restoredTracks = saved.queue.mapNotNull { snap ->
            val isStream = StreamTracks.isStreamUri(snap.contentUri) || snap.trackId.startsWith("preview_")
            val valid = isStream ||
                snap.contentUri.startsWith("content://") ||
                snap.contentUri.startsWith("http://") ||
                snap.contentUri.startsWith("https://") ||
                (snap.filePath.startsWith("/") && File(snap.filePath).exists())
            when {
                !valid -> null
                // 2.0 and older: a one-song "preview" with an expiring link becomes a stream
                isStream -> StreamTracks.upgradeLegacy(
                    snap.toTrackEntity().let { t -> t.copy(sourceUrl = t.sourceUrl ?: saved.previewRequest?.sourceUrl) }
                )
                else -> snap.toTrackEntity()
            }
        }
        if (restoredTracks.isEmpty()) return

        val idx = saved.currentIndex.coerceIn(0, restoredTracks.lastIndex)
        val current = restoredTracks[idx]
        val restoredPos = saved.positionMs.coerceIn(0L, current.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)

        _positionMs.value = restoredPos
        _durationMs.value = current.durationMs
        _uiState.value = PlaybackUiState(
            currentTrack = current,
            queue = restoredTracks,
            currentIndex = idx,
            isPlaying = false,
            shuffleEnabled = saved.shuffleEnabled,
            repeatMode = saved.repeatMode,
            isResolvingPreview = false,
            queueMode = saved.queueMode
        )
    }

    private fun TrackEntity.toSnapshot() = SavedTrackSnapshot(
        trackId = trackId,
        spotifyTrackId = spotifyTrackId,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        durationMs = durationMs,
        trackNumber = trackNumber,
        filePath = filePath,
        contentUri = contentUri,
        folderPath = folderPath,
        folderName = folderName,
        artworkUri = artworkUri,
        source = source,
        isFavorite = isFavorite,
        sourceUrl = sourceUrl
    )

    private fun SavedTrackSnapshot.toTrackEntity() = TrackEntity(
        trackId = trackId,
        spotifyTrackId = spotifyTrackId,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        durationMs = durationMs,
        trackNumber = trackNumber,
        filePath = filePath,
        contentUri = contentUri,
        folderPath = folderPath,
        folderName = folderName,
        artworkUri = artworkUri,
        source = source,
        isFavorite = isFavorite,
        sourceUrl = sourceUrl
    )

    @Serializable
    private data class SavedTrackSnapshot(
        val trackId: String,
        val spotifyTrackId: String? = null,
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String = artist,
        val durationMs: Long = 0L,
        val trackNumber: Int = 0,
        val filePath: String,
        val contentUri: String = filePath,
        val folderPath: String = "",
        val folderName: String = "Music",
        val artworkUri: String? = null,
        val source: TrackSource = TrackSource.LOCAL_STORAGE,
        val isFavorite: Boolean = false,
        val sourceUrl: String? = null
    )

    @Serializable
    private data class SavedPlaybackSnapshot(
        val queue: List<SavedTrackSnapshot> = emptyList(),
        val currentIndex: Int = 0,
        val positionMs: Long = 0L,
        val shuffleEnabled: Boolean = false,
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
        /** Pre-2.1 snapshots only: the preview song's details. */
        val previewRequest: PreviewTrackRequest? = null,
        val queueMode: QueueMode = QueueMode.PLAYLIST
    )

    companion object {
        private const val PREFS_NAME = "audiofy_playback_state"
        private const val KEY_PLAYBACK_SNAPSHOT = "playback_snapshot_v1"
        private const val MAX_PERSISTED_QUEUE = 100
    }
}
