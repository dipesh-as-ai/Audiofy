package com.audiofy.app.data.search

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.recs.SongCategories
import com.audiofy.app.data.recs.SongQuality

/** What search knows about you: favourite artists, whose songs you pick, what you own and searched. */
data class SearchProfile(
    /** Artist key → 0..1 (favourites from listening and likes). */
    val favouriteArtists: Map<String, Double> = emptyMap(),
    /** Artist key → times you picked their song from search results. */
    val pickedArtists: Map<String, Int> = emptyMap(),
    /** [RecKeys.songKey]s of songs in your library or liked. */
    val ownedSongKeys: Set<String> = emptySet(),
    /** Your recent searches, newest first. */
    val recentSearches: List<String> = emptyList(),
    /** Artist and song names in your library, for suggestions. */
    val libraryNames: List<String> = emptyList(),
    /** Languages you listen to or picked (Hindi, Punjabi …): results in them rank a little higher. */
    val languages: Set<com.audiofy.app.data.recs.SongCategory> = emptySet()
)

/**
 * Orders online search results for *you* (pure, unit-tested).
 *
 * 1. Relevance: every word typed must start a word of the title or artist ("peo" → "People");
 *    results matching none of it ("Insane" for "peo") sink, and are dropped once enough good ones exist.
 * 2. The completion YouTube Music (or your own history) suggests for a half-typed word gets a boost,
 *    so the popular song beats a title that just happens to contain the fragment.
 * 3. Your taste: favourite artists, artists you pick from results, songs you own, past searches.
 * 4. Slowed / reverb / sped-up re-uploads sink unless you asked for them.
 * YouTube's own order still counts, as a tie-breaker.
 */
object SearchRanker {
    private const val EXACT = 40
    private const val PREFIX = 25
    private const val INSIDE = 5
    /** A spelling variant ("pyar"/"pyaar", "kesaria"/"kesariya") or a one-letter typo ("arjit"). */
    private const val FUZZY = 20
    private const val MISS = -60
    private const val COMPLETION = 45
    private const val PARTIAL_COMPLETION = 15
    private const val POSITION_SPAN = 15
    private const val FAVOURITE = 20
    private const val PICKED_EACH = 4
    private const val PICKED_MAX = 5
    private const val OWNED = 15
    private const val PAST_SEARCH = 12
    private const val REUPLOAD = -30
    private const val JUNK = -40
    private const val SHORT = -40
    private const val YOUR_LANGUAGE = 8
    /** Irrelevant results are only dropped when at least this many relevant ones remain. */
    private const val MIN_GOOD = 5

    data class Scored(val item: OnlineSearchItem, val relevance: Int, val score: Int)

    fun rank(
        query: String,
        items: List<OnlineSearchItem>,
        profile: SearchProfile = SearchProfile(),
        completion: String? = null,
        penalizeReuploads: Boolean = true
    ): List<OnlineSearchItem> {
        val scored = items.distinctBy { it.id }.mapIndexed { i, item -> score(query, item, i, profile, completion, penalizeReuploads) }
        val good = scored.count { it.relevance > 0 }
        val kept = if (good >= MIN_GOOD) scored.filter { it.relevance > 0 } else scored
        return kept.sortedByDescending { it.score }.map { it.item }
    }

    fun score(
        query: String,
        item: OnlineSearchItem,
        position: Int,
        profile: SearchProfile,
        completion: String?,
        penalizeReuploads: Boolean
    ): Scored {
        val words = TextMatch.tokens(item.title) + TextMatch.tokens(item.subtitle)
        val squashed = TextMatch.normalize(item.title + " " + item.subtitle).replace(" ", "")
        val relevance = TextMatch.tokens(query).sumOf { matchScore(it, words, squashed) }

        var score = relevance + (POSITION_SPAN - position).coerceAtLeast(0)

        if (completion != null) {
            val wanted = TextMatch.tokens(completion)
            val hits = wanted.count { w -> words.any { it == w || it.startsWith(w) } }
            score += when {
                wanted.isNotEmpty() && hits == wanted.size -> COMPLETION
                wanted.isNotEmpty() && hits * 2 >= wanted.size -> PARTIAL_COMPLETION
                else -> 0
            }
        }

        val artistKeys = RecKeys.artistKeys(item.subtitle)
        score += ((artistKeys.maxOfOrNull { profile.favouriteArtists[it] ?: 0.0 } ?: 0.0) * FAVOURITE).toInt()
        score += (artistKeys.maxOfOrNull { profile.pickedArtists[it] ?: 0 } ?: 0).coerceAtMost(PICKED_MAX) * PICKED_EACH
        if (RecKeys.songKey(item.title, item.subtitle) in profile.ownedSongKeys) score += OWNED
        if (matchesPastSearch(query, words, profile.recentSearches)) score += PAST_SEARCH
        if (penalizeReuploads && !SongVariants.queryWantsVariant(query) && SongVariants.isReupload(item.title, item.subtitle)) {
            score += REUPLOAD
        }
        if (item.isShort) score += SHORT
        // Karaoke, loops, reactions, type beats…: sink unless that's what you typed
        if (!SongQuality.queryWantsJunk(query) &&
            SongQuality.junkReason(item.title, item.subtitle, item.durationMs, allowVersions = true) != null
        ) score += JUNK
        if (profile.languages.isNotEmpty()) {
            val guess = SongCategories.classify(item.title, item.subtitle)
            if (guess.strong && guess.category in profile.languages) score += YOUR_LANGUAGE
        }
        return Scored(item, relevance, score)
    }

    private fun matchScore(token: String, words: List<String>, squashed: String): Int = when {
        words.any { it == token } -> EXACT
        words.any { it.startsWith(token) } -> PREFIX
        squashed.contains(token) -> INSIDE
        words.any { fuzzyMatch(token, it) } -> FUZZY
        else -> MISS
    }

    /**
     * Hinglish spellings fold to one form (double vowels, w/v, z/j, ph/f, a trailing "a" or "h"), so
     * "pyar" ≈ "pyaar", "kesaria" ≈ "kesariya", "ishq" ≈ "ishaq" is close enough; a word of 5+ letters
     * may also be one letter off ("arjit" ≈ "arijit").
     */
    internal fun fuzzyMatch(typed: String, word: String): Boolean {
        if (typed.length < 3 || word.length < 3) return false
        val a = fold(typed)
        val b = fold(word)
        if (a == b || (a.length >= 4 && b.startsWith(a))) return true
        return typed.length >= 5 && withinOneEdit(typed, word.take(typed.length + 1))
    }

    internal fun fold(s: String): String {
        var t = s.lowercase()
            .replace("ph", "f").replace("w", "v").replace("z", "j").replace("q", "k")
            .replace("ee", "i").replace("oo", "u").replace("aa", "a").replace("iya", "ia").replace("y", "i")
        t = t.replace(Regex("(.)\\1+"), "$1") // repeated letters count once
        return t.trimEnd('a', 'h').ifEmpty { t }
    }

    /** True when the strings differ by at most one insertion, deletion or substitution. */
    internal fun withinOneEdit(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++edits > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    /** A past search that extends what's typed now and fully matches this result. */
    private fun matchesPastSearch(query: String, words: List<String>, recent: List<String>): Boolean {
        val typed = TextMatch.normalize(query)
        return recent.any { past ->
            val p = TextMatch.normalize(past)
            p.startsWith(typed) && TextMatch.tokens(p).all { t -> words.any { it == t || it.startsWith(t) } }
        }
    }

    /**
     * The search to run alongside a half-typed query: your own past search that extends it, else
     * YouTube Music's top suggestion that extends it. Null when nothing extends the query.
     */
    fun completionFor(query: String, recent: List<String>, remote: List<String>): String? {
        val typed = TextMatch.normalize(query)
        if (typed.isEmpty()) return null
        fun extends(s: String): Boolean {
            val n = TextMatch.normalize(s)
            return n != typed && n.startsWith(typed)
        }
        return recent.firstOrNull(::extends) ?: remote.firstOrNull(::extends)
    }

    /**
     * Type-ahead list: your past searches first, then names from your library, then YouTube Music's
     * suggestions. Never the query itself, no duplicates.
     */
    fun suggestions(query: String, profile: SearchProfile, remote: List<String>, limit: Int = 8): List<String> {
        val typed = TextMatch.normalize(query)
        if (typed.isEmpty()) return emptyList()
        val typedTokens = TextMatch.tokens(query)
        fun startsWords(s: String): Boolean {
            val words = TextMatch.tokens(s)
            return typedTokens.all { t -> words.any { it.startsWith(t) } }
        }
        val past = profile.recentSearches.filter { TextMatch.normalize(it).startsWith(typed) }.take(3)
        val library = profile.libraryNames.filter(::startsWords).take(2)
        return (past + library + remote)
            .map { it.trim() }
            .filter { it.isNotEmpty() && TextMatch.normalize(it) != typed }
            .distinctBy { TextMatch.normalize(it) }
            .take(limit)
    }
}
