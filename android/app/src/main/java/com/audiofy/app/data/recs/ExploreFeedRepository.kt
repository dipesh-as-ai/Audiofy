package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import com.audiofy.app.playback.RadioCandidate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** One entry of Explore's endless feed (below the personalised rows). */
sealed interface FeedItem {
    val key: String

    data class Header(override val key: String, val title: String, val subtitle: String) : FeedItem

    /** A song to stream; tapping plays it with similar songs after. */
    data class Song(override val key: String, val track: TrackEntity) : FeedItem

    /** A row of online playlists / albums to open, stream or import. */
    data class Collections(override val key: String, val title: String, val subtitle: String, val items: List<OnlineSearchItem>) : FeedItem
}

data class ExploreFeed(
    val items: List<FeedItem> = emptyList(),
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false
)

/**
 * Explore's never-ending part. Each page takes the next "seed" song and adds the songs YouTube
 * Music considers related to it; every other page also adds a row of playlists or albums. Seeds
 * come from your recommendations and recent listening first, then from songs the feed already
 * showed, so it keeps drifting outward and never runs dry. Songs are never repeated, and ones you
 * own or marked "Not interested" are skipped.
 */
@Singleton
class ExploreFeedRepository @Inject constructor(
    private val recommendations: RecommendationRepository,
    private val repository: AudiofyRepository,
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val preferences: AudiofyPreferences,
    private val shownStore: ShownSongs
) {
    private val _state = MutableStateFlow(ExploreFeed())
    /** Songs shown before the app was last closed are left out too (once loaded). */
    private var shownLoaded = false
    val state: StateFlow<ExploreFeed> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    /**
     * [fromTaste]: from your own listening (header "Because you like"), else chained from the feed.
     * [sure]: the category is certain; otherwise the related songs decide it.
     * [depth]: 0 = from your own taste; 1 = a song the feed found from one; deeper songs never seed again
     * (so the feed stays close to what you like instead of drifting away song by song).
     */
    private data class Seed(
        val videoId: String?, val title: String, val artist: String, val durationMs: Long, val fromTaste: Boolean,
        val category: SongCategory, val sure: Boolean, val depth: Int = 0
    )

    private fun seedOf(videoId: String?, title: String, artist: String, durationMs: Long, fromTaste: Boolean): Seed {
        val g = SongCategories.classify(title, artist)
        return Seed(videoId, title, artist, durationMs, fromTaste, g.category, g.strong)
    }

    /**
     * A song you played as a seed. A slowed / sped-up re-upload seeds from the original song instead
     * (its radio would be all re-uploads, and the header would read "Because you like X (Slowed)").
     */
    private fun tasteSeed(videoId: String?, title: String, artist: String, durationMs: Long): Seed {
        if (!SongVariants.isReupload(title, artist)) return seedOf(videoId, title, artist, durationMs, fromTaste = true)
        val (realArtist, song) = SongVariants.originalOf(title, artist)
        return seedOf(null, song, realArtist, 0L, fromTaste = true)
    }

    private val seeds = ArrayDeque<Seed>()
    private val usedSeedKeys = HashSet<String>()
    private val shownVideos = HashSet<String>()
    private val shownSongs = HashSet<String>()
    private val shownTitles = HashSet<String>()
    private val shownCollections = HashSet<String>()
    private var playlistQueries = ArrayDeque<Pair<String, String>>()
    private var pages = 0
    private var shuffleSeeds = false

    /** Loads the next page when the list nears its end. Ignored while a page is loading. */
    fun loadMore() {
        if (_state.value.isLoadingMore || _state.value.isRefreshing) return
        _state.update { it.copy(isLoadingMore = true) }
        scope.launch {
            mutex.withLock { runCatching { page() } }
            _state.update { it.copy(isLoadingMore = false) }
        }
    }

    /** Pull to refresh: new recommendations, new seeds in a new order, a fresh feed. */
    fun refresh() {
        if (_state.value.isRefreshing) return
        _state.update { it.copy(isRefreshing = true) }
        scope.launch {
            mutex.withLock {
                recommendations.refresh()
                // Let the recommendations refetch first so the new seeds are fresh
                delay(400)
                withTimeoutOrNull(12_000) { recommendations.state.first { !it.isRefreshing } }
                reset()
                shuffleSeeds = true
                runCatching { page() }
                runCatching { page() }
            }
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    /** "Not interested" on a feed song: drop it now (the picker skips it from then on). */
    fun hide(title: String, artist: String) {
        val key = RecKeys.songKey(title, artist)
        _state.update { st ->
            st.copy(items = st.items.filterNot { it is FeedItem.Song && RecKeys.songKey(it.track.title, it.track.artist) == key })
        }
    }

    private fun reset() {
        seeds.clear()
        usedSeedKeys.clear()
        // Songs shown before the refresh stay hidden for the rest of the session (no repeats)
        if (shownSongs.size > MAX_REMEMBERED) {
            shownVideos.clear()
            shownSongs.clear()
            shownTitles.clear()
        }
        shownCollections.clear()
        playlistQueries.clear()
        pages = 0
        _state.update { it.copy(items = emptyList()) }
    }

    private suspend fun page() {
        if (!shownLoaded) {
            shownLoaded = true
            shownVideos += shownStore.videoIds()
            shownSongs += shownStore.songKeys()
            shownTitles += shownStore.titleKeys()
        }
        val library = repository.allTracks.first()
        if (seeds.isEmpty()) refillSeeds(library)
        val notInterested = preferences.notInterestedKeys
        val listens = runCatching { repository.recentListens(System.currentTimeMillis() - PLAYED_WINDOW_MS) }.getOrDefault(emptyList())
        // Leave out what you have, what you played, and what the rows above already show
        val owned = OwnedSongs.of(library, listens)
        val inRows = recommendations.state.value.rows.flatMapTo(HashSet()) { r -> r.items.map { it.songKey } }
        val inRowTitles = recommendations.state.value.rows.flatMapTo(HashSet()) { r -> r.items.flatMap { SongVariants.songKeys(it.candidate.title, it.candidate.artist) } }
        // Only your languages (or, with none picked, the ones you listen to)
        val allowed = LanguageRule.allowed(preferences.taste.value.tasteLanguages, listened = recommendations.state.value.mainCategories)

        // Songs: try a few seeds until one gives enough new songs
        var attempts = 0
        while (attempts < SEED_ATTEMPTS) {
            attempts++
            val seed = seeds.removeFirstOrNull()
                ?: run { refillSeeds(library); seeds.removeFirstOrNull() }
                ?: break
            val videoId = seed.videoId
                ?: runCatching { youtube.findVideoId(seed.artist, seed.title, seed.durationMs) }.getOrNull()
                ?: continue
            val candidates = related(videoId)
            // One category per section: an unclear seed takes the category most related songs share
            val category = if (seed.sure) seed.category else ExploreFeedPicker.majorityCategory(candidates) ?: seed.category
            // A section in a language you didn't pick would be empty: skip that seed
            if (allowed.isNotEmpty() && TasteLanguage.of(category).let { it != null && it !in allowed }) continue
            val picked = ExploreFeedPicker.pick(
                candidates, shownVideos, shownSongs + inRows, owned, notInterested, PAGE_SONGS, category, shownTitles + inRowTitles,
                allowed = allowed
            )
            if (picked.size < MIN_PAGE_SONGS) continue
            picked.forEach { c ->
                shownVideos += c.videoId
                shownSongs += RecKeys.songKey(c.title, c.artist)
                shownTitles += SongVariants.songKeys(c.title, c.artist)
                // Later pages go one step further from your taste, never more
                if (seed.depth < MAX_SEED_DEPTH) {
                    seeds.addLast(Seed(c.videoId, c.title, c.artist, c.durationMs, fromTaste = false, category = category, sure = true, depth = seed.depth + 1))
                }
            }
            val items = buildList<FeedItem> {
                add(
                    FeedItem.Header(
                        key = "feed_h_${pages}_$videoId",
                        title = if (seed.fromTaste) "Because you like ${seed.title}" else "More ${category.label} like ${seed.title}",
                        subtitle = "${category.label}  •  ${seed.artist}"
                    )
                )
                picked.forEach { c ->
                    add(FeedItem.Song("feed_s_${c.videoId}", StreamTracks.fromVideo(c.videoId, c.title, c.artist, c.thumbnailUrl, c.durationMs)))
                }
            }
            _state.update { it.copy(items = it.items + items) }
            shownStore.add(picked)
            shownStore.save()
            break
        }

        // Every other page: playlists and albums
        if (pages % 2 == 0) runCatching { collectionsRow() }
        pages++
    }

    private suspend fun collectionsRow() {
        if (playlistQueries.isEmpty()) playlistQueries = ArrayDeque(playlistIdeas())
        repeat(3) {
            val (query, title) = playlistQueries.removeFirstOrNull() ?: return
            val results = runCatching { youtube.searchMusicCatalog(query) }.getOrNull() ?: return@repeat
            val items = (results.playlists + results.albums)
                .filter { it.sourceUrl.isNotBlank() && shownCollections.add(it.sourceUrl) }
                .take(12)
            if (items.size >= 3) {
                _state.update {
                    it.copy(items = it.items + FeedItem.Collections("feed_c_${pages}_${query.hashCode()}", title, "Stream them or import them", items))
                }
                return
            }
        }
    }

    /** Search ideas for playlist rows: your favourite artists first, then moods and genres. */
    private fun playlistIdeas(): List<Pair<String, String>> {
        val artists = recommendations.state.value.topArtists.take(6)
        val fromArtists = artists.flatMap { a -> listOf("$a playlist" to "Playlists like $a", "$a mix" to "$a mixes") }
        val general = listOf(
            "trending songs playlist" to "Trending playlists",
            "new music this week" to "New music",
            "chill vibes playlist" to "Chill playlists",
            "party hits playlist" to "Party playlists",
            "workout playlist" to "Workout playlists",
            "lofi beats playlist" to "Lo-fi playlists",
            "romantic songs playlist" to "Love songs",
            "top hits albums" to "Albums you might like"
        )
        val ideas = (fromArtists + general).toMutableList()
        if (shuffleSeeds) ideas.shuffle()
        return ideas
    }

    private suspend fun refillSeeds(library: List<TrackEntity>) {
        val fresh = mutableListOf<Seed>()
        // 1. What you listened to lately (finished songs first)
        val now = System.currentTimeMillis()
        runCatching { repository.recentListens(now - RECENT_WINDOW_MS) }.getOrDefault(emptyList())
            .filter { !it.skipped }
            .sortedByDescending { if (it.completed) 1 else 0 }
            .take(20)
            .forEach { fresh += tasteSeed(it.videoId, it.title, it.artist, it.durationMs) }
        // 2. Your recommendations (already close to your taste, category known)
        recommendations.state.value.rows.forEach { row ->
            row.items.take(5).forEach { r ->
                val c = r.candidate
                fresh += Seed(c.videoId, c.title, c.artist, c.durationMs, fromTaste = false, category = r.category, sure = true, depth = 1)
            }
        }
        // 3. Songs you have
        library.shuffled().take(10).forEach { t ->
            fresh += tasteSeed(StreamTracks.videoIdOf(t.trackId, t.sourceUrl), t.title, t.artist, t.durationMs)
        }
        // 4. New listener with nothing to go on: start from today's hits
        if (fresh.none { usedSeedKeys.contains(RecKeys.songKey(it.title, it.artist)).not() }) {
            val hits = runCatching { youtube.searchMusicCatalog(COLD_START_QUERIES.random()) }.getOrNull()
            hits?.tracks?.take(10)?.forEach { item ->
                val id = YouTubeAudioResolver.extractVideoId(item.sourceUrl)
                fresh += seedOf(id, item.title, item.subtitle, item.durationMs, fromTaste = false)
            }
        }
        val unique = fresh.filter { usedSeedKeys.add(RecKeys.songKey(it.title, it.artist)) }
        // Take turns between your categories (biggest first) so no kind of music takes over
        val order = recommendations.state.value.categories
        val groups = unique.groupBy { it.category }
            .entries.sortedBy { e -> order.indexOf(e.key).let { if (it < 0) Int.MAX_VALUE else it } }
            .map { e -> ArrayDeque(if (shuffleSeeds) e.value.shuffled() else e.value) }
        while (groups.any { it.isNotEmpty() }) {
            groups.forEach { g -> g.removeFirstOrNull()?.let { seeds.addLast(it) } }
        }
    }

    private suspend fun related(videoId: String): List<RadioCandidate> = RelatedSongs.of(innerTube, youtube, videoId)

    private companion object {
        const val PAGE_SONGS = 15
        const val MIN_PAGE_SONGS = 4
        const val MAX_SEED_DEPTH = 1
        const val SEED_ATTEMPTS = 4
        const val RECENT_WINDOW_MS = 60L * 24 * 60 * 60 * 1000
        const val PLAYED_WINDOW_MS = 365L * 24 * 60 * 60 * 1000
        const val MAX_REMEMBERED = 6_000
        val COLD_START_QUERIES = listOf("top hits", "trending songs", "popular songs this week", "viral hits")
    }
}

/** Songs to leave out: on the phone, or already listened to (by YouTube video and by title + artist). */
data class OwnedSongs(val videoIds: Set<String>, val songKeys: Set<String>) {
    companion object {
        fun of(library: List<TrackEntity>, listens: List<ListenEventEntity> = emptyList()) = OwnedSongs(
            videoIds = library.mapNotNullTo(HashSet()) { StreamTracks.videoIdOf(it.trackId, it.sourceUrl) } +
                listens.mapNotNull { it.videoId ?: StreamTracks.videoIdOf(it.trackId, null) },
            songKeys = library.mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) } +
                listens.map { RecKeys.songKey(it.title, it.artist) }
        )
    }
}

/** Which related songs make it into a feed page (pure, unit-tested). */
object ExploreFeedPicker {
    private const val PER_ARTIST = 2

    /** The category most of these songs clearly belong to, if any. */
    fun majorityCategory(candidates: List<RadioCandidate>): SongCategory? =
        candidates.map { SongCategories.classify(it.title, it.artist) }
            .filter { it.strong && it.category != SongCategory.OTHER }
            .groupingBy { it.category }.eachCount()
            .maxByOrNull { it.value }?.key

    fun pick(
        candidates: List<RadioCandidate>,
        shownVideos: Set<String>,
        shownSongs: Set<String>,
        owned: OwnedSongs,
        notInterested: Set<String>,
        max: Int,
        /** Only songs of this kind (unclear ones count as this kind). */
        category: SongCategory? = null,
        /** [SongVariants.songKeys] of songs already shown: the same song by another uploader is a repeat too. */
        shownTitles: Set<String> = emptySet(),
        /** Languages allowed ([LanguageRule]); empty = any. */
        allowed: Set<TasteLanguage> = emptySet()
    ): List<RadioCandidate> {
        val perArtist = HashMap<String, Int>()
        val seenVideos = HashSet<String>()
        val seenSongs = HashSet<String>()
        val seenTitles = HashSet<String>()
        val avoided = NotInterested.avoidedArtists(notInterested)
        val out = ArrayList<RadioCandidate>(max)
        for (c in candidates) {
            if (out.size >= max) break
            val songKey = RecKeys.songKey(c.title, c.artist)
            if (c.videoId in shownVideos || songKey in shownSongs) continue
            if (c.videoId in owned.videoIds || songKey in owned.songKeys) continue
            if (NotInterested.blocks(c.title, c.artist, notInterested, avoided)) continue
            // Re-uploads, karaoke, loops, compilations…: never in the feed (re-uploads live in "Other versions")
            if (SongQuality.isJunk(c)) continue
            val titles = SongVariants.songKeys(c.title, c.artist)
            if (titles.any { it in shownTitles || it in seenTitles }) continue
            if (category != null && SongCategories.resolve(c.title, c.artist, category) != category) continue
            if (!LanguageRule.keep(c.title, c.artist, category, allowed)) continue
            if (!seenVideos.add(c.videoId) || !seenSongs.add(songKey)) continue
            seenTitles += titles
            val artist = RecKeys.primaryArtistKey(c.artist)
            val n = perArtist[artist] ?: 0
            if (n >= PER_ARTIST) continue
            perArtist[artist] = n + 1
            out += c
        }
        return out
    }
}
