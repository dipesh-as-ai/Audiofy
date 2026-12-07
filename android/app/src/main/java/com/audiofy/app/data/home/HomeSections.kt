package com.audiofy.app.data.home

import com.audiofy.app.data.local.PlaylistUsage
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.recs.RecRow
import com.audiofy.app.data.recs.RecommendationRanker

/** Home's "Your playlists" (pure, unit-tested). */
object HomePlaylists {
    const val MAX = 6

    /**
     * Liked Songs first (when it has songs), then the playlists whose songs you played most recently,
     * then most, then the newest edited. Empty playlists go last. Imported and your own mixed.
     */
    fun top(all: List<PlaylistUsage>, likedName: String, max: Int = MAX): List<PlaylistWithCount> {
        val liked = all.firstOrNull { it.playlist.name.equals(likedName, ignoreCase = true) && it.trackCount > 0 }
        val rest = all.filter { it !== liked }.sortedWith(
            compareByDescending<PlaylistUsage> { it.trackCount > 0 }
                .thenByDescending { it.lastPlayedAt }
                .thenByDescending { it.playCount }
                .thenByDescending { it.playlist.updatedAt }
        )
        return (listOfNotNull(liked) + rest).take(max).map { it.withCount() }
    }
}

/** Which recommendation rows Home shows, and in what role. */
data class HomeRecs(
    /** "Made for you": the best personal rows (a category / genre / favourite). */
    val madeForYou: List<RecRow> = emptyList(),
    /** "New songs for you": favourite artists' latest. */
    val newSongs: RecRow? = null,
    /** "Because you played / liked …": songs like one you heard. */
    val similar: RecRow? = null
) {
    val isEmpty: Boolean get() = madeForYou.isEmpty() && newSongs == null && similar == null

    companion object {
        const val MADE_FOR_YOU_ROWS = 2
        private val SIMILAR_PREFIXES = listOf("now_", "because_", "liked_")

        /** Picks Home's rows from Explore's (pure). Each row is used once. */
        fun of(rows: List<RecRow>): HomeRecs {
            val newSongs = rows.firstOrNull { it.id == RecommendationRanker.NEW_FOR_YOU_ROW }
            val similar = rows.firstOrNull { r -> SIMILAR_PREFIXES.any { r.id.startsWith(it) } }
            val rest = rows.filter { it !== newSongs && it !== similar }
            // Category / genre / artist rows first; other "Because you…" rows only to fill up
            val (likeOne, personal) = rest.partition { r -> SIMILAR_PREFIXES.any { r.id.startsWith(it) } }
            val madeForYou = (personal + likeOne).take(MADE_FOR_YOU_ROWS)
            return HomeRecs(madeForYou, newSongs, similar)
        }
    }
}
