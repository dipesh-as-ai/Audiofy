package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.playback.RadioCandidate

/** What the player shows under the lyrics for the song that is playing. */
data class NowPlayingRecs(
    /** Track id the lists were built for (null = nothing playing). */
    val seedId: String? = null,
    val seedTitle: String = "",
    /** The same song in other versions: original, slowed, sped up, remix, live… */
    val versions: List<ExploreTrackHighlight> = emptyList(),
    /** Different songs that sound alike; never re-uploads of a song. */
    val similar: List<ExploreTrackHighlight> = emptyList(),
    val isLoading: Boolean = false
)

/** The playing song as the picker sees it. */
data class RecSeed(val videoId: String?, val title: String, val artist: String)

/**
 * Splits suggestions for the playing song into "Other versions" and "Similar songs" (pure, unit-tested).
 *
 * Similar songs drop every version of the playing song and every slowed / reverb / sped-up re-upload,
 * then keep one upload per song and at most [PER_ARTIST] songs per artist. Other versions keep only
 * uploads of the playing song by its artist (or re-uploads of it), one or two per version label.
 */
object NowPlayingRecsPicker {
    const val MAX_SIMILAR = 15
    const val MAX_VERSIONS = 10
    private const val PER_ARTIST = 2
    private const val PER_LABEL = 2

    data class Version(val candidate: RadioCandidate, val label: String)

    fun similar(
        seed: RecSeed,
        candidates: List<RadioCandidate>,
        notInterested: Set<String> = emptySet(),
        max: Int = MAX_SIMILAR,
        /** Your picked languages; the playing song's language is always allowed too. Empty = any language. */
        selected: Set<TasteLanguage> = emptySet()
    ): List<RadioCandidate> {
        val seedCategory = SongCategories.classify(seed.title, seed.artist).category.takeIf { it != SongCategory.OTHER }
        val allowed = if (selected.isEmpty() && seedCategory == null) emptySet()
            else LanguageRule.allowed(selected, TasteLanguage.of(seedCategory))
        val avoided = NotInterested.avoidedArtists(notInterested)
        val seenKeys = HashSet(SongVariants.titleKeys(seed.title))
        val seenVideos = HashSet<String>().apply { seed.videoId?.let(::add) }
        val perArtist = HashMap<String, Int>()
        val out = ArrayList<RadioCandidate>(max)
        for (c in candidates) {
            if (out.size >= max) break
            if (c.videoId in seenVideos) continue
            if (SongQuality.isJunk(c)) continue
            if (NotInterested.blocks(c.title, c.artist, notInterested, avoided)) continue
            // In your languages or the playing song's (songs that can't be told take the playing song's)
            if (!LanguageRule.keep(c.title, c.artist, seedCategory, allowed)) continue
            val keys = SongVariants.titleKeys(c.title)
            if (keys.any { it in seenKeys }) continue
            val artist = RecKeys.primaryArtistKey(c.artist)
            val n = perArtist[artist] ?: 0
            if (n >= PER_ARTIST) continue
            perArtist[artist] = n + 1
            seenKeys += keys
            seenVideos += c.videoId
            out += c
        }
        return out
    }

    fun versions(
        seed: RecSeed,
        candidates: List<RadioCandidate>,
        notInterested: Set<String> = emptySet(),
        max: Int = MAX_VERSIONS
    ): List<Version> {
        val avoided = NotInterested.avoidedArtists(notInterested)
        val seedKeys = SongVariants.titleKeys(seed.title)
        if (seedKeys.isEmpty()) return emptyList()
        val seedLabel = SongVariants.versionLabel(seed.title)
        // A re-upload channel says nothing about who sings it, so any artist may be the original
        val seedArtists = if (SongVariants.isUploaderChannel(seed.artist)) emptyList() else RecKeys.artistKeys(seed.artist)
        val seenVideos = HashSet<String>().apply { seed.videoId?.let(::add) }
        val perLabel = HashMap<String, Int>()
        val out = ArrayList<Version>()
        for (c in candidates) {
            if (c.videoId in seenVideos) continue
            if (SongVariants.titleKeys(c.title).none { it in seedKeys }) continue
            // Versions are welcome here (covers, live, slowed…), junk still isn't (karaoke, loops, reactions…)
            if (SongQuality.isJunk(c, allowVersions = true, allowInstrumental = true)) continue
            if (NotInterested.blocks(c.title, c.artist, notInterested, avoided)) continue
            val label = SongVariants.versionLabel(c.title)
            if (label == seedLabel) continue // another upload of what's already playing
            // Another artist's song with the same name is a different song, not a version
            val hay = TextMatch.normalize(c.artist + " " + c.title)
            val artistOk = seedArtists.isEmpty() || seedArtists.any { it in hay } || SongVariants.isReupload(c.title, c.artist)
            if (!artistOk) continue
            val n = perLabel[label] ?: 0
            if (n >= PER_LABEL) continue
            perLabel[label] = n + 1
            seenVideos += c.videoId
            out += Version(c, label)
        }
        // The original first (it's what you most likely want when a re-upload is playing)
        return out.sortedBy { if (it.label == SongVariants.ORIGINAL) 0 else 1 }.take(max)
    }

    /** A suggestion as a player card: tapping streams the exact video. */
    fun toHighlight(c: RadioCandidate, badge: String): ExploreTrackHighlight = ExploreTrackHighlight(
        id = "yt_${c.videoId}",
        title = c.title,
        artist = c.artist,
        badgeLabel = badge,
        subtitle = c.artist,
        coverUrl = c.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${c.videoId}/hqdefault.jpg" },
        durationMs = c.durationMs,
        sourceUrl = "https://www.youtube.com/watch?v=${c.videoId}"
    )
}
