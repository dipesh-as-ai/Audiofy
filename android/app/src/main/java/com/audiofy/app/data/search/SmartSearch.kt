package com.audiofy.app.data.search

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.recs.RecommendationRepository
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Search tuned to the person using it.
 *
 * Songs search runs the typed text and, alongside it, the completion of a half-typed word (from your
 * own past searches, else YouTube Music's type-ahead), then [SearchRanker] orders the merged results
 * by relevance and your taste. Type-ahead mixes your past searches and library with YouTube Music's.
 */
@Singleton
class SmartSearch @Inject constructor(
    private val innerTube: YouTubeMusicInnerTube,
    private val youtube: YouTubeAudioResolver,
    private val preferences: AudiofyPreferences,
    private val repository: AudiofyRepository,
    private val recommendations: RecommendationRepository
) {
    private val remoteCache = android.util.LruCache<String, List<String>>(60)
    @Volatile private var cachedProfile: Pair<Long, SearchProfile>? = null

    /** Songs, playlists and albums for [query], songs ordered for you. */
    suspend fun searchSongs(query: String): OnlineSearchResults = coroutineScope {
        val raw = async { youtube.searchMusicCatalog(query) }
        val profileDeferred = async { profile() }
        val completion = SearchRanker.completionFor(query, preferences.recentSearches, remoteSuggestions(query))
        val extra = completion?.let { c -> async { youtube.searchSongs(c, limit = 15) } }
        val results = raw.await()
        val more = extra?.await().orEmpty()
        // Take the two lists in turns so the completion's songs start near the top too
        val merged = interleave(results.tracks, more)
        results.copy(tracks = SearchRanker.rank(query, merged, profileDeferred.await(), completion))
    }

    /** YouTube tab: same relevance and taste, but covers and slowed versions are what it's for. */
    suspend fun rankYouTube(query: String, results: OnlineSearchResults): OnlineSearchResults =
        results.copy(tracks = SearchRanker.rank(query, results.tracks, profile(), completion = null, penalizeReuploads = false))

    /** Type-ahead for the Songs tab: your past searches, your library, then YouTube Music. */
    suspend fun suggestions(query: String): List<String> =
        SearchRanker.suggestions(query, profile(), remoteSuggestions(query))

    /** YouTube Music's type-ahead (plain YouTube's when that fails); cached per query. */
    suspend fun remoteSuggestions(query: String): List<String> {
        val key = query.trim().lowercase()
        if (key.length < 2) return emptyList()
        remoteCache.get(key)?.let { return it }
        val list = withContext(Dispatchers.IO) { runCatching { innerTube.searchSuggestions(query.trim()) }.getOrDefault(emptyList()) }
            .ifEmpty { youtube.suggest(query) }
        if (list.isNotEmpty()) remoteCache.put(key, list)
        return list
    }

    /** You searched [query] (submitted it, or picked a result from it). */
    fun recordSearch(query: String) {
        preferences.addRecentSearch(query)
        cachedProfile = null
    }

    /** You picked a song by [artist] from search results. */
    fun recordPick(query: String, artist: String) {
        recordSearch(query)
        RecKeys.primaryArtistKey(artist).takeIf { it.isNotEmpty() }?.let(preferences::addSearchPickedArtist)
    }

    val recentSearches: List<String> get() = preferences.recentSearches

    private suspend fun profile(): SearchProfile {
        cachedProfile?.let { (at, p) -> if (System.currentTimeMillis() - at < PROFILE_TTL_MS) return p }
        val p = withContext(Dispatchers.IO) {
            val library = runCatching { repository.allTracks.first() }.getOrDefault(emptyList())
            val liked = runCatching { repository.likedTracks.first() }.getOrDefault(emptyList())
            val top = recommendations.state.value.topArtists
            val taste = preferences.taste.value
            val favourites = HashMap<String, Double>()
            // Artists picked in the taste picker count as favourites from day one
            taste.artists.forEach { name ->
                val key = RecKeys.primaryArtistKey(name)
                if (key.isNotEmpty()) favourites[key] = maxOf(favourites[key] ?: 0.0, 0.8)
            }
            top.forEachIndexed { i, name ->
                val key = RecKeys.primaryArtistKey(name)
                if (key.isNotEmpty()) favourites[key] = maxOf(favourites[key] ?: 0.0, 1.0 - 0.5 * i / top.size.coerceAtLeast(1))
            }
            liked.forEach { t ->
                val key = RecKeys.primaryArtistKey(t.artist)
                if (key.isNotEmpty()) favourites[key] = maxOf(favourites[key] ?: 0.0, 0.5)
            }
            SearchProfile(
                favouriteArtists = favourites,
                pickedArtists = preferences.searchPickedArtists,
                ownedSongKeys = (library + liked).mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) },
                recentSearches = preferences.recentSearches,
                languages = taste.languages + recommendations.state.value.categories,
                libraryNames = (top + library.map { it.artist } + library.map { it.title })
                    .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    .distinct()
            )
        }
        cachedProfile = System.currentTimeMillis() to p
        return p
    }

    private fun <T> interleave(a: List<T>, b: List<T>): List<T> {
        val out = ArrayList<T>(a.size + b.size)
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let(out::add)
            b.getOrNull(i)?.let(out::add)
        }
        return out
    }

    private companion object {
        const val PROFILE_TTL_MS = 60_000L
    }
}
