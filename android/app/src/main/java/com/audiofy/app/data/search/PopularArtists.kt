package com.audiofy.app.data.search

import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.recs.RecKeys

/**
 * "Popular Artists" on the Search tab, personal first:
 * 1. the taste profile's favourite artists (listens, downloads, playlists),
 * 2. then the artists with the most songs in the library,
 * 3. then chart artists, so a brand-new user still sees faces.
 * One entry per artist (keys from [RecKeys.primaryArtistKey]), display names as first seen.
 */
object PopularArtists {
    const val MAX = 12

    private val SPLIT = Regex("""\s*(?:,|&|\bx\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
    private val TOPIC = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)

    fun rank(
        tasteTopArtists: List<String>,
        library: List<TrackEntity>,
        chartArtists: List<String>,
        max: Int = MAX
    ): List<String> {
        val out = LinkedHashMap<String, String>()
        fun offer(raw: String) {
            if (out.size >= max) return
            val name = displayName(raw)
            val key = RecKeys.primaryArtistKey(name)
            if (key.isEmpty() || key in out) return
            out[key] = name
        }
        tasteTopArtists.forEach(::offer)
        library
            .groupingBy { RecKeys.primaryArtistKey(it.artist) }
            .eachCount()
            .filterKeys { it.isNotEmpty() }
            .entries
            .sortedByDescending { it.value }
            .forEach { (key, _) -> library.firstOrNull { RecKeys.primaryArtistKey(it.artist) == key }?.let { offer(it.artist) } }
        chartArtists.forEach(::offer)
        return out.values.toList()
    }

    /** "Arijit Singh, Shreya Ghoshal" → "Arijit Singh"; "Alan Walker - Topic" → "Alan Walker". */
    fun displayName(raw: String): String =
        raw.split(SPLIT).firstOrNull().orEmpty().replace(TOPIC, "").trim()
}
