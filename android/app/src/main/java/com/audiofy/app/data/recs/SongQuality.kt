package com.audiofy.app.data.recs

import com.audiofy.app.data.finder.SongVariants
import com.audiofy.app.playback.RadioCandidate
import kotlin.math.log10

/**
 * Keeps "slop" out of every list Audiofy suggests (pure, unit-tested).
 *
 * [junkReason] says why an upload isn't a real song you'd want suggested: slowed / sped-up
 * re-uploads, karaoke, covers, type beats, hour-long loops, jukeboxes and compilations, reactions,
 * tutorials, ringtones, Shorts, teasers… or a length no song has. [qualityScore] rates how
 * trustworthy a real song's upload looks (official audio, verified channel, views).
 */
object SongQuality {
    /** Songs shorter or longer than this (when the length is known) are clips or mixes, not songs. */
    const val MIN_SONG_MS = 70_000L
    const val MAX_SONG_MS = 600_000L

    private fun re(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    private val KARAOKE = re("""\bkaraoke\b""")
    private val INSTRUMENTAL = re("""\binstrumental\b|\bbacking\s+track\b""")
    private val COVER = re(
        """[(\[][^)\]]*\bcover\b[^)\]]*[)\]]|[|\-–—:]\s*[^|\-–—]*\bcover\b|\bcover\s+(?:by|song|version)\b|\b(?:ai|female|male|unplugged)\s+(?:cover|version)\b|\bcovered\s+by\b"""
    )
    private val AI = re("""\bai\s+(?:cover|song|version|generated|voice)\b|\bai\s*-\s*generated\b|\(ai\)""")
    private val TYPE_BEAT = re("""\btype\s+beats?\b|\bfree\s+beat\b|\bbeat\s+for\s+sale\b""")
    private val LOOP = re(
        """\b\d+\s*(?:hours?|hrs?)\b|\b(?:one|two|ten)\s+hours?\b|\bhour\s+(?:version|loop)\b|\b(?:on|in)\s+(?:a\s+)?loop\b|\bloop(?:ed)?\s+version\b|\b\d+\s*(?:min(?:ute)?s?)\s+loop\b"""
    )
    private val COMPILATION = re(
        """\bjukebox\b|\bnon[\s-]?stop\b|\bcompilation\b|\bfull\s+album\b|\bmash[\s-]?up\b|\bmedley\b|\bmegamix\b|\bback\s*to\s*back\b|\btop\s+\d+\s+songs\b|\ball\s+(?:hit\s+)?songs\b|\bplaylist\b|\bbest\s+of\s+\d{4}\b"""
    )
    private val NOT_A_SONG = re(
        """\breact(?:ion|ing|s)?\b|\btutorial\b|\bhow\s+to\b|\blesson\b|\bchords\b|\bguitar\s+(?:cover|tabs?)\b|\bpiano\s+(?:cover|tutorial)\b|\bdance\s+(?:cover|choreography|tutorial)\b|\bparody\b|\btrailer\b|\bteaser\b|\binterview\b|\bbehind\s+the\s+scenes\b|\bmaking\s+of\b|\bpodcast\b|\bepisode\b|\bfull\s+movie\b|\bscene\b|\bmeme\b|\bfan\s*made\b|\bedit\s+audio\b"""
    )
    private val CLIP = re("""\bring\s?tones?\b|\bwhatsapp\b|\bstatus\s+video\b|#shorts?\b|\bshorts\s+video\b|\bsnippet\b|\bpreview\s+clip\b""")
    private val OFFICIAL_CHANNEL = re("""\s-\s*topic$|\bvevo\b|\bofficial\b|\brecords\b|\bmusic\s+india\b|\bt-series\b|\bsony\s+music\b|\bzee\s+music\b|\btips\b|\bspeed\s+records\b""")

    /**
     * Null when this looks like a real song; otherwise a short reason ("karaoke", "loop" …).
     * [allowVersions]: covers and slowed / sped-up takes are fine (the player's "Other versions" row).
     * [allowInstrumental]: instrumentals are fine (Focus and Lo-fi lists).
     */
    fun junkReason(
        title: String,
        artist: String,
        durationMs: Long = 0L,
        isShort: Boolean = false,
        allowVersions: Boolean = false,
        allowInstrumental: Boolean = false
    ): String? {
        if (isShort) return "short"
        if (durationMs in 1 until MIN_SONG_MS) return "too short"
        if (durationMs > MAX_SONG_MS) return "too long"
        if (!allowVersions && SongVariants.isReupload(title, artist)) return "re-upload"
        if (KARAOKE.containsMatchIn(title)) return "karaoke"
        if (!allowInstrumental && INSTRUMENTAL.containsMatchIn(title)) return "instrumental"
        if (!allowVersions && COVER.containsMatchIn(title)) return "cover"
        if (AI.containsMatchIn(title) || AI.containsMatchIn(artist)) return "ai"
        if (TYPE_BEAT.containsMatchIn(title)) return "type beat"
        if (LOOP.containsMatchIn(title)) return "loop"
        if (COMPILATION.containsMatchIn(title)) return "compilation"
        if (NOT_A_SONG.containsMatchIn(title)) return "not a song"
        if (CLIP.containsMatchIn(title)) return "clip"
        return null
    }

    fun isJunk(c: RadioCandidate, allowVersions: Boolean = false, allowInstrumental: Boolean = false): Boolean =
        junkReason(c.title, c.artist, c.durationMs, c.isShort, allowVersions, allowInstrumental) != null

    fun isJunk(c: RecCandidate): Boolean = junkReason(c.title, c.artist, c.durationMs) != null

    /** A search query that asks for one of these on purpose ("kesariya karaoke") turns that filter off. */
    fun queryWantsJunk(query: String): Boolean = junkReason(query, "") != null

    /**
     * 0..1: how trustworthy the upload looks. Official audio / catalog songs and label channels score
     * high, a verified badge and views add to it, an unknown channel with no signals stays low.
     */
    fun qualityScore(
        artist: String,
        durationMs: Long = 0L,
        official: Boolean = false,
        verified: Boolean = false,
        viewCount: Long = -1L
    ): Double {
        var q = 0.25
        if (official) q += 0.4
        if (OFFICIAL_CHANNEL.containsMatchIn(artist.trim())) q += 0.2
        if (verified) q += 0.15
        if (viewCount >= 0) q += (log10(viewCount + 1.0) / 8.0).coerceAtMost(1.0) * 0.25
        if (durationMs in 90_000L..480_000L) q += 0.1
        return q.coerceIn(0.0, 1.0)
    }

    fun qualityOf(c: RecCandidate): Double = qualityScore(c.artist, c.durationMs, c.official, c.verified, c.viewCount)

    fun qualityOf(c: RadioCandidate): Double = qualityScore(c.artist, c.durationMs, c.official, c.verified, c.viewCount)
}

/** Which of an artist's search results count as their new songs (pure, unit-tested). */
object NewSongsPicker {
    /** "New" means uploaded within this window. */
    const val WINDOW_MS = 120L * 24 * 60 * 60 * 1000
    const val MIN_QUALITY = 0.4
    private const val MAX = 6

    fun pick(artist: String, items: List<com.audiofy.app.data.model.OnlineSearchItem>, nowMs: Long): List<com.audiofy.app.data.model.OnlineSearchItem> {
        val key = RecKeys.primaryArtistKey(artist)
        if (key.isEmpty()) return emptyList()
        return items.asSequence()
            .filter { it.uploadedAt > 0 && nowMs - it.uploadedAt in 0..WINDOW_MS }
            // Credited to the artist: their channel, or their name in the title ("AP Dhillon - New Song")
            .filter { key in RecKeys.artistKeys(it.subtitle) || key in com.audiofy.app.data.search.TextMatch.normalize(it.title) }
            .filter { SongQuality.junkReason(it.title, it.subtitle, it.durationMs, it.isShort) == null }
            .filter { SongQuality.qualityScore(it.subtitle, it.durationMs, it.official, it.verified, it.viewCount) >= MIN_QUALITY }
            .distinctBy { SongVariants.baseTitleKey(it.title) }
            .sortedByDescending { it.uploadedAt }
            .take(MAX)
            .toList()
    }
}
