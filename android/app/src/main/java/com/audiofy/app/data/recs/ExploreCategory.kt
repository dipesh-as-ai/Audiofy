package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.finder.VersionMatcher
import com.audiofy.app.playback.RadioCandidate

/**
 * Explore's category chips: genres and moods (Pop, Hip-Hop, Workout…) plus the languages
 * Explore already understands (Bollywood = [SongCategory.HINDI] …). [FOR_YOU] is the personalised page.
 */
enum class ExploreCategory(
    val label: String,
    val songQueries: List<String>,
    val playlistQueries: List<String>,
    /** The language category this chip is, if it is one (its songs then stay in that language). */
    val language: SongCategory? = null
) {
    FOR_YOU("For you", emptyList(), emptyList()),
    POP("Pop", listOf("pop hits", "new pop songs", "top pop songs"), listOf("pop hits playlist", "pop mix")),
    HIP_HOP("Hip-Hop", listOf("hip hop hits", "rap songs", "new rap songs"), listOf("hip hop playlist", "rap hits playlist")),
    BOLLYWOOD("Bollywood", SongCategory.HINDI.searches.take(3), listOf("bollywood hits playlist", "hindi romantic songs playlist"), SongCategory.HINDI),
    PUNJABI("Punjabi", SongCategory.PUNJABI.searches.take(3), listOf("punjabi hits playlist", "punjabi party playlist"), SongCategory.PUNJABI),
    LOFI("Lo-fi", listOf("lofi hip hop", "lofi beats", "chill lofi songs"), listOf("lofi beats playlist", "lofi study playlist")),
    CHILL("Chill", listOf("chill songs", "chill vibes", "relaxing songs"), listOf("chill vibes playlist", "chill hits playlist")),
    WORKOUT("Workout", listOf("workout songs", "gym motivation songs", "running songs"), listOf("workout playlist", "gym playlist")),
    PARTY("Party", listOf("party songs", "dance hits", "club hits"), listOf("party hits playlist", "dance party playlist")),
    ROMANCE("Romance", listOf("love songs", "romantic songs", "slow love songs"), listOf("romantic songs playlist", "love songs playlist")),
    SAD("Sad", listOf("sad songs", "heartbreak songs", "emotional songs"), listOf("sad songs playlist", "heartbreak playlist")),
    FOCUS("Focus", listOf("focus music", "study music", "instrumental focus"), listOf("focus playlist", "study playlist")),
    PHONK("Phonk", SongCategory.PHONK.searches.take(3), listOf("phonk playlist", "drift phonk playlist"), SongCategory.PHONK),
    KPOP("K-Pop", SongCategory.KPOP.searches.take(3), listOf("kpop hits playlist", "kpop playlist"), SongCategory.KPOP),
    EDM("EDM", listOf("edm hits", "electronic dance music", "house music hits"), listOf("edm hits playlist", "edm festival playlist")),
    ROCK("Rock", listOf("rock hits", "alternative rock songs", "classic rock songs"), listOf("rock hits playlist", "rock classics playlist"));

    companion object {
        /**
         * Chips in order: For you, then what you picked in the taste picker, then the languages you
         * listen to (most first), then the rest in their usual order.
         */
        fun ordered(listened: List<SongCategory>, chosen: List<ExploreCategory> = emptyList()): List<ExploreCategory> {
            val rest = entries.filter { it != FOR_YOU }
            val picked = chosen.filter { it != FOR_YOU }.distinct()
            val yours = listened.mapNotNull { lang -> rest.firstOrNull { it.language == lang } }.filter { it !in picked }
            return listOf(FOR_YOU) + picked + yours + rest.filter { it !in picked && it !in yours }
        }
    }
}

/** Which search results make a category's song list (pure, unit-tested). */
object CategoryPicker {
    private const val PER_ARTIST = 2
    private const val FAVOURITE_BOOST = 6

    /**
     * Takes the searches' results in turns (so one search can't fill the list), drops re-uploads and
     * repeats of a song, keeps [PER_ARTIST] songs per artist, then nudges your favourite artists up.
     */
    fun pick(
        category: ExploreCategory,
        resultsPerQuery: List<List<RadioCandidate>>,
        notInterested: Set<String>,
        favouriteArtists: List<String>,
        max: Int,
        /** Songs you have or played lately: a chip shows songs new to you. */
        skip: OwnedSongs = OwnedSongs(emptySet(), emptySet())
    ): List<RadioCandidate> {
        val avoided = NotInterested.avoidedArtists(notInterested)
        val favourites = favouriteArtists.mapTo(HashSet()) { RecKeys.primaryArtistKey(it) }
        val seenVideos = HashSet<String>()
        val seenTitles = HashSet<String>()
        val perArtist = HashMap<String, Int>()
        val out = ArrayList<RadioCandidate>()
        val longest = resultsPerQuery.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) {
            for (list in resultsPerQuery) {
                val c = list.getOrNull(i) ?: continue
                if (!keep(category, c)) continue
                if (NotInterested.blocks(c.title, c.artist, notInterested, avoided)) continue
                if (c.videoId in skip.videoIds || RecKeys.songKey(c.title, c.artist) in skip.songKeys) continue
                val titles = SongVariants.songKeys(c.title, c.artist)
                if (c.videoId in seenVideos || titles.any { it in seenTitles }) continue
                if (category.language != null && SongCategories.resolve(c.title, c.artist, category.language) != category.language) continue
                val artist = RecKeys.primaryArtistKey(c.artist)
                val n = perArtist[artist] ?: 0
                if (n >= PER_ARTIST) continue
                perArtist[artist] = n + 1
                seenVideos += c.videoId
                seenTitles += titles
                out += c
            }
        }
        return out.withIndex()
            .sortedBy { (i, c) -> i - if (RecKeys.primaryArtistKey(c.artist) in favourites) FAVOURITE_BOOST else 0 }
            .map { it.value }
            .take(max)
    }

    /**
     * No junk (re-uploads, karaoke, loops, compilations…). The Lo-fi chip keeps lo-fi takes but still not
     * slowed / reverb / sped-up ones; Lo-fi and Focus keep instrumentals.
     */
    private fun keep(category: ExploreCategory, c: RadioCandidate): Boolean {
        val instrumentalOk = category == ExploreCategory.LOFI || category == ExploreCategory.FOCUS
        if (SongVariants.isUploaderChannel(c.artist)) return false
        if (category == ExploreCategory.LOFI) {
            return !SongQuality.isJunk(c, allowVersions = true, allowInstrumental = true) &&
                VersionMatcher.tags(c.title).none { it in SongVariants.SPEED_VARIANTS }
        }
        return !SongQuality.isJunk(c, allowInstrumental = instrumentalOk)
    }
}
