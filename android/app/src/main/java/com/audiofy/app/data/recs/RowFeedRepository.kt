package com.audiofy.app.data.recs

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import com.audiofy.app.playback.RadioCandidate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Songs YouTube Music relates to a video: its song radio, else the related videos. */
object RelatedSongs {
    suspend fun of(innerTube: YouTubeMusicInnerTube, youtube: YouTubeAudioResolver, videoId: String): List<RadioCandidate> {
        val radio = runCatching { innerTube.songRadio(videoId) }.getOrDefault(emptyList())
        if (radio.isNotEmpty()) return radio.map { RadioCandidate(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs) }
        return runCatching { youtube.relatedSongs(videoId, 25) }.getOrDefault(emptyList()).mapNotNull { item ->
            val id = YouTubeAudioResolver.extractVideoId(item.sourceUrl) ?: return@mapNotNull null
            RadioCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs)
        }
    }
}

/** Explore → "View all" on a row: that row's songs, then endless more of the same kind. */
data class RowFeed(
    val rowId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val category: SongCategory? = null,
    val tracks: List<TrackEntity> = emptyList(),
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false
)

/**
 * Backs Explore's "View all" pages. It starts with the row's own songs, then keeps adding songs
 * related to them (and, now and then, fresh songs from a search for the row's category), always
 * inside the row's category. Songs are never repeated in a session, and songs you have, have
 * played or turned down are left out.
 */
@Singleton
class RowFeedRepository @Inject constructor(
    private val repository: AudiofyRepository,
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val preferences: AudiofyPreferences
) {
    private val _state = MutableStateFlow(RowFeed())
    val state: StateFlow<RowFeed> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var job: Job? = null

    private data class Seed(val videoId: String, val title: String, val artist: String)

    private var seeds = ArrayDeque<Seed>()
    private var rowSeeds: List<Seed> = emptyList()
    private val shownVideos = HashSet<String>()
    private val shownSongs = HashSet<String>()
    private var pages = 0
    private var searchRound = 0

    /** Opens a row. Reopening the same row keeps where you were. */
    fun open(row: RecRow) {
        if (_state.value.rowId == row.id && _state.value.tracks.isNotEmpty()) return
        job?.cancel()
        val category = row.items.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
        val tracks = row.items.map { StreamTracks.fromRecCandidate(it.candidate) }
        shownVideos.clear()
        shownSongs.clear()
        row.items.forEach {
            shownVideos += it.candidate.videoId
            shownSongs += it.songKey
        }
        rowSeeds = row.items.map { Seed(it.candidate.videoId, it.candidate.title, it.candidate.artist) }
        seeds = ArrayDeque(rowSeeds)
        pages = 0
        _state.value = RowFeed(row.id, row.title, row.subtitle, category, tracks)
        loadMore()
    }

    fun loadMore() {
        if (_state.value.isLoadingMore || _state.value.rowId.isEmpty()) return
        _state.update { it.copy(isLoadingMore = true) }
        job = scope.launch {
            mutex.withLock { runCatching { page() } }
            _state.update { it.copy(isLoadingMore = false) }
        }
    }

    /** Pull to refresh: a new list of songs like this row (nothing shown before comes back). */
    fun refresh() {
        if (_state.value.isRefreshing || _state.value.rowId.isEmpty()) return
        _state.update { it.copy(isRefreshing = true) }
        job = scope.launch {
            mutex.withLock {
                _state.update { it.copy(tracks = emptyList()) }
                seeds = ArrayDeque(rowSeeds.shuffled())
                pages = 0
                searchRound++
                runCatching { page() }
                runCatching { page() }
            }
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun page() {
        val category = _state.value.category
        val library = repository.allTracks.first()
        val listens = runCatching { repository.recentListens(System.currentTimeMillis() - PLAYED_WINDOW_MS) }.getOrDefault(emptyList())
        val skip = OwnedSongs.of(library, listens)
        val notInterested = preferences.notInterestedKeys

        // Every third page (or when related songs run dry): fresh songs from a category search
        var picked: List<RadioCandidate> = emptyList()
        if (pages % SEARCH_EVERY == SEARCH_EVERY - 1 && category != null) picked = searchPage(category, skip, notInterested)
        var attempts = 0
        while (picked.size < MIN_PAGE && attempts < SEED_ATTEMPTS) {
            attempts++
            val seed = seeds.removeFirstOrNull() ?: break
            picked = ExploreFeedPicker.pick(
                RelatedSongs.of(innerTube, youtube, seed.videoId), shownVideos, shownSongs, skip, notInterested, PAGE_SONGS, category
            )
        }
        if (picked.size < MIN_PAGE && category != null) picked = searchPage(category, skip, notInterested)
        pages++
        if (picked.isEmpty()) return

        picked.forEach { c ->
            shownVideos += c.videoId
            shownSongs += RecKeys.songKey(c.title, c.artist)
            // Later pages chain outward from these songs
            seeds.addLast(Seed(c.videoId, c.title, c.artist))
        }
        val tracks = picked.map { StreamTracks.fromVideo(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs) }
        _state.update { it.copy(tracks = it.tracks + tracks) }
    }

    private suspend fun searchPage(category: SongCategory, skip: OwnedSongs, notInterested: Set<String>): List<RadioCandidate> {
        val queries = category.searches
        if (queries.isEmpty()) return emptyList()
        val query = queries[(searchRound + pages).mod(queries.size)]
        val results = runCatching { youtube.searchMusicCatalog(query).tracks }.getOrDefault(emptyList())
        val candidates = results.mapNotNull { item ->
            val id = YouTubeAudioResolver.extractVideoId(item.sourceUrl) ?: return@mapNotNull null
            RadioCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs)
        }
        return ExploreFeedPicker.pick(candidates, shownVideos, shownSongs, skip, notInterested, PAGE_SONGS, category)
    }

    private companion object {
        const val PAGE_SONGS = 20
        const val MIN_PAGE = 4
        const val SEED_ATTEMPTS = 4
        const val SEARCH_EVERY = 3
        const val PLAYED_WINDOW_MS = 365L * 24 * 60 * 60 * 1000
    }
}
