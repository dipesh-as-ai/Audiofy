package com.audiofy.app.data.recs

import android.content.Context
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import com.audiofy.app.playback.ListenRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class RecommendationsState(
    val rows: List<RecRow> = emptyList(),
    /** Not enough listening yet: Explore shows charts plus a "play a few songs" hint. */
    val isColdStart: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasLoaded: Boolean = false,
    /** Favourite artists (display names, best first); feeds Search → Popular Artists. */
    val topArtists: List<String> = emptyList()
)

/**
 * Keeps Explore's personalised rows up to date.
 *
 * Every new listen (or library change) re-ranks the cached candidate pool immediately, offline.
 * New seeds/artists then fetch fresh candidates (song radio + artist top songs), throttled and
 * within a small request budget. The pool is cached on disk so Explore opens instantly.
 */
@Singleton
class RecommendationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudiofyRepository,
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val preferences: AudiofyPreferences,
    private val json: Json
) {
    private val _state = MutableStateFlow(RecommendationsState())
    val state: StateFlow<RecommendationsState> = _state.asStateFlow()

    @Serializable
    private data class Cache(
        val candidates: List<RecCandidate> = emptyList(),
        val fetchedAt: Map<String, Long> = emptyMap()
    )

    private val mutex = Mutex()
    private var cache = Cache()
    private var cacheLoaded = false
    private var lastNetworkAt = 0L
    /** App-lifetime scope: recommendations keep learning while music plays in the background. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var pendingFetch: Job? = null
    private val cacheFile: File get() = File(context.filesDir, "recs_cache.json")

    /** Starts listening for plays and library changes. Safe to call more than once. */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(repository.listenCount, repository.allTracks) { listens, tracks -> listens to tracks.size }
                .debounce(1_500)
                .collect { update(fetch = true, force = false) }
        }
    }

    /** Pull-to-refresh / refresh button: refetch every source now. */
    fun refresh() {
        scope.launch { update(fetch = true, force = true) }
    }

    /** "Not interested": hide this song from now on and re-rank. */
    fun notInterested(title: String, artist: String) {
        preferences.addNotInterested(RecKeys.songKey(title, artist))
        scope.launch { update(fetch = false, force = false) }
    }

    private suspend fun update(fetch: Boolean, force: Boolean) = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!cacheLoaded) {
                cache = runCatching { json.decodeFromString(Cache.serializer(), cacheFile.readText()) }.getOrDefault(Cache())
                cacheLoaded = true
            }
            var profile = buildProfile()
            publish(profile)
            if (!fetch || profile.isColdStart) return@withContext

            val now = System.currentTimeMillis()
            val waitMs = THROTTLE_MS - (now - lastNetworkAt)
            if (!force && waitMs > 0) {
                scheduleFetch(waitMs) // come back once the throttle window has passed
                return@withContext
            }

            val stale: (String) -> Boolean = { key -> force || now - (cache.fetchedAt[key] ?: 0L) > CACHE_TTL_MS }
            val seedsToFetch = profile.seeds.filter { stale(it.songKey) }
            val artistsToFetch = profile.topArtists.take(MAX_ARTISTS).filter { stale(RecCandidate.artistSourceKey(it)) }
            if (seedsToFetch.isEmpty() && artistsToFetch.isEmpty()) return@withContext

            lastNetworkAt = now
            _state.update { it.copy(isRefreshing = true) }
            val fetched = HashMap<String, List<RecCandidate>>()
            var budget = REQUEST_BUDGET
            for (seed in seedsToFetch) {
                if (budget <= 0) break
                val videoId = seed.videoId ?: run {
                    budget--
                    runCatching { youtube.findVideoId(seed.artist, seed.title, seed.durationMs) }.getOrNull()
                } ?: continue
                if (budget <= 0) break
                budget--
                fetched[seed.songKey] = radioFor(videoId, seed.songKey)
            }
            for (artist in artistsToFetch) {
                if (budget <= 0) break
                budget--
                val key = RecCandidate.artistSourceKey(artist)
                fetched[key] = topSongsFor(artist, key)
            }

            // Keep only sources that still matter to the current taste; replace refreshed ones
            val activeKeys = profile.seeds.map { it.songKey }.toSet() +
                profile.topArtists.take(MAX_ARTISTS).map { RecCandidate.artistSourceKey(it) }
            val kept = cache.candidates.filter { it.sourceKey in activeKeys && it.sourceKey !in fetched.keys }
            cache = Cache(
                candidates = (kept + fetched.values.flatten()).take(MAX_POOL),
                fetchedAt = cache.fetchedAt.filterKeys { it in activeKeys } + fetched.keys.associateWith { now }
            )
            runCatching { cacheFile.writeText(json.encodeToString(Cache.serializer(), cache)) }

            profile = buildProfile()
            publish(profile)
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    private fun scheduleFetch(delayMs: Long) {
        if (pendingFetch?.isActive == true) return
        pendingFetch = scope.launch {
            delay(delayMs + 500)
            update(fetch = true, force = false)
        }
    }

    private suspend fun buildProfile(): TasteProfile {
        val now = System.currentTimeMillis()
        val events = repository.recentListens(now - PROFILE_WINDOW_MS)
        val library = repository.allTracks.first()
        val inPlaylists = runCatching { repository.userPlaylistTrackIds() }.getOrDefault(emptyList())
        return TasteProfile.build(events, library, inPlaylists, now)
    }

    private suspend fun publish(profile: TasteProfile) {
        val library = repository.allTracks.first()
        val ownedKeys = library.mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) }
        val ownedVideoIds = library.mapNotNullTo(HashSet()) { ListenRules.videoIdFor(it.trackId, it.sourceUrl) }
        val scored = RecommendationRanker.score(
            candidates = cache.candidates,
            profile = profile,
            excludeSongKeys = ownedKeys + preferences.notInterestedKeys,
            excludeVideoIds = ownedVideoIds
        )
        val rows = if (profile.isColdStart) emptyList() else RecommendationRanker.buildRows(scored, profile)
        _state.update { it.copy(rows = rows, isColdStart = profile.isColdStart, hasLoaded = true, topArtists = profile.topArtists) }
    }

    private suspend fun radioFor(videoId: String, seedKey: String): List<RecCandidate> {
        val radio = innerTube.songRadio(videoId)
        if (radio.isNotEmpty()) {
            return radio.take(PER_SOURCE).mapIndexed { i, t ->
                RecCandidate(t.videoId, t.title, t.artist, t.thumbnailUrl, t.durationMs, RecCandidate.RADIO, seedKey, i)
            }
        }
        // Fallback: YouTube's related videos (channel name as artist, title cleaned on display)
        return youtube.relatedSongs(videoId, PER_SOURCE).mapIndexedNotNull { i, item ->
            val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapIndexedNotNull null
            RecCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs, RecCandidate.RADIO, seedKey, i)
        }
    }

    private suspend fun topSongsFor(artist: String, sourceKey: String): List<RecCandidate> {
        val artistKey = RecKeys.primaryArtistKey(artist)
        val tracks = runCatching { youtube.searchMusicCatalog(artist).tracks }.getOrDefault(emptyList())
        return tracks
            .filter { artistKey in RecKeys.artistKeys(it.subtitle) } // the artist's own songs only
            .take(PER_SOURCE)
            .mapIndexedNotNull { i, item ->
                val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapIndexedNotNull null
                RecCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs, RecCandidate.ARTIST, sourceKey, i)
            }
    }

    private companion object {
        const val THROTTLE_MS = 90_000L
        const val CACHE_TTL_MS = 12L * 60 * 60 * 1000
        const val PROFILE_WINDOW_MS = 120L * 24 * 60 * 60 * 1000
        /** Max network requests per refresh (song radios + artist searches + id lookups). */
        const val REQUEST_BUDGET = 8
        const val MAX_ARTISTS = 3
        const val PER_SOURCE = 25
        const val MAX_POOL = 400
    }
}
