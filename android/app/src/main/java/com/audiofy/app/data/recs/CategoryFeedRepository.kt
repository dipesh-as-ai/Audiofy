package com.audiofy.app.data.recs

import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.playback.RadioCandidate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** One category chip's page: top songs, then playlists and albums. */
data class CategoryPage(
    val songs: List<RadioCandidate> = emptyList(),
    val playlists: List<OnlineSearchItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val loadedAt: Long = 0L
)

data class CategoryFeedState(
    val selected: ExploreCategory = ExploreCategory.FOR_YOU,
    /** Chips in display order (For you first, your languages next). */
    val chips: List<ExploreCategory> = ExploreCategory.ordered(emptyList()),
    val pages: Map<ExploreCategory, CategoryPage> = emptyMap()
) {
    val page: CategoryPage get() = pages[selected] ?: CategoryPage()
}

/**
 * Backs Explore's category chips. A chip's page comes from a few searches for that genre or mood
 * (YouTube Music songs, in turns, re-uploads removed) plus a playlists search; it's kept for
 * [FRESH_MS] so switching chips back and forth costs nothing.
 */
@Singleton
class CategoryFeedRepository @Inject constructor(
    private val youtube: YouTubeAudioResolver,
    private val recommendations: RecommendationRepository,
    private val repository: com.audiofy.app.data.repository.AudiofyRepository,
    private val preferences: AudiofyPreferences
) {
    private val _state = MutableStateFlow(CategoryFeedState())
    val state: StateFlow<CategoryFeedState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<ExploreCategory, Job>()

    /** Reorders the chips when your listening changes (cheap; call whenever Explore shows). */
    fun syncChips() {
        val chips = ExploreCategory.ordered(recommendations.state.value.categories, preferences.taste.value.exploreCategories)
        if (chips != _state.value.chips) _state.update { it.copy(chips = chips) }
    }

    fun select(category: ExploreCategory) {
        syncChips()
        _state.update { it.copy(selected = category) }
        prefetch(category)
    }

    /** Loads a chip's page in the background (Home's first-day songs) without switching Explore to it. */
    fun prefetch(category: ExploreCategory) {
        if (category == ExploreCategory.FOR_YOU) return
        val page = _state.value.pages[category]
        val stale = page == null || page.songs.isEmpty() || System.currentTimeMillis() - page.loadedAt > FRESH_MS
        if (stale && page?.isLoading != true) load(category)
    }

    /** Pull to refresh / retry on the selected chip. */
    fun refresh() {
        val category = _state.value.selected
        if (category != ExploreCategory.FOR_YOU) load(category)
    }

    private fun load(category: ExploreCategory) {
        jobs[category]?.cancel()
        setPage(category) { it.copy(isLoading = true, error = null) }
        jobs[category] = scope.launch {
            val result = runCatching { fetch(category) }
            result.onSuccess { (songs, playlists) ->
                setPage(category) {
                    CategoryPage(
                        songs = songs,
                        playlists = playlists,
                        error = if (songs.isEmpty() && playlists.isEmpty()) "Nothing came back. Check your connection and try again." else null,
                        loadedAt = if (songs.isEmpty()) 0L else System.currentTimeMillis()
                    )
                }
            }.onFailure { e ->
                setPage(category) { it.copy(isLoading = false, error = e.message ?: "Couldn't load ${category.label}") }
            }
        }
    }

    private suspend fun fetch(category: ExploreCategory): Pair<List<RadioCandidate>, List<OnlineSearchItem>> = coroutineScope {
        val songLists = category.songQueries.map { q ->
            async { youtube.searchSongs(q, limit = 20).mapNotNull { it.toRadioCandidate() } }
        }
        val playlistQuery = category.playlistQueries.firstOrNull()
        val collections = async {
            playlistQuery?.let { q -> runCatching { youtube.searchMusicCatalog(q) }.getOrNull() }
                ?.let { (it.playlists + it.albums).filter { pl -> pl.sourceUrl.isNotBlank() }.distinctBy { pl -> pl.sourceUrl }.take(12) }
                .orEmpty()
        }
        val songs = CategoryPicker.pick(
            category = category,
            resultsPerQuery = songLists.awaitAll(),
            notInterested = preferences.notInterestedKeys,
            favouriteArtists = (preferences.taste.value.artists + recommendations.state.value.topArtists).distinct(),
            max = MAX_SONGS,
            // Songs you have or played lately aren't news: the chip shows songs new to you
            skip = runCatching {
                OwnedSongs.of(
                    repository.allTracks.first(),
                    repository.recentListens(System.currentTimeMillis() - PLAYED_WINDOW_MS)
                )
            }.getOrDefault(OwnedSongs(emptySet(), emptySet()))
        )
        songs to collections.await()
    }

    private fun setPage(category: ExploreCategory, change: (CategoryPage) -> CategoryPage) {
        _state.update { st -> st.copy(pages = st.pages + (category to change(st.pages[category] ?: CategoryPage()))) }
    }

    companion object {
        const val MAX_SONGS = 40
        private const val PLAYED_WINDOW_MS = 90L * 24 * 60 * 60 * 1000
        private const val FRESH_MS = 30L * 60 * 1000
    }
}
