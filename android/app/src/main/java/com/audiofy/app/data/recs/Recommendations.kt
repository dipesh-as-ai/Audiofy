package com.audiofy.app.data.recs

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
    val weight: Double
)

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
    val signalCount: Int
) {
    private val maxScore = artistScores.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0

    val isColdStart: Boolean get() = signalCount < COLD_START_SIGNALS || seeds.isEmpty()

    /** Display names of the favourite artists, best first. */
    val topArtists: List<String> =
        artistScores.entries.filter { it.value > 0 }.sortedByDescending { it.value }.mapNotNull { artistNames[it.key] }

    /** In [-1, 1]: how much the user likes this (possibly multi-) artist. */
    fun affinity(artist: String): Double =
        RecKeys.artistKeys(artist).maxOfOrNull { (artistScores[it] ?: 0.0) / maxScore }?.coerceIn(-1.0, 1.0) ?: 0.0

    fun knowsArtist(artist: String): Boolean = RecKeys.artistKeys(artist).any { (artistScores[it] ?: 0.0) > 0.0 }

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
        private const val LOCAL_CAP_PER_ARTIST = 1.0
        private const val MAX_SEEDS = 5

        fun decay(atMs: Long, nowMs: Long): Double {
            val days = max(0.0, (nowMs - atMs) / DAY_MS)
            return 0.5.pow(days / HALF_LIFE_DAYS)
        }

        fun build(
            events: List<ListenEventEntity>,
            library: List<TrackEntity>,
            userPlaylistTrackIds: Collection<String>,
            nowMs: Long
        ): TasteProfile {
            val scores = HashMap<String, Double>()
            val names = HashMap<String, String>()
            val localByArtist = HashMap<String, Double>()

            class SongAcc(val title: String, val artist: String, var videoId: String?, val durationMs: Long) {
                var score = 0.0
                var completed = 0
                var skips = 0
                var lastSkipAt = 0L
            }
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
            // Newest first so display names and video ids come from the latest listen
            for (e in events.sortedByDescending { it.startedAt }) {
                val w = when {
                    e.completed -> W_COMPLETED
                    e.skipped -> W_SKIP
                    else -> W_PARTIAL
                } * decay(e.startedAt, nowMs)
                addArtist(e.artist, w)
                val s = song(e.title, e.artist, e.videoId, e.durationMs)
                s.score += w
                if (e.completed) s.completed++
                if (e.skipped) {
                    s.skips++
                    s.lastSkipAt = max(s.lastSkipAt, e.startedAt)
                }
                if (!e.skipped) signals++
            }

            val inUserPlaylists = userPlaylistTrackIds.toHashSet()
            for (t in library) {
                val downloaded = t.source != TrackSource.LOCAL_STORAGE
                if (downloaded) {
                    val w = W_DOWNLOADED * decay(t.dateAdded, nowMs)
                    addArtist(t.artist, w)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += w
                    signals++
                } else {
                    val key = RecKeys.primaryArtistKey(t.artist)
                    if (key.isNotEmpty()) localByArtist[key] = min(LOCAL_CAP_PER_ARTIST, (localByArtist[key] ?: 0.0) + W_LOCAL_FILE)
                }
                if (t.playCount > 0) {
                    // Plays from before listening history existed (and on-device plays) still count
                    val w = W_LEGACY_PLAY * min(t.playCount, 10L) * decay(t.lastPlayedAt, nowMs)
                    addArtist(t.artist, w)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += w
                    signals += min(t.playCount, 3L).toInt()
                }
                if (t.trackId in inUserPlaylists) {
                    addArtist(t.artist, W_IN_USER_PLAYLIST)
                    song(t.title, t.artist, ListenRules.videoIdFor(t.trackId, t.sourceUrl), t.durationMs).score += W_IN_USER_PLAYLIST
                }
            }
            localByArtist.forEach { (k, v) -> scores[k] = (scores[k] ?: 0.0) + v }

            val avoid = songs.filter { (_, s) -> s.completed == 0 && s.skips >= 2 }.keys

            val seeds = mutableListOf<Seed>()
            val seedArtists = HashSet<String>()
            for ((key, s) in songs.entries.sortedByDescending { it.value.score }) {
                if (seeds.size >= MAX_SEEDS) break
                if (s.score <= 0.0 || key in avoid) continue
                val artistKey = RecKeys.primaryArtistKey(s.artist)
                if (!seedArtists.add(artistKey)) continue
                seeds += Seed(key, s.title, s.artist, s.videoId, s.durationMs, s.score)
            }

            return TasteProfile(scores, names, seeds, avoid, signals)
        }
    }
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
    val rank: Int
) {
    companion object {
        const val RADIO = "radio"
        const val ARTIST = "artist"
        fun artistSourceKey(artist: String) = "artist:" + RecKeys.primaryArtistKey(artist)
    }
}

data class ScoredRec(
    val candidate: RecCandidate,
    val songKey: String,
    val score: Double,
    val sourceKeys: Set<String>
)

data class RecRow(val id: String, val title: String, val subtitle: String, val items: List<ScoredRec>)

object RecommendationRanker {
    const val W_SEED = 0.45
    const val W_AFFINITY = 0.35
    const val W_NOVELTY = 0.20
    private const val RANK_SPAN = 25.0

    /**
     * Merges duplicates across sources, drops what the user already has / dislikes, and scores:
     * 0.45 × relevance to the seeds + 0.35 × artist affinity + 0.20 × novelty.
     */
    fun score(
        candidates: List<RecCandidate>,
        profile: TasteProfile,
        excludeSongKeys: Set<String>,
        excludeVideoIds: Set<String>
    ): List<ScoredRec> {
        val seedWeight = profile.seeds.associate { it.songKey to it.weight }
        val maxSeedWeight = seedWeight.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        return candidates
            .filter { it.videoId !in excludeVideoIds }
            .groupBy { RecKeys.songKey(it.title, it.artist) }
            .filterKeys { it !in excludeSongKeys && it !in profile.avoidSongKeys }
            .mapNotNull { (key, group) ->
                val best = group.minBy { it.rank }
                val affinity = profile.affinity(best.artist)
                if (affinity <= -0.5) return@mapNotNull null // an artist the user keeps skipping
                val relevance = group.maxOf { c ->
                    val position = (1.0 - c.rank / RANK_SPAN).coerceAtLeast(0.05)
                    val strength = when (c.origin) {
                        RecCandidate.RADIO -> (seedWeight[c.sourceKey] ?: 0.0) / maxSeedWeight
                        else -> profile.affinity(c.artist).coerceAtLeast(0.0)
                    }
                    position * (0.5 + 0.5 * strength)
                }
                val agreement = 0.15 * (group.map { it.sourceKey }.distinct().size - 1).coerceAtMost(2)
                val novelty = if (profile.knowsArtist(best.artist)) 0.3 else 1.0
                val score = W_SEED * min(1.0, relevance + agreement) + W_AFFINITY * affinity + W_NOVELTY * novelty
                ScoredRec(best, key, score, group.map { it.sourceKey }.toSet())
            }
            .sortedByDescending { it.score }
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

    /** Explore's personalised rows, best first. Rows with fewer than [MIN_ROW] songs are dropped. */
    fun buildRows(scored: List<ScoredRec>, profile: TasteProfile): List<RecRow> {
        val rows = mutableListOf<RecRow>()
        val madeForYou = diversify(scored, perArtist = 2, limit = 20)
        if (madeForYou.size >= MIN_ROW) {
            rows += RecRow("made_for_you", "Made for you", "A mix picked from what you play most", madeForYou)
        }
        val headline = madeForYou.take(6).map { it.songKey }.toSet()

        profile.seeds.take(2).forEach { seed ->
            val items = diversify(
                scored.filter { seed.songKey in it.sourceKeys && it.songKey !in headline },
                perArtist = 2, limit = 15
            )
            if (items.size >= MIN_ROW) {
                rows += RecRow("because_${seed.songKey}", "Because you played ${seed.title}", seed.artist, items)
            }
        }

        profile.topArtists.take(2).forEach { artist ->
            val source = RecCandidate.artistSourceKey(artist)
            val items = scored.filter { source in it.sourceKeys }.take(15)
            if (items.size >= MIN_ROW) rows += RecRow("more_$source", "More from $artist", "Songs you don't have yet", items)
        }

        val discover = diversify(scored.filter { !profile.knowsArtist(it.candidate.artist) }, perArtist = 1, limit = 15)
        if (discover.size >= MIN_ROW) {
            rows += RecRow("discover", "Discover new artists", "Artists you haven't played, close to your taste", discover)
        }
        return rows
    }

    const val MIN_ROW = 3
}
