package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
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
        if (radio.isNotEmpty()) {
            return radio.map { RadioCandidate(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs, official = it.official) }
        }
        return runCatching { youtube.relatedSongs(videoId, 25) }.getOrDefault(emptyList()).mapNotNull { it.toRadioCandidate() }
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
    private val preferences: AudiofyPreferences,
    private val shownStore: ShownSongs
) {
    private val _state = MutableStateFlow(RowFeed())
    val state: StateFlow<RowFeed> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var job: Job? = null

    /** [depth]: 0 = the row's own songs; 1 = found from them (never seeds again, so the list stays on topic). */
    private data class Seed(val videoId: String, val title: String, val artist: String, val depth: Int = 0)

    private var seeds = ArrayDeque<Seed>()
    private var rowSeeds: List<Seed> = emptyList()
    private val shownVideos = HashSet<String>()
    private val shownSongs = HashSet<String>()
    private val shownTitles = HashSet<String>()
    private var pages = 0
    private var searchRound = 0
    private var searchQueries: List<String> = emptyList()

    /** Opens a row. Reopening the same row keeps where you were. */
    fun open(row: RecRow) {
        val category = row.items.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
        openList(row.id, row.title, row.subtitle, category, row.items.map { it.candidate.toRadioCandidate() }, category?.searches.orEmpty())
    }

    /**
     * Opens any list of songs as an endless page (Explore's category chips use this for "View all").
     * [category] keeps later songs in one language; [searches] bring fresh songs now and then.
     */
    fun openList(
        id: String,
        title: String,
        subtitle: String,
        category: SongCategory?,
        songs: List<RadioCandidate>,
        searches: List<String>
    ) {
        if (_state.value.rowId == id && _state.value.tracks.isNotEmpty()) return
        job?.cancel()
        val tracks = songs.map { StreamTracks.fromVideo(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs) }
        shownVideos.clear()
        shownSongs.clear()
        shownTitles.clear()
        // Songs this list (or the Explore feed) showed before, even before a restart, don't come back
        shownVideos += shownStore.videoIds()
        shownSongs += shownStore.songKeys()
        shownTitles += shownStore.titleKeys()
        songs.forEach {
            shownVideos += it.videoId
            shownSongs += RecKeys.songKey(it.title, it.artist)
            shownTitles += SongVariants.songKeys(it.title, it.artist)
        }
        rowSeeds = songs.map { Seed(it.videoId, it.title, it.artist) }
        seeds = ArrayDeque(rowSeeds)
        searchQueries = searches
        pages = 0
        _state.value = RowFeed(id, title, subtitle, category, tracks)
        loadMore()
    }

    /**
     * A row in one language keeps to that language. A genre chip's list (no language) was opened on
     * purpose and isn't narrowed.
     */
    private fun allowedFor(category: SongCategory?): Set<TasteLanguage> =
        TasteLanguage.of(category)?.let { setOf(it) } ?: emptySet()

    private fun RecCandidate.toRadioCandidate() = RadioCandidate(videoId, title, artist, thumbnailUrl, durationMs)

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
        // Songs from a search are on topic (depth 0); songs related to a related song go no further
        var seedDepth = 0
        if (pages % SEARCH_EVERY == SEARCH_EVERY - 1) picked = searchPage(category, skip, notInterested)
        var attempts = 0
        while (picked.size < MIN_PAGE && attempts < SEED_ATTEMPTS) {
            attempts++
            val seed = seeds.removeFirstOrNull() ?: break
            seedDepth = seed.depth
            picked = ExploreFeedPicker.pick(
                RelatedSongs.of(innerTube, youtube, seed.videoId), shownVideos, shownSongs, skip, notInterested, PAGE_SONGS, category,
                shownTitles, allowedFor(category)
            )
        }
        if (picked.size < MIN_PAGE) {
            picked = searchPage(category, skip, notInterested)
            seedDepth = 0
        }
        pages++
        if (picked.isEmpty()) return

        picked.forEach { c ->
            shownVideos += c.videoId
            shownSongs += RecKeys.songKey(c.title, c.artist)
            shownTitles += SongVariants.songKeys(c.title, c.artist)
            // Later pages chain outward from these songs
            if (seedDepth < 1) seeds.addLast(Seed(c.videoId, c.title, c.artist, seedDepth + 1))
        }
        val tracks = picked.map { StreamTracks.fromVideo(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationMs) }
        _state.update { it.copy(tracks = it.tracks + tracks) }
        shownStore.add(picked)
        shownStore.save()
    }

    private suspend fun searchPage(category: SongCategory?, skip: OwnedSongs, notInterested: Set<String>): List<RadioCandidate> {
        val queries = searchQueries
        if (queries.isEmpty()) return emptyList()
        val query = queries[(searchRound + pages).mod(queries.size)]
        val results = runCatching { youtube.searchMusicCatalog(query).tracks }.getOrDefault(emptyList())
        val candidates = results.mapNotNull { item ->
            val id = YouTubeAudioResolver.extractVideoId(item.sourceUrl) ?: return@mapNotNull null
            RadioCandidate(id, item.title, item.subtitle, item.coverUrl, item.durationMs)
        }
        return ExploreFeedPicker.pick(candidates, shownVideos, shownSongs, skip, notInterested, PAGE_SONGS, category, shownTitles, allowedFor(category))
    }

    private companion object {
        const val PAGE_SONGS = 20
        const val MIN_PAGE = 4
        const val SEED_ATTEMPTS = 4
        const val SEARCH_EVERY = 3
        const val PLAYED_WINDOW_MS = 365L * 24 * 60 * 60 * 1000
    }
}
