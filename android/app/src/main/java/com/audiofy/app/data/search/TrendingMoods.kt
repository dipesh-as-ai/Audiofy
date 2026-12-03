package com.audiofy.app.data.search

import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.recs.TasteProfile

/** One "Trending Searches" chip: tapping it searches [query]. [icon] is a stable id mapped to an icon in the UI. */
data class TrendingMood(val id: String, val label: String, val query: String, val icon: String)

/**
 * Mood / genre chips for the Search tab, ordered by the user's taste, fully offline.
 *
 * Each mood has a few keywords; recent listens (14-day half-life, same as the taste profile) and
 * downloads whose title or artist contains a keyword push that mood up. Ties keep the default order,
 * so a new user sees the curated list.
 */
object TrendingMoods {
    private data class Def(val mood: TrendingMood, val keywords: List<String>)

    private val DEFS = listOf(
        Def(TrendingMood("phonk", "Phonk", "phonk", "fire"), listOf("phonk", "montagem", "funk", "drift")),
        Def(TrendingMood("lofi", "Lo-fi", "lofi songs", "note"), listOf("lofi", "lo-fi", "lo fi")),
        Def(TrendingMood("chill", "Chill", "chill songs", "leaf"), listOf("chill", "relax", "calm", "acoustic")),
        Def(TrendingMood("remix", "Remix", "remix songs", "bolt"), listOf("remix", "mashup", "edit", "bootleg")),
        Def(TrendingMood("slowed", "Slowed + Reverb", "slowed reverb", "bars"), listOf("slowed", "reverb")),
        Def(TrendingMood("sad", "Sad", "sad songs", "cloud"), listOf("sad", "broken", "alone", "cry", "lonely", "heartbreak")),
        Def(TrendingMood("love", "Love", "love songs", "heart"), listOf("love", "romantic", "pyaar", "ishq", "dil")),
        Def(TrendingMood("party", "Party", "party songs", "party"), listOf("party", "dance", "club", "edm")),
        Def(TrendingMood("sped_up", "Sped up", "sped up songs", "speed"), listOf("sped up", "speed up", "nightcore")),
        Def(TrendingMood("workout", "Workout", "workout songs", "gym"), listOf("workout", "gym", "motivation", "beast mode")),
        Def(TrendingMood("bollywood", "Bollywood", "bollywood songs", "movie"), listOf("bollywood", "arijit", "hindi")),
        Def(TrendingMood("rap", "Rap", "rap songs", "mic"), listOf("rap", "hip hop", "hip-hop", "drill", "trap"))
    )

    const val SHOWN = 8
    private const val W_COMPLETED = 1.0
    private const val W_PARTIAL = 0.4
    private const val W_DOWNLOAD = 0.6

    /** The curated order, for new users or before anything has loaded. */
    fun defaults(count: Int = SHOWN): List<TrendingMood> = DEFS.take(count).map { it.mood }

    fun rank(
        listens: List<ListenEventEntity>,
        library: List<TrackEntity>,
        nowMs: Long,
        count: Int = SHOWN
    ): List<TrendingMood> {
        val scores = DoubleArray(DEFS.size)
        fun add(text: String, weight: Double) {
            if (weight <= 0.0) return
            val t = " " + text.lowercase() + " "
            DEFS.forEachIndexed { i, def -> if (def.keywords.any { hit(t, it) }) scores[i] += weight }
        }
        listens.forEach { e ->
            val w = when {
                e.skipped -> 0.0
                e.completed -> W_COMPLETED
                else -> W_PARTIAL
            }
            add("${e.title} ${e.artist}", w * TasteProfile.decay(e.startedAt, nowMs))
        }
        library.forEach { t -> add("${t.title} ${t.artist} ${t.album}", W_DOWNLOAD * TasteProfile.decay(t.dateAdded, nowMs)) }
        return DEFS.indices
            .sortedWith(compareByDescending<Int> { scores[it] }.thenBy { it })
            .take(count)
            .map { DEFS[it].mood }
    }

    /** Keyword match on word edges ("sad" must not match "Masada"). */
    private fun hit(text: String, keyword: String): Boolean {
        var from = 0
        while (true) {
            val i = text.indexOf(keyword, from)
            if (i < 0) return false
            val before = if (i > 0) text[i - 1] else ' '
            val afterIdx = i + keyword.length
            val after = if (afterIdx < text.length) text[afterIdx] else ' '
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }
}
