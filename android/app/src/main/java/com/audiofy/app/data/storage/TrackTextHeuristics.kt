package com.audiofy.app.data.storage

/**
 * Pure helpers for turning messy video-style titles ("「Nightcore」 Artist - Song (Lyrics)")
 * into a clean artist/title pair. Shared by the library scanner, artwork repair and lyrics lookup.
 */
object TrackTextHeuristics {

    private val UNKNOWN_ARTISTS = setOf("", "<unknown>", "unknown artist", "unknown")

    private val NOISE_BRACKETS = Regex(
        """\s*[\[(「【][^\])」】]*?(?:official|lyrics?|lyric video|audio|music video|visuali[sz]er|hd|hq|4k|nightcore|sped ?up|slowed|reverb|8d|bass ?boost(?:ed)?|explicit|clean|mv|m/v)[^\])」】]*[\])」】]""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_NIGHTCORE = Regex("""^\s*(?:「\s*)?nightcore(?:\s*」)?\s*[-–—:→|]*\s*""", RegexOption.IGNORE_CASE)
    private val TRAILING_NOISE = Regex(
        """\s+[-–—|]\s+(?:lyrics?|audio|official.*|sped up.*|slowed.*|nightcore.*|8d audio.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val ARTIST_TITLE_SEPARATOR = Regex("""\s+[-–—|]\s+|\s*→\s*""")

    fun isUnknownArtist(artist: String?): Boolean =
        artist == null || artist.trim().lowercase() in UNKNOWN_ARTISTS

    /** Strip video noise (Nightcore tags, "(Lyrics)", "[Official Video]", "sped up", …). */
    fun cleanTitle(raw: String): String {
        var t = raw.replace(LEADING_NIGHTCORE, "")
        repeat(3) { t = t.replace(NOISE_BRACKETS, "") }
        t = t.replace(TRAILING_NOISE, "")
        return t.replace(Regex("""\s+"""), " ").trim().trim('-', '–', '—', '|', ' ').ifBlank { raw.trim() }
    }

    /**
     * Split "Artist - Title" into its parts after cleaning. Returns null when the text
     * has no recognisable separator, so callers keep the original title.
     */
    fun splitArtistTitle(raw: String): Pair<String, String>? {
        val cleaned = cleanTitle(raw)
        val match = ARTIST_TITLE_SEPARATOR.find(cleaned) ?: return null
        val artist = cleaned.substring(0, match.range.first).trim()
        val title = cleaned.substring(match.range.last + 1).trim()
        if (artist.isBlank() || title.isBlank() || artist.length > 80) return null
        return artist to title
    }

    /** Best guess of (artist, title) for lookups; artist is "" when it can't be determined. */
    fun resolveArtistTitle(artist: String?, title: String): Pair<String, String> {
        if (artist != null && !isUnknownArtist(artist)) return artist.trim() to cleanTitle(title)
        return splitArtistTitle(title) ?: ("" to cleanTitle(title))
    }

    private val VERSION_BRACKETS = Regex(
        """\s*[\[(][^\])]*?(?:remix|edit|version|extended|cover|mix|bootleg|flip)[^\])]*[\])]""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_SPEED = Regex(
        """\s+(?:[-–—|]\s+)?(?:slowed|sped[\s-]?up|reverb|nightcore|8d|bass[\s-]?boost)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Aggressive cleaning for lookups only (lyrics, artwork): also drops "(Imanbek Remix)",
     * "(Edit by me)" and a trailing "Slowed + Reverb". Displayed titles keep these.
     */
    fun searchTitle(raw: String): String {
        var t = cleanTitle(raw)
        repeat(2) { t = t.replace(VERSION_BRACKETS, "") }
        t = t.replace(TRAILING_SPEED, "")
        return t.replace(Regex("""\s+"""), " ").trim().ifBlank { cleanTitle(raw) }
    }

    /**
     * (artist, title) pairs to try when looking a song up, best guess first. A title written as
     * "Artist - Song" beats the artist field, which for videos is often just the uploader.
     */
    fun lookupCandidates(artist: String?, title: String): List<Pair<String, String>> = buildList {
        splitArtistTitle(title)?.let { (a, t) -> add(a to searchTitle(t)) }
        if (artist != null && !isUnknownArtist(artist)) add(artist.trim() to searchTitle(title))
        add("" to searchTitle(splitArtistTitle(title)?.second ?: title))
    }.distinct()

    /** Files Audiofy downloaded live under Music/Audiofy (or Download/Audiofy for MP4 fallbacks). */
    fun isAudiofyPath(path: String): Boolean {
        val p = path.lowercase().replace('\\', '/')
        return p.contains("music/audiofy/") || p.contains("download/audiofy/")
    }
}
