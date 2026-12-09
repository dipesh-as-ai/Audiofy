package com.audiofy.app.playback

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.recs.LanguageRule
import com.audiofy.app.data.recs.NotInterested
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.recs.SongCategories
import com.audiofy.app.data.recs.SongCategory
import com.audiofy.app.data.recs.TasteLanguage
import com.audiofy.app.data.recs.SongQuality
import com.audiofy.app.data.recs.RelatedSongs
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
    val durationMs: Long = 0L,
    /** Official audio / video or a catalog song (vs a user upload). */
    val official: Boolean = false,
    val verified: Boolean = false,
    /** -1 when unknown. */
    val viewCount: Long = -1L,
    val isShort: Boolean = false,
    /** Epoch ms, 0 when unknown. */
    val uploadedAt: Long = 0L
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

    /**
     * Songs like the one you started the radio with *and* the latest one (so it doesn't drift away),
     * in your languages plus that song's language, skipping what you heard in the last few days.
     */
    private suspend fun fetchMore(queue: List<TrackEntity>): List<TrackEntity> {
        if (queue.isEmpty()) return emptyList()
        val library = repository.allTracks.first()
        val notInterested = preferences.notInterestedKeys
        val started = queue.first()
        val startedCategory = SongCategories.classify(started.title, started.artist).category.takeIf { it != SongCategory.OTHER }
        val allowed = LanguageRule.allowed(preferences.taste.value.tasteLanguages, TasteLanguage.of(startedCategory))
        val recent = runCatching { repository.recentListens(System.currentTimeMillis() - RECENT_MS) }.getOrDefault(emptyList())
        val recentlyHeard = recent.flatMapTo(HashSet()) { SongVariants.songKeys(it.title, it.artist) }
        // Slowed / sped-up re-uploads only keep coming if that's what you chose to play
        val allowReuploads = SongVariants.isReupload(started.title, started.artist)

        // Where you started and where you are now, mixed; an older song only if those give nothing
        val seeds = (listOf(started, queue.last()) + queue.asReversed().drop(1).take(1)).distinctBy { it.trackId }
        val pool = ArrayList<List<RadioCandidate>>()
        for ((i, seed) in seeds.withIndex()) {
            val videoId = videoIdFor(seed) ?: continue
            pool += RelatedSongs.of(innerTube, youtube, videoId)
            if (i == 0 && seeds.size > 1) continue
            val picked = RadioPicker.pick(
                interleave(pool), queue, library, notInterested, BATCH, allowReuploads,
                allowed = allowed, context = startedCategory, recentlyHeard = recentlyHeard
            )
            if (picked.isNotEmpty()) return picked
        }
        return emptyList()
    }

    private fun interleave(lists: List<List<RadioCandidate>>): List<RadioCandidate> {
        val out = ArrayList<RadioCandidate>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) lists.forEach { l -> l.getOrNull(i)?.let(out::add) }
        return out
    }

    private suspend fun videoIdFor(track: TrackEntity): String? =
        StreamTracks.videoIdOf(track.trackId, track.sourceUrl)
            ?: runCatching { youtube.findVideoId(track.artist, track.title, track.durationMs) }.getOrNull()

    companion object {
        /** Fetch more when this many songs (or fewer) are left after the current one. */
        const val LOOKAHEAD = 3
        const val BATCH = 20
        /** Songs heard this recently don't come back in the radio (unless there's little else). */
        private const val RECENT_MS = 3L * 24 * 60 * 60 * 1000
    }
}

/** Chooses which suggested songs join the radio queue (pure, unit-tested). */
object RadioPicker {
    private const val PER_ARTIST = 2

    /** Fewer fresh songs than this, and songs heard lately may come back. */
    const val MIN_FRESH = 5

    fun pick(
        candidates: List<RadioCandidate>,
        queue: List<TrackEntity>,
        library: List<TrackEntity>,
        notInterested: Set<String>,
        max: Int,
        allowReuploads: Boolean = false,
        /** Languages allowed ([LanguageRule]); empty = any. */
        allowed: Set<TasteLanguage> = emptySet(),
        /** Category of the song the radio started from: songs that can't be told take it. */
        context: SongCategory? = null,
        /** Title keys of songs heard lately. */
        recentlyHeard: Set<String> = emptySet()
    ): List<TrackEntity> {
        val fresh = pickOnce(candidates, queue, library, notInterested, max, allowReuploads, allowed, context, recentlyHeard)
        if (fresh.size >= MIN_FRESH || recentlyHeard.isEmpty()) return fresh
        return pickOnce(candidates, queue, library, notInterested, max, allowReuploads, allowed, context, emptySet())
    }

    private fun pickOnce(
        candidates: List<RadioCandidate>,
        queue: List<TrackEntity>,
        library: List<TrackEntity>,
        notInterested: Set<String>,
        max: Int,
        allowReuploads: Boolean,
        allowed: Set<TasteLanguage>,
        context: SongCategory?,
        recentlyHeard: Set<String>
    ): List<TrackEntity> {
        val queuedVideos = queue.mapNotNullTo(HashSet()) { StreamTracks.videoIdOf(it.trackId, it.sourceUrl) }
        val queuedSongs = queue.mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) }
        val avoided = NotInterested.avoidedArtists(notInterested)
        // The same song by another uploader is the same song
        val queuedTitles = queue.flatMapTo(HashSet()) { SongVariants.songKeys(it.title, it.artist) }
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
            if (c.videoId in queuedVideos || songKey in queuedSongs) continue
            if (NotInterested.blocks(c.title, c.artist, notInterested, avoided)) continue
            val titles = SongVariants.songKeys(c.title, c.artist)
            if (titles.any { it in queuedTitles || it in recentlyHeard }) continue
            // No karaoke, loops, compilations…; slowed / sped-up only if that's what you chose to play
            if (SongQuality.isJunk(c, allowVersions = allowReuploads)) continue
            // Only your languages (and the language of the song you chose)
            if (!LanguageRule.keep(c.title, c.artist, context, allowed)) continue
            val artist = RecKeys.primaryArtistKey(c.artist)
            val n = perArtist[artist] ?: 0
            if (n >= PER_ARTIST) continue
            perArtist[artist] = n + 1
            queuedVideos += c.videoId
            queuedSongs += songKey
            queuedTitles += titles
            out += localByVideo[c.videoId] ?: localBySong[songKey]
                ?: StreamTracks.fromVideo(c.videoId, c.title, c.artist, c.thumbnailUrl, c.durationMs)
        }
        return out
    }
}
