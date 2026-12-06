package com.audiofy.app.playback

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** One song YouTube suggested as similar. */
data class RadioCandidate(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val durationMs: Long = 0L
)

/**
 * Keeps "similar songs" coming after a song that was played on its own (queue mode RADIO).
 *
 * When playback gets within [LOOKAHEAD] songs of the end, it asks YouTube Music for the song radio
 * of the last song in the queue (so the mix drifts naturally) and appends a fresh batch. Songs
 * already in the queue or marked "Not interested" are skipped; songs you've downloaded play from
 * the file instead of streaming.
 */
@Singleton
class RadioQueue @Inject constructor(
    private val playback: PlaybackController,
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val repository: AudiofyRepository,
    private val preferences: AudiofyPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            playback.uiState
                .map { Need(it.queueMode, it.queueSession, it.currentIndex, it.queue.size) }
                .distinctUntilChanged()
                .collect { need ->
                    if (need.mode != QueueMode.RADIO || need.size - need.index > LOOKAHEAD) return@collect
                    val more = runCatching { fetchMore(playback.uiState.value.queue) }.getOrDefault(emptyList())
                    if (more.isNotEmpty()) {
                        withContext(Dispatchers.Main) { playback.appendToRadio(need.session, more) }
                    }
                }
        }
    }

    private data class Need(val mode: QueueMode, val session: Long, val index: Int, val size: Int)

    /** Tries the last few songs as seeds until one gives new songs. */
    private suspend fun fetchMore(queue: List<TrackEntity>): List<TrackEntity> {
        if (queue.isEmpty()) return emptyList()
        val library = repository.allTracks.first()
        val notInterested = preferences.notInterestedKeys
        for (seed in queue.asReversed().take(SEED_ATTEMPTS)) {
            val videoId = videoIdFor(seed) ?: continue
            val candidates = candidatesFor(videoId)
            val picked = RadioPicker.pick(candidates, queue, library, notInterested, BATCH)
            if (picked.isNotEmpty()) return picked
        }
        return emptyList()
    }

    private suspend fun videoIdFor(track: TrackEntity): String? =
        StreamTracks.videoIdOf(track.trackId, track.sourceUrl)
            ?: runCatching { youtube.findVideoId(track.artist, track.title, track.durationMs) }.getOrNull()

    private suspend fun candidatesFor(videoId: String): List<RadioCandidate> {
        val radio = runCatching { innerTube.songRadio(videoId) }.getOrDefault(emptyList())
        if (radio.isNotEmpty()) {
            return radio.map { RadioCandidate(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs) }
        }
        return runCatching { youtube.relatedSongs(videoId, 25) }.getOrDefault(emptyList()).mapNotNull { item ->
            val id = YouTubeAudioResolver.extractVideoId(item.sourceUrl) ?: return@mapNotNull null
            RadioCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs)
        }
    }

    companion object {
        /** Fetch more when this many songs (or fewer) are left after the current one. */
        const val LOOKAHEAD = 3
        const val BATCH = 20
        private const val SEED_ATTEMPTS = 3
    }
}

/** Chooses which suggested songs join the radio queue (pure, unit-tested). */
object RadioPicker {
    private const val PER_ARTIST = 2

    fun pick(
        candidates: List<RadioCandidate>,
        queue: List<TrackEntity>,
        library: List<TrackEntity>,
        notInterested: Set<String>,
        max: Int
    ): List<TrackEntity> {
        val queuedVideos = queue.mapNotNullTo(HashSet()) { StreamTracks.videoIdOf(it.trackId, it.sourceUrl) }
        val queuedSongs = queue.mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) }
        val localByVideo = HashMap<String, TrackEntity>()
        val localBySong = HashMap<String, TrackEntity>()
        for (t in library) {
            StreamTracks.videoIdOf(t.trackId, t.sourceUrl)?.let { localByVideo.putIfAbsent(it, t) }
            localBySong.putIfAbsent(RecKeys.songKey(t.title, t.artist), t)
        }
        val perArtist = HashMap<String, Int>()
        val out = ArrayList<TrackEntity>(max)
        for (c in candidates) {
            if (out.size >= max) break
            val songKey = RecKeys.songKey(c.title, c.artist)
            if (c.videoId in queuedVideos || songKey in queuedSongs || songKey in notInterested) continue
            val artist = RecKeys.primaryArtistKey(c.artist)
            val n = perArtist[artist] ?: 0
            if (n >= PER_ARTIST) continue
            perArtist[artist] = n + 1
            queuedVideos += c.videoId
            queuedSongs += songKey
            out += localByVideo[c.videoId] ?: localBySong[songKey]
                ?: StreamTracks.fromVideo(c.videoId, c.title, c.artist, c.thumbnailUrl, c.durationMs)
        }
        return out
    }
}
