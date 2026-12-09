package com.audiofy.app.data.recs

import android.content.Context
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
import com.audiofy.app.playback.ListenRules
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChangedBy
import com.audiofy.app.playback.PlaybackController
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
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
    val topArtists: List<String> = emptyList(),
    /** The kinds of music the user listens to, biggest first (Hindi, English, Phonk …). */
    val categories: List<SongCategory> = emptyList(),
    /** The ones with a big share of the listening: allowed in suggestions even if not picked. */
    val mainCategories: List<SongCategory> = emptyList()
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
    private val json: Json,
    private val playback: PlaybackController
) {
    private val _state = MutableStateFlow(RecommendationsState())
    val state: StateFlow<RecommendationsState> = _state.asStateFlow()

    @Serializable
    private data class Cache(
        val candidates: List<RecCandidate> = emptyList(),
        val fetchedAt: Map<String, Long> = emptyMap(),
        /** Refresh count: moves the seeds and category searches along each time. */
        val round: Int = 0,
        /** Song key → when it was on screen before a refresh (those sink to the end of the rows). */
        val shown: Map<String, Long> = emptyMap(),
        /** Cache format: below [CACHE_VERSION] the stored categories came from the old guesser and are recomputed. */
        val version: Int = 0
    )

    /** Which language each artist sings in, learned from every song seen ([ArtistLanguageLearner]). */
    private var learner = ArtistLanguageLearner()
    private val languagesFile: File get() = File(context.filesDir, "artist_languages.json")
    private val languagesSerializer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))

    /** The song playing (or paused) now: Explore's first row is built from it. */
    @Volatile private var nowPlaying: Seed? = null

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
        scope.launch {
            playback.uiState
                .map { it.currentTrack }
                .distinctUntilChangedBy { t -> t?.let { RecKeys.songKey(it.title, it.artist) } }
                .debounce(1_500)
                .collect { track ->
                    nowPlaying = track?.let {
                        Seed(
                            songKey = RecKeys.songKey(it.title, it.artist), title = it.title, artist = it.artist,
                            videoId = ListenRules.videoIdFor(it.trackId, it.sourceUrl), durationMs = it.durationMs,
                            weight = 1.0, category = SongCategories.classify(it.title, it.artist).category
                        )
                    }
                    update(fetch = true, force = false)
                }
        }
        // A new taste from the picker (or Settings) changes everything: refetch right away
        scope.launch {
            preferences.taste.map { it.encode() }.distinctUntilChangedBy { it }.drop(1)
                .collect { update(fetch = true, force = true, newRound = true) }
        }
    }

    /** Pull-to-refresh / refresh button: refetch every source now. */
    fun refresh() {
        scope.launch { update(fetch = true, force = true, newRound = true) }
    }

    /** "Not interested": hide this song from now on and re-rank. */
    fun notInterested(title: String, artist: String) {
        preferences.addNotInterested(RecKeys.songKey(title, artist))
        scope.launch { update(fetch = false, force = false) }
    }

    /**
     * One refresh. A failure (no network, a database hiccup) keeps the rows already on screen and
     * never leaves the spinner stuck: these run in app-lifetime scopes where an uncaught error would
     * crash the app.
     */
    private suspend fun update(fetch: Boolean, force: Boolean, newRound: Boolean = false) {
        try {
            updateUnsafe(fetch, force, newRound)
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            // keep what is shown; the next listen or refresh tries again
        } finally {
            if (_state.value.isRefreshing) _state.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun updateUnsafe(fetch: Boolean, force: Boolean, newRound: Boolean) = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!cacheLoaded) {
                cache = runCatching { json.decodeFromString(Cache.serializer(), cacheFile.readText()) }.getOrDefault(Cache())
                if (cache.version < CACHE_VERSION) {
                    // Categories from before 2.4.3 called everything unclear "English": work them out again
                    cache = cache.copy(candidates = cache.candidates.map { it.copy(category = null) }, version = CACHE_VERSION)
                }
                learner = runCatching { ArtistLanguageLearner(json.decodeFromString(languagesSerializer, languagesFile.readText())) }
                    .getOrDefault(ArtistLanguageLearner())
                SongCategories.learned = learner.learned()
                cacheLoaded = true
            }
            if (newRound) {
                // Pull to refresh: what is on screen now goes to the back, and new seeds take over
                val now = System.currentTimeMillis()
                val onScreen = _state.value.rows.flatMap { r -> r.items.map { it.songKey } }
                cache = cache.copy(
                    round = cache.round + 1,
                    shown = (cache.shown.filterValues { now - it < SHOWN_TTL_MS } + onScreen.associateWith { now })
                        .entries.sortedByDescending { it.value }.take(MAX_SHOWN).associate { it.key to it.value }
                )
            }
            var profile = buildProfile()
            var plan = SeedPlan.of(profile, nowPlaying, cache.round)
            publish(profile, plan)
            if (!fetch || profile.isColdStart) return@withContext

            val now = System.currentTimeMillis()
            val waitMs = THROTTLE_MS - (now - lastNetworkAt)
            if (!force && waitMs > 0) {
                scheduleFetch(waitMs) // come back once the throttle window has passed
                return@withContext
            }

            val stale: (String) -> Boolean = { key -> force || now - (cache.fetchedAt[key] ?: 0L) > CACHE_TTL_MS }
            val taste = preferences.taste.value
            val seedsToFetch = plan.all.filter { stale(it.songKey) }
            // Favourite artists, plus the ones picked in the taste picker
            val wantedArtists = (profile.topArtists.take(MAX_ARTISTS) + taste.artists.take(MAX_ARTISTS))
                .distinctBy { RecKeys.primaryArtistKey(it) }
            val artistsToFetch = wantedArtists.filter { stale(RecCandidate.artistSourceKey(it)) }
            // "New songs for you": the latest uploads of your top artists
            val newArtists = (profile.topArtists + taste.artists).distinctBy { RecKeys.primaryArtistKey(it) }
                .take(MAX_NEW_ARTISTS).filter { stale(RecCandidate.newSourceKey(it)) }
            // One search per category, a different one each refresh ("latest hindi songs", "drift phonk" …)
            val searchesToFetch = profile.categories.mapNotNull { cat ->
                cat.searches.takeIf { it.isNotEmpty() }?.let { q -> cat to q[cache.round.mod(q.size)] }
            }.filter { (cat, q) -> stale(RecCandidate.categorySourceKey(cat, q)) }
            if (seedsToFetch.isEmpty() && artistsToFetch.isEmpty() && searchesToFetch.isEmpty() && newArtists.isEmpty()) {
                return@withContext
            }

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
                fetched[seed.songKey] = radioFor(videoId, seed.songKey, seed.category)
            }
            for ((cat, query) in searchesToFetch) {
                if (budget <= 0) break
                budget--
                val key = RecCandidate.categorySourceKey(cat, query)
                fetched[key] = categorySongs(cat, query, key)
            }
            for (artist in artistsToFetch) {
                if (budget <= 0) break
                budget--
                val key = RecCandidate.artistSourceKey(artist)
                fetched[key] = topSongsFor(artist, key, profile.categoryOfArtist(artist))
            }
            for (artist in newArtists) {
                if (budget <= 0) break
                budget--
                val key = RecCandidate.newSourceKey(artist)
                fetched[key] = newSongsBy(artist, key, profile.categoryOfArtist(artist), now)
            }

            // Keep recent sources (older rounds still add variety); replace refreshed ones
            val activeKeys = plan.all.map { it.songKey }.toSet() +
                wantedArtists.map { RecCandidate.artistSourceKey(it) } +
                (profile.topArtists + taste.artists).take(MAX_NEW_ARTISTS).map { RecCandidate.newSourceKey(it) }
            val keep: (String) -> Boolean = { key -> key in activeKeys || now - (cache.fetchedAt[key] ?: 0L) < RETAIN_MS }
            val kept = cache.candidates.filter { keep(it.sourceKey) && it.sourceKey !in fetched.keys }
            cache = cache.copy(
                candidates = (fetched.values.flatten() + kept).take(MAX_POOL),
                fetchedAt = cache.fetchedAt.filterKeys(keep) + fetched.keys.associateWith { now }
            )
            writeAtomically(cacheFile, json.encodeToString(Cache.serializer(), cache))
            learnLanguages(fetched.values.flatten().map { it.title to it.artist })

            profile = buildProfile()
            plan = SeedPlan.of(profile, nowPlaying, cache.round)
            publish(profile, plan)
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

    /** Writes a whole file or nothing: a crash mid-write can't corrupt (and so wipe) what was saved. */
    private fun writeAtomically(file: File, text: String) {
        val atomic = android.util.AtomicFile(file)
        val out = runCatching { atomic.startWrite() }.getOrNull() ?: return
        runCatching {
            out.write(text.toByteArray())
            atomic.finishWrite(out)
        }.onFailure { atomic.failWrite(out) }
    }

    /** Learns artists' languages from these songs and puts the result to use everywhere. */
    private fun learnLanguages(songs: List<Pair<String, String>>) {
        var changed = false
        songs.forEach { (title, artist) -> if (learner.observe(title, artist)) changed = true }
        if (!changed) return
        SongCategories.learned = learner.learned()
        writeAtomically(languagesFile, json.encodeToString(languagesSerializer, learner.snapshot()))
    }

    private suspend fun buildProfile(): TasteProfile {
        val now = System.currentTimeMillis()
        val events = repository.recentListens(now - PROFILE_WINDOW_MS)
        val library = repository.allTracks.first()
        learnLanguages(events.map { it.title to it.artist } + library.map { it.title to it.artist })
        val inPlaylists = runCatching { repository.userPlaylistTrackIds() }.getOrDefault(emptyList())
        val liked = runCatching { repository.likedTracks.first() }.getOrDefault(emptyList())
        val taste = preferences.taste.value
        val signals = TasteSignals(
            likedTrackIds = liked.mapTo(HashSet()) { it.trackId },
            notInterestedKeys = preferences.notInterestedKeys,
            searchPickedArtists = preferences.searchPickedArtists,
            chosenArtists = taste.artists,
            chosenLanguages = taste.languages
        )
        return TasteProfile.build(events, library, inPlaylists, now, signals)
    }

    private suspend fun publish(profile: TasteProfile, plan: SeedPlan) {
        val library = repository.allTracks.first()
        val ownedKeys = library.mapTo(HashSet()) { RecKeys.songKey(it.title, it.artist) }
        val ownedVideoIds = library.mapNotNullTo(HashSet()) { ListenRules.videoIdFor(it.trackId, it.sourceUrl) }
        val now = System.currentTimeMillis()
        val scored = RecommendationRanker.score(
            candidates = cache.candidates,
            profile = profile,
            // Never suggest what you have, what you played, what's playing, or what you turned down
            excludeSongKeys = ownedKeys + preferences.notInterestedKeys + listOfNotNull(nowPlaying?.songKey),
            excludeVideoIds = ownedVideoIds + listOfNotNull(nowPlaying?.videoId),
            shownBefore = cache.shown.filterValues { now - it < SHOWN_TTL_MS }.keys,
            sourceCategories = plan.all.associate { it.songKey to it.category },
            // Only songs in your languages; songs like the one playing (or just played) may share its language
            allowed = LanguageRule.allowed(preferences.taste.value.tasteLanguages, listened = mainLanguages(profile)),
            seedLanguages = listOfNotNull(plan.nowPlaying, plan.previous)
                .mapNotNull { s -> TasteLanguage.of(s.category)?.let { s.songKey to it } }.toMap()
        )
        val rows = if (profile.isColdStart) emptyList() else RecommendationRanker.buildRows(scored, profile, plan)
        _state.update {
            it.copy(
                rows = rows, isColdStart = profile.isColdStart, hasLoaded = true,
                topArtists = profile.topArtists, categories = profile.categories,
                mainCategories = mainLanguages(profile)
            )
        }
    }

    /** Languages with a big share of the listening: they count as yours even if not picked. */
    private fun mainLanguages(profile: TasteProfile): List<SongCategory> =
        profile.categories.filter { profile.categoryShare(it) >= LanguageRule.MAIN_LANGUAGE_SHARE }

    /** Category of a suggestion: its own clear signs, else the category of the song it came from. */
    private fun categoryName(title: String, artist: String, context: SongCategory?): String =
        SongCategories.resolve(title, artist, context).name

    private suspend fun radioFor(videoId: String, seedKey: String, seedCategory: SongCategory): List<RecCandidate> {
        val radio = runCatching { innerTube.songRadio(videoId) }.getOrDefault(emptyList())
        if (radio.isNotEmpty()) {
            return radio.take(PER_SOURCE).mapIndexed { i, t ->
                RecCandidate(t.videoId, t.title, t.artist, t.thumbnailUrl, t.durationMs, RecCandidate.RADIO, seedKey, i,
                    categoryName(t.title, t.artist, seedCategory), official = t.official)
            }
        }
        // Fallback: YouTube's related videos (channel name as artist, title cleaned on display)
        return runCatching { youtube.relatedSongs(videoId, PER_SOURCE) }.getOrDefault(emptyList()).mapIndexedNotNull { i, item ->
            val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapIndexedNotNull null
            item.toRecCandidate(id, RecCandidate.RADIO, seedKey, i, categoryName(item.title, item.subtitle, seedCategory))
        }
    }

    /** Fresh songs of one category from a search ("new punjabi songs"); songs of other kinds are dropped. */
    private suspend fun categorySongs(category: SongCategory, query: String, sourceKey: String): List<RecCandidate> {
        val tracks = runCatching { youtube.searchMusicCatalog(query).tracks }.getOrDefault(emptyList())
        return tracks.mapNotNull { item ->
            val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapNotNull null
            val cat = categoryName(item.title, item.subtitle, category)
            if (cat != category.name) return@mapNotNull null
            Triple(id, item, cat)
        }.take(PER_SOURCE).mapIndexed { i, (id, item, cat) ->
            item.toRecCandidate(id, RecCandidate.CATEGORY, sourceKey, i, cat)
        }
    }

    private suspend fun topSongsFor(artist: String, sourceKey: String, artistCategory: SongCategory?): List<RecCandidate> {
        val artistKey = RecKeys.primaryArtistKey(artist)
        val tracks = runCatching { youtube.searchMusicCatalog(artist).tracks }.getOrDefault(emptyList())
        return tracks
            .filter { artistKey in RecKeys.artistKeys(it.subtitle) } // the artist's own songs only
            .take(PER_SOURCE)
            .mapIndexedNotNull { i, item ->
                val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapIndexedNotNull null
                item.toRecCandidate(id, RecCandidate.ARTIST, sourceKey, i, categoryName(item.title, item.subtitle, artistCategory))
            }
    }

    /**
     * An artist's recent uploads for "New songs for you": credited to that artist, uploaded in the
     * last [NEW_SONG_WINDOW_MS], not junk, from a trustworthy-looking channel. Newest first.
     */
    private suspend fun newSongsBy(artist: String, sourceKey: String, artistCategory: SongCategory?, now: Long): List<RecCandidate> {
        val items = youtube.searchSongs("$artist new song", limit = 20, videos = true)
        return NewSongsPicker.pick(artist, items, now).mapIndexedNotNull { i, item ->
            val id = ListenRules.videoIdFor(item.id, item.sourceUrl) ?: return@mapIndexedNotNull null
            item.toRecCandidate(id, RecCandidate.NEW, sourceKey, i, categoryName(item.title, item.subtitle, artistCategory))
        }
    }

    private fun com.audiofy.app.data.model.OnlineSearchItem.toRecCandidate(
        videoId: String, origin: String, sourceKey: String, rank: Int, category: String
    ) = RecCandidate(
        videoId, title, subtitle, coverUrl, durationMs, origin, sourceKey, rank, category,
        official = official, verified = verified, viewCount = viewCount, uploadedAt = uploadedAt
    )

    private companion object {
        const val THROTTLE_MS = 90_000L
        const val CACHE_TTL_MS = 12L * 60 * 60 * 1000
        const val PROFILE_WINDOW_MS = 120L * 24 * 60 * 60 * 1000
        /** Max network requests per refresh (song radios + artist searches + id lookups). */
        const val REQUEST_BUDGET = 32
        const val MAX_ARTISTS = 3
        const val MAX_NEW_ARTISTS = 6
        const val CACHE_VERSION = 2
        const val PER_SOURCE = 50
        const val MAX_POOL = 2_000
        /** Sources from earlier refreshes stay this long (more variety without new requests). */
        const val RETAIN_MS = 3L * 24 * 60 * 60 * 1000
        const val SHOWN_TTL_MS = 2L * 24 * 60 * 60 * 1000
        const val MAX_SHOWN = 1_500
    }
}
