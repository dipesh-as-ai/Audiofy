package com.audiofy.app.data.search

import android.content.Context
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.recs.RecommendationRepository
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PopularArtist(val name: String, val imageUrl: String?)

data class SearchDiscovery(
    val moods: List<TrendingMood> = TrendingMoods.defaults(),
    val artists: List<PopularArtist> = emptyList()
)

/**
 * Data for the Search tab's idle state: taste-ordered mood chips and popular artists with photos.
 * Moods and the artist list are computed offline; photos come from YouTube Music once and are cached
 * on disk for [IMAGE_TTL_MS] (failed lookups too, so a missing photo isn't retried every visit).
 */
@Singleton
class SearchDiscoveryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudiofyRepository,
    private val recommendations: RecommendationRepository,
    private val innerTube: YouTubeMusicInnerTube,
    private val json: Json
) {
    @Serializable
    private data class CachedImage(val url: String = "", val fetchedAt: Long = 0L)

    @Serializable
    private data class ImageCache(val images: Map<String, CachedImage> = emptyMap())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheFile: File get() = File(context.filesDir, "artist_images.json")
    private val mutex = Mutex()
    private var cacheLoaded = false

    private val moods = MutableStateFlow(TrendingMoods.defaults())
    private val chartArtists = MutableStateFlow<List<String>>(emptyList())
    private val images = MutableStateFlow<Map<String, CachedImage>>(emptyMap())

    private val artistNames: StateFlow<List<String>> =
        combine(recommendations.state, repository.allTracks, chartArtists) { recs, library, charts ->
            PopularArtists.rank(recs.topArtists, library, charts)
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<SearchDiscovery> =
        combine(moods, artistNames, images) { m, names, imgs ->
            SearchDiscovery(
                moods = m,
                artists = names.map { PopularArtist(it, imgs[key(it)]?.url?.ifBlank { null }) }
            )
        }.stateIn(scope, SharingStarted.Eagerly, SearchDiscovery())

    init {
        startMoodUpdates()
        scope.launch { loadCache() }
    }

    @OptIn(FlowPreview::class)
    private fun startMoodUpdates() {
        scope.launch {
            combine(repository.listenCount, repository.allTracks) { _, tracks -> tracks }
                .debounce(1_500)
                .collect { library ->
                    val now = System.currentTimeMillis()
                    val listens = runCatching { repository.recentListens(now - MOOD_WINDOW_MS) }.getOrDefault(emptyList())
                    moods.value = TrendingMoods.rank(listens, library, now)
                }
        }
    }

    /** Explore's chart artists: the fallback faces before the user has a taste profile. */
    fun setChartArtists(artists: List<String>) {
        if (artists != chartArtists.value) chartArtists.value = artists
    }

    /** Fetches photos the cache lacks (or has stale) for the artists shown now; call when Search opens. */
    fun refreshImages() {
        scope.launch {
            mutex.withLock {
                loadCache()
                val names = withTimeoutOrNull(10_000) { artistNames.first { it.isNotEmpty() } } ?: return@withLock
                val now = System.currentTimeMillis()
                val missing = names
                    .filter { name -> images.value[key(name)]?.let { now - it.fetchedAt > IMAGE_TTL_MS } ?: true }
                    .take(MAX_LOOKUPS)
                if (missing.isEmpty()) return@withLock
                for (name in missing) {
                    val url = runCatching { innerTube.searchArtistImage(name) }.getOrNull().orEmpty()
                    images.value = images.value + (key(name) to CachedImage(url, now))
                }
                runCatching { cacheFile.writeText(json.encodeToString(ImageCache.serializer(), ImageCache(images.value))) }
            }
        }
    }

    private fun loadCache() {
        if (cacheLoaded) return
        cacheLoaded = true
        val cached = runCatching { json.decodeFromString(ImageCache.serializer(), cacheFile.readText()) }.getOrNull() ?: return
        images.value = cached.images + images.value
    }

    private fun key(name: String) = RecKeys.primaryArtistKey(name)

    companion object {
        const val IMAGE_TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_LOOKUPS = PopularArtists.MAX
        private const val MOOD_WINDOW_MS = 60L * 24 * 60 * 60 * 1000
    }
}
