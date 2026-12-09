package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.data.storage.TrackTextHeuristics
import com.audiofy.app.playback.ListenRules
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * On-device recommendations, in three pure steps (all unit tested):
 *  1. TasteProfile.build: listening history + library → artist affinities and "seed" songs.
 *  2. Candidates are fetched elsewhere (song radio per seed, top songs per favourite artist).
 *  3. RecommendationRanker: scores candidates against the profile and lays out Explore's rows.
 */

/** Normalised keys so "Arijit Singh", "ARIJIT SINGH - Topic" and "Arijit Singh, Shreya" line up. */
object RecKeys {
    private val ARTIST_SPLIT = Regex("""\s*(?:,|&|/|\bx\b|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
    private val CHANNEL_NOISE = Regex("""\s*(?:-\s*topic|vevo|official)\s*$""", RegexOption.IGNORE_CASE)

    fun artistKeys(artist: String): List<String> =
        artist.split(ARTIST_SPLIT)
            .map { TextMatch.normalize(it.replace(CHANNEL_NOISE, "")) }
            .filter { it.isNotEmpty() && it != "unknown artist" && it != "unknown" }
            .distinct()

    fun primaryArtistKey(artist: String): String = artistKeys(artist).firstOrNull().orEmpty()

    /** Same song, any upload: cleaned title + first artist. */
    fun songKey(title: String, artist: String): String {
        val (a, t) = TrackTextHeuristics.resolveArtistTitle(artist, title)
        return TextMatch.normalize(TrackTextHeuristics.searchTitle(t)) + "|" + primaryArtistKey(a.ifBlank { artist })
    }
}

data class Seed(
    val songKey: String,
    val title: String,
    val artist: String,
    val videoId: String?,
    val durationMs: Long,
    val weight: Double,
    val category: SongCategory = SongCategory.OTHER,
    /** Last time it was listened to (0 = only in the library). */
    val lastPlayedAt: Long = 0L
)

/**
 * What the user told us directly (2.4): liked songs, "Not interested", search picks and the taste
 * picker. Listening history comes in separately.
 */
data class TasteSignals(
    /** Track ids in Liked Songs. */
    val likedTrackIds: Set<String> = emptySet(),
    /** Song keys marked "Not interested" ("title|artist"). */
    val notInterestedKeys: Set<String> = emptySet(),
    /** Artist key → times a song of theirs was picked from search results. */
    val searchPickedArtists: Map<String, Int> = emptyMap(),
    /** Artists picked in the taste picker (display names). */
    val chosenArtists: List<String> = emptyList(),
    /** Languages picked in the taste picker. */
    val chosenLanguages: Set<SongCategory> = emptySet()
) {
    val isEmpty: Boolean get() = chosenArtists.isEmpty() && chosenLanguages.isEmpty()
}

data class TasteProfile(
    /** Artist key → affinity (can be negative for mostly-skipped artists). */
    val artistScores: Map<String, Double>,
    /** Artist key → display name (most recent spelling). */
    val artistNames: Map<String, String>,
    /** Songs to build "song radio" from, strongest first, one per artist. */
    val seeds: List<Seed>,
    /** Songs the user keeps skipping: never recommend them back. */
    val avoidSongKeys: Set<String>,
    /** Plays (new listens + legacy play counts) and downloads seen; drives the cold-start state. */
    val signalCount: Int,
    /** Every song with a positive score, best first, at most two per artist (seeds rotate through it). */
    val seedPool: List<Seed> = seeds,
    /** Songs listened to lately, newest first ("Because you played …"). */
    val recentSeeds: List<Seed> = emptyList(),
    /** Songs the user already listened to: Explore never suggests them again. */
    val playedSongKeys: Set<String> = emptySet(),
    val playedVideoIds: Set<String> = emptySet(),
    /** [com.audiofy.app.data.finder.SongVariants.songKeys] of songs listened to: the same song by another uploader is "played" too. */
    val playedTitleKeys: Set<String> = emptySet(),
    /** How much of the listening is Hindi, English, Phonk … */
    val categoryWeights: Map<SongCategory, Double> = emptyMap(),
    /** Artist key → the category most of their songs belong to. */
    val artistCategories: Map<String, SongCategory> = emptyMap(),
    /** Liked songs, strongest first ("Because you liked …"). */
    val likedSeeds: List<Seed> = emptyList(),
    /** Artists turned down again and again ("Not interested" 3+ times): never suggested. */
    val avoidArtists: Set<String> = emptySet(),
    /** Languages picked in the taste picker. */
    val chosenLanguages: Set<SongCategory> = emptySet(),
    /** The user picked a taste (so there's something to recommend from on day one). */
    val hasExplicitTaste: Boolean = false
) {
    private val maxScore = artistScores.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0

    /** Nothing to go on yet: too little listening and no taste picked. */
    val isColdStart: Boolean get() = (signalCount < COLD_START_SIGNALS || seeds.isEmpty()) && !hasExplicitTaste

    /** Display names of the favourite artists, best first. */
    val topArtists: List<String> =
        artistScores.entries.filter { it.value > 0 }.sortedByDescending { it.value }.mapNotNull { artistNames[it.key] }

    /** In [-1, 1]: how much the user likes this (possibly multi-) artist. */
    fun affinity(artist: String): Double =
        RecKeys.artistKeys(artist).maxOfOrNull { (artistScores[it] ?: 0.0) / maxScore }?.coerceIn(-1.0, 1.0) ?: 0.0

    fun knowsArtist(artist: String): Boolean = RecKeys.artistKeys(artist).any { (artistScores[it] ?: 0.0) > 0.0 }

    private val categoryTotal = categoryWeights.values.sum().takeIf { it > 0 } ?: 1.0

    /** Share of the listening in [category], 0..1. */
    fun categoryShare(category: SongCategory): Double = (categoryWeights[category] ?: 0.0) / categoryTotal

    /** The categories the user really listens to, biggest first (each at least [MIN_CATEGORY_SHARE]). */
    val categories: List<SongCategory> = categoryWeights.entries
        .filter { it.key != SongCategory.OTHER && it.value > 0 }
        .sortedByDescending { it.value }
        .filterIndexed { i, e -> i == 0 || e.value / categoryTotal >= MIN_CATEGORY_SHARE }
        .map { it.key }
        .take(MAX_CATEGORIES)

    /** Category of an artist the user knows, if any. */
    fun categoryOfArtist(artist: String): SongCategory? =
        RecKeys.artistKeys(artist).firstNotNullOfOrNull { artistCategories[it] }

    companion object {
        const val HALF_LIFE_DAYS = 14.0
        const val COLD_START_SIGNALS = 3
        private const val DAY_MS = 24.0 * 60 * 60 * 1000

        const val W_COMPLETED = 1.0
        const val W_PARTIAL = 0.4
        const val W_SKIP = -0.6
        const val W_DOWNLOADED = 1.5
        const val W_IN_USER_PLAYLIST = 0.8
        const val W_LEGACY_PLAY = 0.3
        const val W_LOCAL_FILE = 0.2
        /** A liked song says more than any playlist. */
        const val W_LIKED = 1.5
        const val W_NOT_INTERESTED = -0.5
        const val NOT_INTERESTED_AVOID = 3
        const val W_SEARCH_PICK = 0.3
        const val SEARCH_PICK_CAP = 1.0
        /** Taste-picker artists start strong, then fade as real listening takes over. */
        const val W_CHOSEN_ARTIST = 1.2
        const val W_CHOSEN_LANGUAGE = 2.0
        const val CHOSEN_FADE_SIGNALS = 40.0
        const val CHOSEN_MIN_FADE = 0.25
        private const val LOCAL_CAP_PER_ARTIST = 1.0
        private const val MAX_SEEDS = 5
        private const val MAX_POOL_SEEDS = 40
        private const val MAX_RECENT_SEEDS = 10
        const val MIN_CATEGORY_SHARE = 0.10
        const val MAX_CATEGORIES = 4

        fun decay(atMs: Long, nowMs: Long): Double {
            val days = max(0.0, (nowMs - atMs) / DAY_MS)
            return 0.5.pow(days / HALF_LIFE_DAYS)
        }

        fun build(
            events: List<ListenEventEntity>,
            library: List<TrackEntity>,
            userPlaylistTrackIds: Collection<String>,
            nowMs: Long,
            extra: TasteSignals = TasteSignals()
        ): TasteProfile {
            val scores = HashMap<String, Double>()
            val names = HashMap<String, String>()
            val localByArtist = HashMap<String, Double>()

            class SongAcc(val title: String, val artist: String, var videoId: String?, val durationMs: Long) {
                var score = 0.0
                var completed = 0
                var skips = 0
                var lastSkipAt = 0L
                var lastHeardAt = 0L
            }
            val played = HashSet<String>()
            val playedVideos = HashSet<String>()
            val playedTitles = HashSet<String>()
            val songs = LinkedHashMap<String, SongAcc>()

            fun addArtist(artist: String, w: Double) {
                RecKeys.artistKeys(artist).forEachIndexed { i, key ->
                    // Featured artists count, but less than the main artist
                    scores[key] = (scores[key] ?: 0.0) + if (i == 0) w else w * 0.5
                }
                artist.split(Regex("""\s*(?:,|&)\s*""")).firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { display ->
                    names.putIfAbsent(RecKeys.primaryArtistKey(artist), display.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), ""))
                }
            }

            fun song(title: String, artist: String, videoId: String?, durationMs: Long): SongAcc {
                val acc = songs.getOrPut(RecKeys.songKey(title, artist)) { SongAcc(title, artist, videoId, durationMs) }
                if (acc.videoId == null && videoId != null) acc.videoId = videoId
                return acc
            }

            var signals = 0
            val listenedTrackIds = HashSet<String>()
            // Newest first so display names and video ids come from the latest listen
            for (e in events.sortedByDescending { it.startedAt }) {
                listenedTrackIds += e.trackId
                val w = when {
                    e.completed -> W_COMPLETED
                    // Skipping a song you were only previewing says less than skipping one you chose
                    e.skipped -> if (e.wasPreview) W_SKIP * 0.5 else W_SKIP
                    else -> W_PARTIAL
                } * decay(e.startedAt, nowMs)
                addArtist(e.artist, w)
                val s = song(e.title, e.artist, e.videoId, e.durationMs)
                s.score += w
                played += RecKeys.songKey(e.title, e.artist)
                playedTitles += SongVariants.songKeys(e.title, e.artist)
                e.videoId?.let { playedVideos += it }
                if (!e.skipped) s.lastHeardAt = max(s.lastHeardAt, e.startedAt)
                if (e.completed) s.completed++
                if (e.skipped) {
                    s.skips++
                    s.lastSkipAt = max(s.lastSkipAt, e.startedAt)
                }
                if (!e.skipped) signals++
            }

            val inUserPlaylists = userPlaylistTrackIds.toHashSet()
            val likedSongs = LinkedHashMap<String, SongAcc>()
            for (t in library) {
                // Streams saved by a like / playlist add are rows too, but not downloads
                val downloaded = t.source != TrackSource.LOCAL_STORAGE && t.source != TrackSource.STREAM
                if (downloaded) {
                    val w = W_DOWNLOADED * decay(t.dateAdded, nowMs)
                    addArtist(t.artist, w)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += w
                    signals++
                } else {
                    val key = RecKeys.primaryArtistKey(t.artist)
                    if (key.isNotEmpty()) localByArtist[key] = min(LOCAL_CAP_PER_ARTIST, (localByArtist[key] ?: 0.0) + W_LOCAL_FILE)
                }
                if (t.playCount > 0 && t.trackId !in listenedTrackIds) {
                    // Plays from before listening history existed still count (once: not on top of listen events)
                    val w = W_LEGACY_PLAY * min(t.playCount, 10L) * decay(t.lastPlayedAt, nowMs)
                    addArtist(t.artist, w)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += w
                    signals += min(t.playCount, 3L).toInt()
                }
                if (t.trackId in extra.likedTrackIds) {
                    addArtist(t.artist, W_LIKED)
                    val s = song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs)
                    s.score += W_LIKED
                    likedSongs[RecKeys.songKey(t.title, t.artist)] = s
                    signals++
                } else if (t.trackId in inUserPlaylists) {
                    addArtist(t.artist, W_IN_USER_PLAYLIST)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += W_IN_USER_PLAYLIST
                }
            }
            localByArtist.forEach { (k, v) -> scores[k] = (scores[k] ?: 0.0) + v }

            // Search picks: a little each, capped
            extra.searchPickedArtists.forEach { (key, n) ->
                if (key.isNotEmpty() && n > 0) scores[key] = (scores[key] ?: 0.0) + min(SEARCH_PICK_CAP, W_SEARCH_PICK * n)
            }
            // "Not interested" lowers the artist; turned down three times, the artist is avoided
            val turnedDown = NotInterested.countsByArtist(extra.notInterestedKeys)
            turnedDown.forEach { (key, n) -> scores[key] = (scores[key] ?: 0.0) + W_NOT_INTERESTED * n }
            val avoidArtists = NotInterested.avoidedArtists(extra.notInterestedKeys)
            // The taste picker: strong on day one, fading as real listening grows
            val fade = max(CHOSEN_MIN_FADE, 1.0 - signals / CHOSEN_FADE_SIGNALS)
            extra.chosenArtists.forEach { addArtist(it, W_CHOSEN_ARTIST * fade) }

            val avoid = songs.filter { (_, s) -> s.completed == 0 && s.skips >= 2 }.keys

            // Categories: clear guesses first, then each artist's usual category fills in unclear songs
            val guesses = songs.mapValues { (_, s) -> SongCategories.classify(s.title, s.artist) }
            val artistVotes = HashMap<String, HashMap<SongCategory, Double>>()
            songs.forEach { (key, s) ->
                val g = guesses.getValue(key)
                if (!g.strong || s.score <= 0) return@forEach
                val votes = artistVotes.getOrPut(RecKeys.primaryArtistKey(s.artist)) { HashMap() }
                votes[g.category] = (votes[g.category] ?: 0.0) + s.score
            }
            val artistCategories = artistVotes.mapValues { (_, v) -> v.maxBy { it.value }.key }
            fun categoryOf(key: String, s: SongAcc): SongCategory {
                val g = guesses.getValue(key)
                return if (g.strong) g.category else artistCategories[RecKeys.primaryArtistKey(s.artist)] ?: g.category
            }
            val categoryWeights = HashMap<SongCategory, Double>()
            songs.forEach { (key, s) ->
                if (s.score <= 0 || key in avoid) return@forEach
                val c = categoryOf(key, s)
                // Unclear songs with no known artist count half
                val w = if (guesses.getValue(key).strong || RecKeys.primaryArtistKey(s.artist) in artistCategories) s.score else s.score * 0.5
                categoryWeights[c] = (categoryWeights[c] ?: 0.0) + w
            }
            extra.chosenLanguages.forEach { c -> categoryWeights[c] = (categoryWeights[c] ?: 0.0) + W_CHOSEN_LANGUAGE * fade }

            fun seedOf(key: String, s: SongAcc) =
                Seed(key, s.title, s.artist, s.videoId, s.durationMs, s.score, categoryOf(key, s), s.lastHeardAt)

            val ranked = songs.entries.filter { it.value.score > 0.0 && it.key !in avoid }.sortedByDescending { it.value.score }
            val seeds = mutableListOf<Seed>()
            val seedArtists = HashSet<String>()
            val pool = mutableListOf<Seed>()
            val poolArtists = HashMap<String, Int>()
            for ((key, s) in ranked) {
                val artistKey = RecKeys.primaryArtistKey(s.artist)
                if (seeds.size < MAX_SEEDS && seedArtists.add(artistKey)) seeds += seedOf(key, s)
                val n = poolArtists[artistKey] ?: 0
                if (pool.size < MAX_POOL_SEEDS && n < 2) {
                    poolArtists[artistKey] = n + 1
                    pool += seedOf(key, s)
                }
            }
            val recent = ranked.filter { it.value.lastHeardAt > 0 }
                .sortedByDescending { it.value.lastHeardAt }
                .take(MAX_RECENT_SEEDS)
                .map { (key, s) -> seedOf(key, s) }

            val liked = likedSongs.entries.filter { it.key !in avoid }
                .sortedByDescending { it.value.score }
                .take(MAX_RECENT_SEEDS)
                .map { (key, s) -> seedOf(key, s) }

            return TasteProfile(
                artistScores = scores, artistNames = names, seeds = seeds, avoidSongKeys = avoid, signalCount = signals,
                seedPool = pool, recentSeeds = recent, playedSongKeys = played, playedVideoIds = playedVideos,
                playedTitleKeys = playedTitles,
                categoryWeights = categoryWeights, artistCategories = artistCategories,
                likedSeeds = liked, avoidArtists = avoidArtists,
                chosenLanguages = extra.chosenLanguages, hasExplicitTaste = !extra.isEmpty
            )
        }
    }
}

/**
 * "Not interested", the same everywhere songs are suggested (Explore rows, radio, similar songs, the
 * feed, category chips): that song never again, and an artist turned down [AVOID_AFTER] times not at all.
 */
object NotInterested {
    const val AVOID_AFTER = 3

    /** Artist key → how many of their songs were turned down. Keys are [RecKeys.songKey]s ("title|artist"). */
    fun countsByArtist(keys: Set<String>): Map<String, Int> =
        keys.mapNotNull { it.substringAfter('|', "").takeIf { a -> a.isNotEmpty() } }.groupingBy { it }.eachCount()

    fun avoidedArtists(keys: Set<String>): Set<String> =
        countsByArtist(keys).filterValues { it >= AVOID_AFTER }.keys

    /** True when this song must not be suggested ([avoided] from [avoidedArtists], computed once per list). */
    fun blocks(title: String, artist: String, keys: Set<String>, avoided: Set<String>): Boolean =
        RecKeys.songKey(title, artist) in keys || (avoided.isNotEmpty() && RecKeys.artistKeys(artist).any { it in avoided })
}

/** A song suggested by one source (a seed's radio or a favourite artist's top songs). */
@Serializable
data class RecCandidate(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val durationMs: Long = 0L,
    /** "radio" or "artist". */
    val origin: String,
    /** Seed song key (radio) or "artist:<key>" (artist top songs). */
    val sourceKey: String,
    /** Position in the source list (0 = most related). */
    val rank: Int,
    /** [SongCategory] name, decided when fetched (null in caches from before 2.1). */
    val category: String? = null,
    /** Quality signals (2.4; defaults for older caches): official audio / catalog song, verified channel, views. */
    val official: Boolean = false,
    val verified: Boolean = false,
    val viewCount: Long = -1L,
    /** Upload time (epoch ms), 0 when unknown; "New songs for you" uses it. */
    val uploadedAt: Long = 0L
) {
    companion object {
        const val RADIO = "radio"
        const val ARTIST = "artist"
        const val CATEGORY = "category"
        /** A search for one of the genres picked in the taste picker. */
        const val GENRE = "genre"
        /** A favourite artist's recent uploads ("New songs for you"). */
        const val NEW = "new"
        fun artistSourceKey(artist: String) = "artist:" + RecKeys.primaryArtistKey(artist)
        fun categorySourceKey(category: SongCategory, query: String) = "cat:${category.name}:$query"
        fun genreSourceKey(genre: ExploreCategory, query: String) = "genre:${genre.name}:$query"
        fun genrePrefix(genre: ExploreCategory) = "genre:${genre.name}:"
        fun newSourceKey(artist: String) = "new:" + RecKeys.primaryArtistKey(artist)
        const val NEW_PREFIX = "new:"
    }
}

/**
 * Which songs Explore builds from this time: the song playing now, the one before it, the
 * favourite, and a couple per category. [round] moves through the user's songs on every refresh.
 */
data class SeedPlan(
    val nowPlaying: Seed?,
    val previous: Seed?,
    val favourite: Seed?,
    val byCategory: Map<SongCategory, List<Seed>>,
    /** A liked song (a different one each refresh): "Because you liked …". */
    val liked: Seed? = null
) {
    val all: List<Seed> = (listOfNotNull(nowPlaying, previous, liked, favourite) + byCategory.values.flatten()).distinctBy { it.songKey }

    companion object {
        const val PER_CATEGORY = 2

        fun of(profile: TasteProfile, nowPlaying: Seed?, round: Int): SeedPlan {
            val previous = profile.recentSeeds.firstOrNull { it.songKey != nowPlaying?.songKey }
            val favourite = profile.seeds.firstOrNull { it.songKey != nowPlaying?.songKey && it.songKey != previous?.songKey }
            val liked = profile.likedSeeds.filter { it.songKey != nowPlaying?.songKey && it.songKey != previous?.songKey && it.songKey != favourite?.songKey }
                .let { l -> if (l.isEmpty()) null else l[round.mod(l.size)] }
            val taken = setOfNotNull(nowPlaying?.songKey, previous?.songKey, favourite?.songKey, liked?.songKey)
            val byCategory = profile.categories.associateWith { cat ->
                val pool = profile.seedPool.filter { it.category == cat && it.songKey !in taken }
                if (pool.isEmpty()) emptyList()
                else List(minOf(PER_CATEGORY, pool.size)) { i -> pool[(round * PER_CATEGORY + i).mod(pool.size)] }.distinctBy { it.songKey }
            }
            return SeedPlan(nowPlaying, previous, favourite, byCategory, liked)
        }
    }
}

data class ScoredRec(
    val candidate: RecCandidate,
    val songKey: String,
    val score: Double,
    val sourceKeys: Set<String>,
    val category: SongCategory = SongCategory.OTHER
)

/** [badge]: short label on every card of the row ("Hindi", "Similar" …). */
data class RecRow(val id: String, val title: String, val subtitle: String, val items: List<ScoredRec>, val badge: String = "")

object RecommendationRanker {
    const val W_SEED = 0.40
    const val W_AFFINITY = 0.35
    /** How trustworthy the upload looks (official audio, label channel, views): keeps random uploads down. */
    const val W_QUALITY = 0.15
    const val W_NOVELTY = 0.10
    /** New artists only get the novelty bonus when their upload looks legitimate. */
    const val NOVELTY_MIN_QUALITY = 0.5
    /** Generic category searches ("latest hindi songs") fill gaps; songs related to what you play come first. */
    const val CATEGORY_STRENGTH = 0.3
    /** Songs whose language can't be told sink a little instead of disappearing. */
    const val UNKNOWN_LANGUAGE_PENALTY = 0.15
    private const val RANK_SPAN = 25.0

    /**
     * Merges duplicates across sources, drops what the user already has / dislikes, and scores:
     * 0.45 × relevance to the seeds + 0.35 × artist affinity + 0.20 × novelty.
     */
    fun score(
        candidates: List<RecCandidate>,
        profile: TasteProfile,
        excludeSongKeys: Set<String>,
        excludeVideoIds: Set<String>,
        /** Songs already shown before the last refresh: they sink to the end of their rows. */
        shownBefore: Set<String> = emptySet(),
        /** Source key → category, for candidates cached without one. */
        sourceCategories: Map<String, SongCategory> = emptyMap(),
        /** Languages songs must be in ([LanguageRule]); empty = no rule. */
        allowed: Set<TasteLanguage> = emptySet(),
        /** Seed song key → its language: songs like the one playing may share its language even if not picked. */
        seedLanguages: Map<String, TasteLanguage> = emptyMap()
    ): List<ScoredRec> {
        val seedWeight = (profile.seedPool + profile.seeds + profile.recentSeeds + profile.likedSeeds).associate { it.songKey to it.weight }
        val maxSeedWeight = seedWeight.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        return candidates
            .filter { it.videoId !in excludeVideoIds && it.videoId !in profile.playedVideoIds }
            // Re-uploads, karaoke, loops, compilations, reactions…: never recommended
            .filterNot { SongQuality.isJunk(it) }
            .groupBy { RecKeys.songKey(it.title, it.artist) }
            .filterKeys { it !in excludeSongKeys && it !in profile.avoidSongKeys && it !in profile.playedSongKeys }
            // Heard it already, maybe from another uploader
            .filterValues { g -> SongVariants.songKeys(g.first().title, g.first().artist).none { it in profile.playedTitleKeys } }
            .mapNotNull { (key, group) ->
                val best = group.minBy { it.rank }
                val affinity = profile.affinity(best.artist)
                if (affinity <= -0.5) return@mapNotNull null // an artist the user keeps skipping
                if (RecKeys.artistKeys(best.artist).any { it in profile.avoidArtists }) return@mapNotNull null
                // Its own clear signs first; the category it was fetched for only when it can't be told
                val stored = group.firstNotNullOfOrNull { c -> c.category?.let { runCatching { SongCategory.valueOf(it) }.getOrNull() } }
                val category = SongCategories.resolve(
                    best.title, best.artist,
                    stored ?: sourceCategories[best.sourceKey] ?: profile.categoryOfArtist(best.artist)
                )
                // Only songs in your languages (songs like the one playing may share its language).
                // A song whose language can't be told at all stays, a little lower.
                val language = TasteLanguage.of(category)
                if (allowed.isNotEmpty() && language != null) {
                    val here = allowed + group.mapNotNull { seedLanguages[it.sourceKey] }
                    if (language !in here) return@mapNotNull null
                }
                val unknownLanguage = if (allowed.isNotEmpty() && language == null) UNKNOWN_LANGUAGE_PENALTY else 0.0
                val relevance = group.maxOf { c ->
                    val position = (1.0 - c.rank / RANK_SPAN).coerceAtLeast(0.05)
                    val strength = when (c.origin) {
                        RecCandidate.RADIO -> (seedWeight[c.sourceKey] ?: 0.0) / maxSeedWeight
                        RecCandidate.CATEGORY -> CATEGORY_STRENGTH * profile.categoryShare(category)
                        RecCandidate.GENRE -> 0.6
                        RecCandidate.NEW -> 0.5 + 0.5 * profile.affinity(c.artist).coerceAtLeast(0.0)
                        else -> profile.affinity(c.artist).coerceAtLeast(0.0)
                    }
                    position * (0.5 + 0.5 * strength)
                }
                val agreement = 0.15 * (group.map { it.sourceKey }.distinct().size - 1).coerceAtMost(2)
                val quality = group.maxOf { SongQuality.qualityOf(it) }
                // A new artist is only a plus when the upload looks legitimate (no random channels)
                val novelty = when {
                    profile.knowsArtist(best.artist) -> 0.3
                    quality >= NOVELTY_MIN_QUALITY -> 1.0
                    else -> 0.0
                }
                val seen = if (key in shownBefore) SHOWN_PENALTY else 0.0
                val score = W_SEED * min(1.0, relevance + agreement) + W_AFFINITY * affinity +
                    W_QUALITY * quality + W_NOVELTY * novelty - seen - unknownLanguage
                ScoredRec(best, key, score, group.map { it.sourceKey }.toSet(), category)
            }
            .sortedByDescending { it.score }
            // One upload per song: "Kesariya" by "Arijit Singh" and by "Pritam, Arijit Singh" is one song
            .let { list ->
                val seen = HashSet<String>()
                list.filter { r -> val keys = SongVariants.songKeys(r.candidate.title, r.candidate.artist); keys.none { it in seen }.also { seen += keys } }
            }
    }

    /** Keeps order, at most [perArtist] songs per main artist, at most [limit] songs. */
    fun diversify(items: List<ScoredRec>, perArtist: Int, limit: Int): List<ScoredRec> {
        val counts = HashMap<String, Int>()
        val out = ArrayList<ScoredRec>(limit)
        for (item in items) {
            if (out.size >= limit) break
            val artist = RecKeys.primaryArtistKey(item.candidate.artist)
            val n = counts[artist] ?: 0
            if (n >= perArtist) continue
            counts[artist] = n + 1
            out += item
        }
        return out
    }

    /**
     * Explore's personalised rows, best first. Every row stays inside one category (Hindi, English,
     * Phonk …) and a song appears in only one row. Rows with fewer than [MIN_ROW] songs are dropped.
     */
    fun buildRows(scored: List<ScoredRec>, profile: TasteProfile, plan: SeedPlan = SeedPlan.of(profile, null, 0)): List<RecRow> {
        val rows = mutableListOf<RecRow>()
        val used = HashSet<String>()
        // The same song from two uploaders has two song keys but one title key
        val usedTitles = HashSet<String>()

        fun add(id: String, title: String, subtitle: String, badge: String, items: List<ScoredRec>, perArtist: Int, limit: Int) {
            val seenTitles = HashSet<String>()
            val fresh = items.filter { r ->
                val keys = SongVariants.songKeys(r.candidate.title, r.candidate.artist)
                r.songKey !in used && keys.none { it in usedTitles || it in seenTitles } && seenTitles.addAll(keys).let { true }
            }
            val picked = diversify(fresh, perArtist, limit)
            if (picked.size < MIN_ROW) return
            used += picked.map { it.songKey }
            picked.forEach { usedTitles += SongVariants.songKeys(it.candidate.title, it.candidate.artist) }
            rows += RecRow(id, title, subtitle, picked, badge)
        }

        fun seedRow(seed: Seed?, id: String, title: String, badge: String) {
            seed ?: return
            add(
                id = "${id}_${seed.songKey}", title = "$title ${seed.title}", subtitle = "${seed.category.label}  •  ${seed.artist}",
                badge = badge,
                items = scored.filter { seed.songKey in it.sourceKeys && it.category == seed.category },
                perArtist = 3, limit = 25
            )
        }

        // 1. What's playing now, the song before it, and a liked song
        seedRow(plan.nowPlaying, "now", "Because you're listening to", "Similar")
        seedRow(plan.previous, "because", "Because you played", "Radio")
        seedRow(plan.liked, "liked", "Because you liked", "Liked")

        // 1b. Your favourite artists' latest songs, newest first
        add(
            id = NEW_FOR_YOU_ROW, title = "New songs for you", subtitle = "Latest from the artists you love", badge = "New",
            items = scored.filter { r -> r.sourceKeys.any { it.startsWith(RecCandidate.NEW_PREFIX) } }
                .sortedByDescending { it.candidate.uploadedAt },
            perArtist = 2, limit = 20
        )

        // 2. One row per category the user listens to
        profile.categories.forEach { cat ->
            add(
                id = "cat_${cat.name}", title = "${cat.label} for you", subtitle = "New ${cat.label} songs picked from what you play",
                badge = cat.label, items = scored.filter { it.category == cat }, perArtist = 2, limit = 30
            )
        }

        // 3. The favourite song, and the other seeds of each category
        seedRow(plan.favourite, "most", "Because you love", "Favourite")
        plan.byCategory.values.flatten().forEach { seed ->
            if (seed.songKey != plan.favourite?.songKey) seedRow(seed, "seed", "Because you like", seed.category.label)
        }

        // 4. Favourite artists
        profile.topArtists.take(3).forEach { artist ->
            val source = RecCandidate.artistSourceKey(artist)
            add("more_$source", "More from $artist", "Songs you haven't heard yet", "Top song",
                scored.filter { source in it.sourceKeys }, perArtist = 25, limit = 25)
        }

        // 5. New artists, and whatever is left, still one category per row
        profile.categories.take(2).forEach { cat ->
            add("discover_${cat.name}", "New ${cat.label} artists", "Artists you haven't played yet", "New artist",
                scored.filter { it.category == cat && !profile.knowsArtist(it.candidate.artist) }, perArtist = 1, limit = 25)
        }
        profile.categories.forEach { cat ->
            add("more_cat_${cat.name}", "More ${cat.label}", "Keep exploring ${cat.label}", cat.label,
                scored.filter { it.category == cat }, perArtist = 2, limit = 30)
        }
        return rows
    }

    const val MIN_ROW = 3
    const val NEW_FOR_YOU_ROW = "new_for_you"
    const val SHOWN_PENALTY = 1.0
}
