package com.audiofy.app.data.search

import android.content.Context
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.recs.RecommendationRepository
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    val artists: List<PopularArtist> = emptyList()
)

/**
 * Data for the Search tab's idle state: popular artists with photos.
 * The artist list is computed offline; photos come from YouTube Music once and are cached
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

    private val chartArtists = MutableStateFlow<List<String>>(emptyList())
    private val images = MutableStateFlow<Map<String, CachedImage>>(emptyMap())

    private val artistNames: StateFlow<List<String>> =
        combine(recommendations.state, repository.allTracks, chartArtists) { recs, library, charts ->
            PopularArtists.rank(recs.topArtists, library, charts)
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<SearchDiscovery> =
        combine(artistNames, images) { names, imgs ->
            SearchDiscovery(
                artists = names.map { PopularArtist(it, imgs[key(it)]?.url?.ifBlank { null }) }
            )
        }.stateIn(scope, SharingStarted.Eagerly, SearchDiscovery())

    init {
        scope.launch { loadCache() }
    }

    /** Explore's chart artists: the fallback faces before the user has a taste profile. */
    fun setChartArtists(artists: List<String>) {
        if (artists != chartArtists.value) chartArtists.value = artists
    }

    /** Fetches photos the cache lacks (or has stale) for the artists shown now; call when Search opens. */
    fun refreshImages() {
        scope.launch {
            val names = withTimeoutOrNull(10_000) { artistNames.first { it.isNotEmpty() } } ?: return@launch
            fetchMissing(names.take(MAX_LOOKUPS))
        }
    }

    /** Artist key → photo URL, for any artist whose photo is cached (the taste picker reads it). */
    val artistImages: StateFlow<Map<String, String>> =
        images.map { m -> m.filterValues { it.url.isNotBlank() }.mapValues { it.value.url } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Photos for these artists (the taste picker's grid), a few at a time; cached for 30 days. */
    fun fetchImages(names: List<String>) {
        scope.launch { fetchMissing(names) }
    }

    fun imageKey(name: String): String = key(name)

    private suspend fun fetchMissing(names: List<String>) = mutex.withLock {
        loadCache()
        val now = System.currentTimeMillis()
        val missing = names.distinctBy(::key)
            .filter { name -> images.value[key(name)]?.let { now - it.fetchedAt > IMAGE_TTL_MS } ?: true }
        if (missing.isEmpty()) return@withLock
        // A few lookups at once: the picker's grid fills in quickly without flooding the network
        missing.chunked(PARALLEL_LOOKUPS).forEach { batch ->
            val found = coroutineScope {
                batch.map { name -> async { key(name) to CachedImage(runCatching { innerTube.searchArtistImage(name) }.getOrNull().orEmpty(), now) } }
                    .awaitAll()
            }
            images.value = images.value + found
        }
        runCatching { cacheFile.writeText(json.encodeToString(ImageCache.serializer(), ImageCache(images.value))) }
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
        private const val PARALLEL_LOOKUPS = 6
    }
}
